package me.grok.meridian.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object DeskBundleParser {
    private val deskAsset = Regex("""/assets/desk-[A-Za-z0-9_-]+\.js""")
    private val getFn = Regex("""\{method:`GET`\}\)\.handler\([A-Za-z_$][\w$]*\(`([0-9a-f]{64})`\)\)""")
    private val postFn = Regex("""\{method:`POST`\}\)\.handler\([A-Za-z_$][\w$]*\(`([0-9a-f]{64})`\)\)""")

    val FALLBACK_IDS = ServerFnIds(
        briefingGet = "fd7e9f1df4e65ac8fbb2c4c50ee709b7fda801c4340a529278621c239be1c01e",
        briefingRefresh = "18af3f8aa450b4e015346831a4cbe52a9facfce194e24abb64e4386d38c5a81b",
        views = "9c2c772b098c33ac79fa637aa9ff1b503e0a603892eccfbb91ac72c308343301",
        civilBoard = "b0e9dee5b262469b915dac09b40dde022f1bf57ae258086679a94d3abf51a3f3",
        civilSubmit = "2953f9770bf6ac7427ee26b5fa39f536a2592bef6fe9af71fa7e4c14b5c33e97",
        civilDispute = "3ee77edcaac0ac97864b0426031826a179e623179ea0c2afe16e1a2ce017ca1f",
        civilVouch = "0dbbfbef23abf23fa8469718bf4c0a0695a622a4937f314e484b2197429e12ff",
    )

    fun findDeskAsset(html: String): String? = deskAsset.find(html)?.value

    fun parseServerFns(js: String): ServerFnIds {
        val get = getFn.find(js)?.groupValues?.get(1)
        val posts = postFn.findAll(js).map { it.groupValues[1] }.toList()
        if (get == null || posts.size < 4) return FALLBACK_IDS
        return ServerFnIds(
            briefingGet = get,
            briefingRefresh = posts[0],
            views = posts[1],
            civilBoard = posts[2],
            civilSubmit = posts.getOrElse(3) { FALLBACK_IDS.civilSubmit },
            civilDispute = posts.getOrElse(4) { FALLBACK_IDS.civilDispute },
            civilVouch = posts.getOrElse(5) { FALLBACK_IDS.civilVouch },
        )
    }

    fun parseTheaters(js: String): List<Theater> =
        findRecordArrays(js).firstOrNull { looksLikeTheaters(it) }?.map { theaterFrom(it.jsonObject) }.orEmpty()

    fun parseFallbackActions(js: String): List<MilitaryAction> =
        findRecordArrays(js).firstOrNull { looksLikeActions(it) }?.map { actionFrom(it.jsonObject) }.orEmpty()

    fun parseFallbackCyber(js: String): List<CyberIncident> =
        findRecordArrays(js).firstOrNull { looksLikeCyber(it) }?.map { cyberFrom(it.jsonObject) }.orEmpty()

    fun parseFallbackComms(js: String): List<CommsIncident> =
        findRecordArrays(js).firstOrNull { looksLikeComms(it) }?.map { commsFrom(it.jsonObject) }.orEmpty()

    fun findRecordArrays(js: String): List<JsonArray> {
        val found = mutableListOf<JsonArray>()
        var i = 0
        while (i < js.length - 1) {
            if (js[i] == '[' && js[i + 1] == '{') {
                try {
                    val parser = JsLiteralParser(js, i)
                    val value = parser.parseValue()
                    if (value is JsonArray && value.isNotEmpty() && value.first() is JsonObject) {
                        found += value
                        i = parser.index
                        continue
                    }
                } catch (_: Exception) {
                    // Keep scanning; most `[{` hits in a bundle are not desk records.
                }
            }
            i++
        }
        return found
    }

    private fun looksLikeTheaters(array: JsonArray): Boolean {
        val first = array.firstOrNull()?.jsonObject ?: return false
        return first.containsKey("parties") && first.containsKey("trend") && first.containsKey("countries")
    }

    private fun looksLikeActions(array: JsonArray): Boolean {
        val first = array.firstOrNull()?.jsonObject ?: return false
        return first.containsKey("theaterId") && first.containsKey("kind") && first.containsKey("place")
    }

    private fun looksLikeCyber(array: JsonArray): Boolean {
        val first = array.firstOrNull()?.jsonObject ?: return false
        return first.containsKey("sector") && first.containsKey("kind") && !first.containsKey("theaterId")
    }

    private fun looksLikeComms(array: JsonArray): Boolean {
        val first = array.firstOrNull()?.jsonObject ?: return false
        return first.containsKey("medium") && first.containsKey("status")
    }
}

fun theaterFrom(obj: JsonObject): Theater = Theater(
    id = obj.str("id"),
    name = obj.str("name"),
    region = obj.str("region"),
    level = obj.str("level"),
    since = obj.str("since"),
    parties = obj.str("parties"),
    trend = obj.str("trend"),
    weekEvents = obj.intOrNull("weekEvents"),
    summary = obj.str("summary"),
    countries = obj["countries"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList(),
    lat = obj.double("lat"),
    lng = obj.double("lng"),
)

fun actionFrom(obj: JsonObject): MilitaryAction = MilitaryAction(
    id = obj.str("id"),
    theaterId = obj.str("theaterId"),
    date = obj.str("date"),
    precision = obj.str("precision", "day"),
    kind = obj.str("kind"),
    level = obj.str("level"),
    place = obj.str("place"),
    lat = obj.double("lat"),
    lng = obj.double("lng"),
    title = obj.str("title"),
    summary = obj.str("summary"),
    actors = obj.str("actors"),
    source = obj.str("source"),
    url = obj.strOrNull("url"),
)

fun cyberFrom(obj: JsonObject): CyberIncident = CyberIncident(
    id = obj.str("id"),
    date = obj.str("date"),
    precision = obj.str("precision", "day"),
    kind = obj.str("kind", "intrusion"),
    level = obj.str("level", "watch"),
    sector = obj.str("sector"),
    country = obj.strOrNull("country"),
    region = obj.str("region"),
    place = obj.str("place"),
    lat = obj.double("lat"),
    lng = obj.double("lng"),
    title = obj.str("title"),
    summary = obj.str("summary"),
    actors = obj.str("actors"),
    source = obj.str("source"),
    url = obj.strOrNull("url"),
)

fun commsFrom(obj: JsonObject): CommsIncident = CommsIncident(
    id = obj.str("id"),
    date = obj.str("date"),
    precision = obj.str("precision", "day"),
    medium = obj.str("medium"),
    status = obj.str("status"),
    level = obj.str("level", "watch"),
    country = obj.strOrNull("country"),
    region = obj.str("region"),
    place = obj.str("place"),
    lat = obj.double("lat"),
    lng = obj.double("lng"),
    title = obj.str("title"),
    summary = obj.str("summary"),
    actors = obj.str("actors"),
    source = obj.str("source"),
    url = obj.strOrNull("url"),
)

fun briefingFrom(obj: JsonObject): Briefing = Briefing(
    anchor = obj.str("anchor", DEFAULT_ANCHOR),
    fetchedAt = obj.str("fetchedAt"),
    live = obj.bool("live"),
    stale = obj.bool("stale"),
    note = obj.str("note"),
    actions = obj["actions"]?.jsonArray?.map { actionFrom(it.jsonObject) }.orEmpty(),
    cyber = obj["cyber"]?.jsonArray?.map { cyberFrom(it.jsonObject) }.orEmpty(),
    comms = obj["comms"]?.jsonArray?.map { commsFrom(it.jsonObject) }.orEmpty(),
    cyberLive = obj.bool("cyberLive"),
    commsLive = obj.bool("commsLive"),
    cyberNote = obj.str("cyberNote"),
    commsNote = obj.str("commsNote"),
)

fun civilBoardFrom(obj: JsonObject): CivilBoard {
    val session = obj["session"]?.jsonObject
    val admin = obj["admin"]?.jsonObject
    return CivilBoard(
        session = CivilSession(
            token = session?.str("token").orEmpty(),
            tier = session?.str("tier", "new") ?: "new",
            canVouch = session?.bool("canVouch") ?: false,
            canDispute = session?.bool("canDispute") ?: false,
            shadowMuted = session?.bool("shadowMuted") ?: false,
        ),
        reports = obj["reports"]?.jsonArray?.map { reportFrom(it.jsonObject) }.orEmpty(),
        scores = obj["scores"]?.jsonArray?.map { it.jsonObject }.orEmpty(),
        admin = CivilAdmin(
            configured = admin?.bool("configured") ?: false,
            unlocked = admin?.bool("unlocked") ?: false,
        ),
    )
}

fun reportFrom(obj: JsonObject): CivilReport = CivilReport(
    id = obj.str("id"),
    category = obj.str("category", "other"),
    status = obj.str("status"),
    own = obj.bool("own"),
    county_name = obj.str("county_name").ifBlank { obj.str("countyName") },
    county_fips = obj.str("county_fips").ifBlank { obj.str("countyFips") },
    note = obj.strOrNull("note"),
    created_at = obj.str("created_at").ifBlank { obj.str("createdAt") },
    lat = obj.doubleOrNull("lat"),
    lon = obj.doubleOrNull("lon") ?: obj.doubleOrNull("lng"),
)

internal fun JsonObject.str(key: String, default: String = ""): String =
    this[key]?.jsonPrimitive?.contentOrNull ?: default

internal fun JsonObject.strOrNull(key: String): String? {
    val value = this[key] ?: return null
    if (value is kotlinx.serialization.json.JsonNull) return null
    return value.jsonPrimitive.contentOrNull
}

internal fun JsonObject.bool(key: String): Boolean =
    this[key]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull()
        ?: this[key]?.jsonPrimitive?.content?.let { it == "true" }
        ?: false

internal fun JsonObject.double(key: String): Double =
    this[key]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull() ?: 0.0

internal fun JsonObject.doubleOrNull(key: String): Double? =
    this[key]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()

internal fun JsonObject.intOrNull(key: String): Int? =
    this[key]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.toInt()
