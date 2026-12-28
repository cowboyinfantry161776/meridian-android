package me.grok.meridian.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

const val DEFAULT_BASE_URL = "https://dailybriefing-fa.grok.me"
const val DEFAULT_ANCHOR = "2026-12-12"

@Serializable
data class Theater(
    val id: String,
    val name: String,
    val region: String,
    val level: String,
    val since: String = "",
    val parties: String = "",
    val trend: String = "",
    val weekEvents: Int? = null,
    val summary: String = "",
    val countries: List<String> = emptyList(),
    val lat: Double = 0.0,
    val lng: Double = 0.0,
)

@Serializable
data class MilitaryAction(
    val id: String,
    val theaterId: String = "",
    val date: String,
    val precision: String = "day",
    val kind: String,
    val level: String,
    val place: String,
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val title: String,
    val summary: String = "",
    val actors: String = "",
    val source: String = "",
    val url: String? = null,
)

@Serializable
data class CyberIncident(
    val id: String,
    val date: String,
    val precision: String = "day",
    val kind: String = "intrusion",
    val level: String = "watch",
    val sector: String = "",
    val country: String? = null,
    val region: String = "",
    val place: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val title: String,
    val summary: String = "",
    val actors: String = "",
    val source: String = "",
    val url: String? = null,
)

@Serializable
data class CommsIncident(
    val id: String,
    val date: String,
    val precision: String = "day",
    val medium: String = "",
    val status: String = "",
    val level: String = "watch",
    val country: String? = null,
    val region: String = "",
    val place: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val title: String,
    val summary: String = "",
    val actors: String = "",
    val source: String = "",
    val url: String? = null,
)

@Serializable
data class Briefing(
    val anchor: String = DEFAULT_ANCHOR,
    val fetchedAt: String = "",
    val live: Boolean = false,
    val stale: Boolean = false,
    val note: String = "",
    val actions: List<MilitaryAction> = emptyList(),
    val cyber: List<CyberIncident> = emptyList(),
    val comms: List<CommsIncident> = emptyList(),
    val cyberLive: Boolean = false,
    val commsLive: Boolean = false,
    val cyberNote: String = "",
    val commsNote: String = "",
)

@Serializable
data class CivilSession(
    val token: String = "",
    val tier: String = "new",
    val canVouch: Boolean = false,
    val canDispute: Boolean = false,
    val shadowMuted: Boolean = false,
)

@Serializable
data class CivilAdmin(
    val configured: Boolean = false,
    val unlocked: Boolean = false,
)

@Serializable
data class CivilReport(
    val id: String = "",
    val category: String = "other",
    val status: String = "",
    val own: Boolean = false,
    val county_name: String = "",
    val county_fips: String = "",
    val note: String? = null,
    val created_at: String = "",
    val lat: Double? = null,
    val lon: Double? = null,
    val pendingSync: Boolean = false,
)

@Serializable
data class CivilBoard(
    val session: CivilSession = CivilSession(),
    val reports: List<CivilReport> = emptyList(),
    val scores: List<JsonObject> = emptyList(),
    val admin: CivilAdmin = CivilAdmin(),
)

@Serializable
data class ServerFnIds(
    val briefingGet: String,
    val briefingRefresh: String,
    val views: String,
    val civilBoard: String,
    val civilSubmit: String = "",
    val civilDispute: String = "",
    val civilVouch: String = "",
)

@Serializable
data class NwsAlert(
    val id: String = "",
    val event: String = "",
    val severity: String = "",
    val urgency: String = "",
    val headline: String = "",
    val area: String = "",
    val sent: String = "",
    val expires: String = "",
    val counties: List<String> = emptyList(),
)

@Serializable
data class DeskSnapshot(
    val baseUrl: String,
    val savedAtEpochMs: Long,
    val views: Int? = null,
    val briefing: Briefing,
    val theaters: List<Theater> = emptyList(),
    val civil: CivilBoard? = null,
    val civilHours: Int = 24,
    val fromCache: Boolean = false,
    val staleNetwork: Boolean = false,
    val warning: String? = null,
    val nws: List<NwsAlert> = emptyList(),
    val nwsLive: Boolean = false,
)

data class ReportDetail(
    val id: String,
    val kicker: String,
    val whenLabel: String,
    val title: String,
    val meta: String,
    val summary: String,
    val notedLabel: String,
    val noted: String,
    val source: String,
    val url: String?,
    val tone: String,
    val critical: Boolean,
)

enum class TimeWindow(val id: String, val label: String) {
    Hours48("48h", "48 hours"),
    Days7("7d", "7 days"),
    Quarter("90d", "Quarter"),
    All("all", "All on file"),
}

enum class DeskTab(val label: String) {
    Actions("Actions"),
    Theaters("Theaters"),
    Cyber("Cyber"),
    All("All"),
    Down("Down"),
    Civil("Civil"),
    Watched("Watched"),
}

enum class FeedKind(val badge: String) {
    Action("Action"),
    Cyber("Cyber"),
    Down("Down"),
}

enum class CivilMode(val label: String) {
    Board("Board"),
    State("State"),
    County("County"),
}

data class AllFeedItem(
    val id: String,
    val kind: FeedKind,
    val date: String,
    val precision: String,
    val title: String,
    val meta: String,
    val kicker: String,
    val lat: Double,
    val lng: Double,
    val critical: Boolean,
)

val ACTION_KINDS = listOf(
    "missile" to "Missile",
    "airstrike" to "Air strike",
    "drone" to "Drone",
    "ground" to "Ground",
    "naval" to "Naval",
    "artillery" to "Artillery",
    "raid" to "Raid",
)

val REGIONS = listOf("Europe", "Middle East", "Africa", "Asia-Pacific", "Americas")

val CYBER_SECTORS = listOf("Government", "Industry", "Finance", "Logistics", "Campaign")

val CIVIL_HOURS = listOf(6 to "6 hours", 24 to "24 hours", 72 to "3 days")

val CIVIL_CATEGORIES = listOf(
    "flood" to "Flood",
    "downed_lines" to "Downed lines",
    "road_closure" to "Road closure",
    "medical" to "Medical",
    "security" to "Security",
    "other" to "Other",
)

fun kindLabel(kind: String): String =
    ACTION_KINDS.firstOrNull { it.first == kind }?.second ?: kind.replaceFirstChar { it.uppercase() }

fun levelLabel(level: String): String = when (level) {
    "critical" -> "Critical"
    "high" -> "High"
    "elevated" -> "Elevated"
    else -> "Watch"
}

fun statusLabel(status: String): String = when (status) {
    "down" -> "Down"
    "degraded" -> "Degraded"
    "restored" -> "Restored"
    else -> status.replaceFirstChar { it.uppercase() }
}

fun civilCategoryLabel(id: String): String =
    CIVIL_CATEGORIES.firstOrNull { it.first == id }?.second ?: "Other"

private val NWS_RANK = mapOf("Extreme" to 3, "Severe" to 2, "Moderate" to 1)

fun nwsByCounty(alerts: List<NwsAlert>, stateFips: String? = null): Map<String, String> {
    val out = linkedMapOf<String, String>()
    for (alert in alerts) {
        for (fips in alert.counties) {
            if (stateFips != null && !fips.startsWith(stateFips)) continue
            val next = NWS_RANK[alert.severity] ?: continue
            val current = out[fips]
            if (current == null || next > (NWS_RANK[current] ?: 0)) out[fips] = alert.severity
        }
    }
    return out
}
