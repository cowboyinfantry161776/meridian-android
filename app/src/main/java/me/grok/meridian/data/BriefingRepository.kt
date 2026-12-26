package me.grok.meridian.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

class BriefingRepository(
    private val client: MeridianClient,
    private val settings: SettingsStore,
    private val cache: CacheStore,
    private val fallbackTheaters: List<Theater>,
) {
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

        val snapshot = DeskSnapshot(
            baseUrl = baseUrl,
            savedAtEpochMs = System.currentTimeMillis(),
            views = views,
            briefing = briefing,
            theaters = theaters,
            civil = civil,
            civilHours = civilHours,
            warning = warnings.takeIf { it.isNotEmpty() }?.joinToString(" "),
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
            val baseUrl = settings.baseUrl()
            val ids = discoverIds(baseUrl)
            if (ids.civilSubmit.isBlank()) throw MeridianException("Civil submit is unavailable on this desk.")
            val token = settings.civilToken()
            client.callPost(
                baseUrl,
                ids.civilSubmit,
                Seroval.encodeDataMap(
                    mapOf(
                        "token" to token,
                        "category" to category,
                        "lat" to lat,
                        "lon" to lon,
                        "note" to note?.ifBlank { null },
                    ),
                ),
            )
            loadCivil(baseUrl, ids, cache.load()?.civilHours ?: 24)
        }

    suspend fun disputeCivil(id: String): CivilBoard = withContext(Dispatchers.IO) {
        val baseUrl = settings.baseUrl()
        val ids = discoverIds(baseUrl)
        client.callPost(
            baseUrl,
            ids.civilDispute,
            Seroval.encodeDataMap(mapOf("token" to settings.civilToken(), "id" to id)),
        )
        loadCivil(baseUrl, ids, cache.load()?.civilHours ?: 24)
    }

    private fun discoverIds(baseUrl: String): ServerFnIds {
        val html = client.getText(baseUrl, "/")
        val deskPath = DeskBundleParser.findDeskAsset(html) ?: return DeskBundleParser.FALLBACK_IDS
        val js = client.getText(baseUrl, deskPath)
        return DeskBundleParser.parseServerFns(js)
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
