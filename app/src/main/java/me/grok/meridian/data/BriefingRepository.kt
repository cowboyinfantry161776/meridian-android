package me.grok.meridian.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.IOException

class BriefingRepository(
    private val client: MeridianClient,
    private val settings: SettingsStore,
    private val cache: CacheStore,
    private val fallbackTheaters: List<Theater>,
) : OutboxFlusher {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun loadCached(): DeskSnapshot? = withContext(Dispatchers.IO) {
        cache.load()?.copy(fromCache = true)
    }

    suspend fun refresh(civilHours: Int = 24): DeskSnapshot = withContext(Dispatchers.IO) {
        val baseUrl = settings.baseUrl()
        val warnings = mutableListOf<String>()

        val html = client.getText(baseUrl, "/")
        val deskPath = DeskBundleParser.findDeskAsset(html)
        val deskJs = deskPath?.let { runCatching { client.getText(baseUrl, it) }.getOrNull() }
        val ids = deskJs?.let { DeskBundleParser.parseServerFns(it) } ?: DeskBundleParser.FALLBACK_IDS

        val theaters = deskJs?.let { DeskBundleParser.parseTheaters(it) }
            ?.takeIf { it.isNotEmpty() }
            ?: fallbackTheaters

        var briefing = runCatching { briefingFrom(client.callGet(baseUrl, ids.briefingGet)) }.getOrElse { error ->
            val fallback = deskJs?.let {
                Briefing(
                    actions = DeskBundleParser.parseFallbackActions(it),
                    cyber = DeskBundleParser.parseFallbackCyber(it),
                    comms = DeskBundleParser.parseFallbackComms(it),
                    note = "Live briefing endpoint failed. Showing the held file bundled with the desk.",
                )
            }
            if (fallback != null && (fallback.actions.isNotEmpty() || fallback.cyber.isNotEmpty())) {
                warnings += ioMessage(error)
                fallback
            } else {
                throw error
            }
        }

        if (briefing.stale) {
            runCatching {
                briefingFrom(client.callPost(baseUrl, ids.briefingRefresh, Seroval.encodeUndefined()))
            }.onSuccess { briefing = it }
                .onFailure { warnings += "The desk is marked stale and the refresh call failed." }
        }

        val views = runCatching { client.fetchViews(baseUrl, ids.views) }.getOrNull()

        val civil = runCatching { loadCivil(baseUrl, ids, civilHours) }
            .onFailure { warnings += "Could not load civil defense." }
            .getOrNull()

        val nws = runCatching { loadNws(baseUrl) }
            .onFailure { warnings += "Could not load NWS alerts." }
            .getOrNull()

        val snapshot = DeskSnapshot(
            baseUrl = baseUrl,
            savedAtEpochMs = System.currentTimeMillis(),
            views = views,
            briefing = briefing,
            theaters = theaters,
            civil = civil,
            civilHours = civilHours,
            warning = warnings.takeIf { it.isNotEmpty() }?.joinToString(" "),
            nws = nws?.alerts.orEmpty(),
            nwsLive = nws?.live == true,
        )
        cache.save(snapshot)
        snapshot
    }

    suspend fun refreshCivil(hours: Int): CivilBoard = withContext(Dispatchers.IO) {
        val baseUrl = settings.baseUrl()
        val ids = discoverIds(baseUrl)
        val board = loadCivil(baseUrl, ids, hours)
        cache.load()?.let { current ->
            cache.save(current.copy(civil = board, civilHours = hours, savedAtEpochMs = System.currentTimeMillis()))
        }
        board
    }

    suspend fun submitCivil(category: String, lat: Double, lon: Double, note: String?): CivilBoard =
        withContext(Dispatchers.IO) {
            when (val outcome = submitCivilDirect(category, lat, lon, note, clientEventId = null)) {
                is FlushOutcome.Sent -> outcome.civil
                    ?: throw MeridianException("Civil submit succeeded without a board.")
                is FlushOutcome.Retry -> throw IOException(outcome.error)
                is FlushOutcome.Quarantine -> throw MeridianException(outcome.error)
            }
        }

    suspend fun disputeCivil(id: String): CivilBoard = withContext(Dispatchers.IO) {
        when (val outcome = disputeCivilDirect(id, clientEventId = null)) {
            is FlushOutcome.Sent -> outcome.civil
                ?: throw MeridianException("Civil dispute succeeded without a board.")
            is FlushOutcome.Retry -> throw IOException(outcome.error)
            is FlushOutcome.Quarantine -> throw MeridianException(outcome.error)
        }
    }

    suspend fun submitCivilDirect(
        category: String,
        lat: Double,
        lon: Double,
        note: String?,
        clientEventId: String?,
        token: String? = settings.civilToken(),
    ): FlushOutcome = withContext(Dispatchers.IO) {
        val baseUrl = settings.syncBaseUrl()
        val ids = discoverIdsOrFallback(baseUrl)
        if (ids.civilSubmit.isBlank()) {
            return@withContext FlushOutcome.Quarantine("Civil submit is unavailable on this desk.")
        }
        val result = client.callPostForStatus(
            baseUrl,
            ids.civilSubmit,
            Seroval.encodeDataMap(
                mapOf(
                    "token" to token,
                    "category" to category,
                    "lat" to lat,
                    "lon" to lon,
                    "note" to note?.ifBlank { null },
                    "clientEventId" to clientEventId,
                ),
            ),
        )
        outcomeFromCivilPost(baseUrl, ids, result)
    }

    suspend fun disputeCivilDirect(
        id: String,
        clientEventId: String?,
        token: String? = settings.civilToken(),
    ): FlushOutcome = withContext(Dispatchers.IO) {
        val baseUrl = settings.syncBaseUrl()
        val ids = discoverIdsOrFallback(baseUrl)
        if (ids.civilDispute.isBlank()) {
            return@withContext FlushOutcome.Quarantine("Civil dispute is unavailable on this desk.")
        }
        val result = client.callPostForStatus(
            baseUrl,
            ids.civilDispute,
            Seroval.encodeDataMap(
                mapOf(
                    "token" to token,
                    "id" to id,
                    "clientEventId" to clientEventId,
                ),
            ),
        )
        outcomeFromCivilPost(baseUrl, ids, result)
    }

    override suspend fun flushOutboxItem(item: OutboxItem): FlushOutcome = withContext(Dispatchers.IO) {
        try {
            when (item.kind) {
                OutboxKind.CIVIL_REPORT -> {
                    val civil = item.civil
                        ?: return@withContext FlushOutcome.Quarantine("Civil report payload is missing.")
                    val category = civil.category
                        ?: return@withContext FlushOutcome.Quarantine("Civil report category is missing.")
                    val lat = civil.lat
                        ?: return@withContext FlushOutcome.Quarantine("Civil report latitude is missing.")
                    val lon = civil.lon
                        ?: return@withContext FlushOutcome.Quarantine("Civil report longitude is missing.")
                    submitCivilDirect(category, lat, lon, civil.note, item.clientEventId, civil.token)
                }
                OutboxKind.CIVIL_DISPUTE -> {
                    val civil = item.civil
                        ?: return@withContext FlushOutcome.Quarantine("Civil dispute payload is missing.")
                    val reportId = civil.reportId
                        ?: return@withContext FlushOutcome.Quarantine("Civil dispute is missing a report id.")
                    disputeCivilDirect(reportId, item.clientEventId, civil.token)
                }
                OutboxKind.MR1_PASS -> flushMr1(item)
                OutboxKind.MESH_POSITION -> flushMesh(item)
            }
        } catch (error: IOException) {
            FlushOutcome.Retry(error.message ?: "Network error")
        } catch (error: RadioPassException) {
            FlushOutcome.Quarantine(error.message ?: "Radio pass could not be parsed.")
        } catch (error: Exception) {
            FlushOutcome.Quarantine(error.message ?: "Could not flush outbox item.")
        }
    }

    private suspend fun flushMr1(item: OutboxItem): FlushOutcome {
        val payload = item.mr1 ?: return FlushOutcome.Quarantine("MR1 payload is missing.")
        val pass = RadioPassParser.parse(payload.packet)
        val baseUrl = settings.syncBaseUrl()
        val rest = client.postJsonForStatus(
            baseUrl,
            "/api/mr1",
            json.encodeToString(
                Mr1IngestBody(
                    clientEventId = item.clientEventId,
                    packet = pass.packet,
                    category = pass.category,
                    lat = pass.lat,
                    lon = pass.lon,
                    note = pass.note,
                    observedAtEpochMs = item.observedAtEpochMs,
                ),
            ),
        )
        if (rest.status == 404 || rest.status == 405) {
            // Dedicated ingest is not on this desk yet; file the parsed pass as a civil report.
            return submitCivilDirect(pass.category, pass.lat, pass.lon, pass.note, item.clientEventId)
        }
        return outcomeFromRest(rest)
    }

    private fun flushMesh(item: OutboxItem): FlushOutcome {
        val mesh = item.mesh ?: return FlushOutcome.Quarantine("Mesh payload is missing.")
        val result = client.postJsonForStatus(
            settings.syncBaseUrl(),
            "/api/mesh-positions",
            json.encodeToString(
                MeshIngestBody(
                    clientEventId = item.clientEventId,
                    nodeId = mesh.nodeId,
                    lat = mesh.lat,
                    lon = mesh.lon,
                    observedAtEpochMs = mesh.observedAtEpochMs,
                    altitudeM = mesh.altitudeM,
                    note = mesh.note,
                ),
            ),
        )
        return outcomeFromRest(result)
    }

    private fun outcomeFromCivilPost(baseUrl: String, ids: ServerFnIds, result: HttpPostResult): FlushOutcome {
        OutboxBackoff.classifyStatus(result.status)?.let { classified ->
            return when (classified) {
                is FlushOutcome.Retry -> classified.copy(error = "HTTP ${result.status} from civil desk")
                is FlushOutcome.Quarantine -> classified.copy(error = "HTTP ${result.status} from civil desk")
                is FlushOutcome.Sent -> classified
            }
        }
        if (result.body.isBlank()) return FlushOutcome.Retry("Empty response from civil desk")
        return try {
            Seroval.decodeResult(result.body)
            val board = runCatching { loadCivil(baseUrl, ids, cache.load()?.civilHours ?: 24) }.getOrNull()
            if (board != null) cacheCivil(board)
            FlushOutcome.Sent(board)
        } catch (error: MeridianException) {
            FlushOutcome.Quarantine(error.message ?: "Civil desk rejected the payload.")
        }
    }

    private fun outcomeFromRest(result: HttpPostResult): FlushOutcome {
        OutboxBackoff.classifyStatus(result.status)?.let { return it }
        return FlushOutcome.Sent()
    }

    private fun cacheCivil(board: CivilBoard) {
        cache.load()?.let { current ->
            cache.save(
                current.copy(
                    civil = board,
                    savedAtEpochMs = System.currentTimeMillis(),
                ),
            )
        }
    }

    private fun discoverIds(baseUrl: String): ServerFnIds {
        val html = client.getText(baseUrl, "/")
        val deskPath = DeskBundleParser.findDeskAsset(html) ?: return DeskBundleParser.FALLBACK_IDS
        val js = client.getText(baseUrl, deskPath)
        return DeskBundleParser.parseServerFns(js)
    }

    private fun discoverIdsOrFallback(baseUrl: String): ServerFnIds =
        runCatching { discoverIds(baseUrl) }.getOrElse { error ->
            if (error is IOException) throw error
            DeskBundleParser.FALLBACK_IDS
        }

    private fun loadNws(baseUrl: String): NwsFeed {
        val raw = client.getText(baseUrl, "/api/desktop/nws")
        return json.decodeFromString(NwsFeed.serializer(), raw)
    }

    private fun loadCivil(baseUrl: String, ids: ServerFnIds, hours: Int): CivilBoard {
        val token = settings.civilToken()
        val result = client.callPost(
            baseUrl,
            ids.civilBoard,
            Seroval.encodeDataMap(
                mapOf(
                    "token" to token,
                    "hours" to hours,
                    "adminToken" to null,
                ),
            ),
        )
        val board = civilBoardFrom(result)
        if (board.session.token.isNotBlank()) settings.setCivilToken(board.session.token)
        return board
    }

    fun loadFallbackTheaters(raw: String): List<Theater> =
        runCatching {
            json.parseToJsonElement(raw).jsonArray.map { theaterFrom(it.jsonObject) }
        }.getOrDefault(emptyList())
}

@Serializable
private data class NwsFeed(
    val live: Boolean = false,
    val fetchedAt: String = "",
    val alerts: List<NwsAlert> = emptyList(),
)

@Serializable
private data class Mr1IngestBody(
    val clientEventId: String,
    val packet: String,
    val category: String,
    val lat: Double,
    val lon: Double,
    val note: String? = null,
    val observedAtEpochMs: Long,
)

@Serializable
private data class MeshIngestBody(
    val clientEventId: String,
    val nodeId: String,
    val lat: Double,
    val lon: Double,
    val observedAtEpochMs: Long,
    val altitudeM: Double? = null,
    val note: String? = null,
)
