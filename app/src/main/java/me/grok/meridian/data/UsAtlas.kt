package me.grok.meridian.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class AtlasRingPoint(val lon: Double, val lat: Double)

@Serializable
data class AtlasShape(
    val id: String,
    val name: String,
    val rings: List<List<List<Double>>> = emptyList(),
)

@Serializable
data class AtlasCounty(
    val id: String,
    val name: String,
    val state: String,
    val rings: List<List<List<Double>>> = emptyList(),
)

@Serializable
data class UsAtlasFile(
    val states: List<AtlasShape> = emptyList(),
    val counties: List<AtlasCounty> = emptyList(),
)

@Serializable
data class WorldOutlineFile(
    val countries: List<AtlasShape> = emptyList(),
)

data class GeoBounds(
    val minLon: Double,
    val minLat: Double,
    val maxLon: Double,
    val maxLat: Double,
) {
    val width: Double get() = (maxLon - minLon).coerceAtLeast(0.01)
    val height: Double get() = (maxLat - minLat).coerceAtLeast(0.01)
}

class UsAtlas(
    val states: List<AtlasShape>,
    val counties: List<AtlasCounty>,
) {
    private val statesById = states.associateBy { it.id }
    private val countiesById = counties.associateBy { it.id }
    private val countiesByState = counties.groupBy { it.state }

    fun state(id: String): AtlasShape? = statesById[id]

    fun county(id: String): AtlasCounty? = countiesById[id]

    fun countiesIn(stateId: String): List<AtlasCounty> = countiesByState[stateId].orEmpty()

    fun searchStates(query: String): List<AtlasShape> {
        val q = query.trim()
        if (q.isEmpty()) return states
        return states.filter {
            BriefingFilters.matchesQuery(q, it.name, it.id, STATE_ABBR[it.id])
        }
    }

    fun searchCounties(stateId: String, query: String): List<AtlasCounty> {
        val pool = countiesIn(stateId)
        val q = query.trim()
        if (q.isEmpty()) return pool
        return pool.filter { BriefingFilters.matchesQuery(q, it.name, it.id) }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(raw: String): UsAtlas {
            val file = json.decodeFromString<UsAtlasFile>(raw)
            return UsAtlas(file.states, file.counties)
        }

        fun parseWorld(raw: String): List<AtlasShape> =
            json.decodeFromString<WorldOutlineFile>(raw).countries
    }
}

fun boundsOf(rings: List<List<List<Double>>>): GeoBounds? {
    var minLon = Double.POSITIVE_INFINITY
    var minLat = Double.POSITIVE_INFINITY
    var maxLon = Double.NEGATIVE_INFINITY
    var maxLat = Double.NEGATIVE_INFINITY
    var any = false
    rings.forEach { ring ->
        ring.forEach { pt ->
            if (pt.size >= 2) {
                any = true
                minLon = minOf(minLon, pt[0])
                maxLon = maxOf(maxLon, pt[0])
                minLat = minOf(minLat, pt[1])
                maxLat = maxOf(maxLat, pt[1])
            }
        }
    }
    return if (any) GeoBounds(minLon, minLat, maxLon, maxLat) else null
}

fun pointInRings(lon: Double, lat: Double, rings: List<List<List<Double>>>): Boolean {
    // Even-odd across rings so holes still read as interior of the outer ring
    // when the county is stored as a single outer ring, which is the common case.
    var inside = false
    rings.forEach { ring ->
        if (pointInRing(lon, lat, ring)) inside = !inside
    }
    return inside
}

private fun pointInRing(lon: Double, lat: Double, ring: List<List<Double>>): Boolean {
    var inside = false
    var j = ring.lastIndex
    for (i in ring.indices) {
        val xi = ring[i].getOrNull(0) ?: continue
        val yi = ring[i].getOrNull(1) ?: continue
        val xj = ring[j].getOrNull(0) ?: continue
        val yj = ring[j].getOrNull(1) ?: continue
        val intersect = ((yi > lat) != (yj > lat)) &&
            (lon < (xj - xi) * (lat - yi) / ((yj - yi).takeIf { it != 0.0 } ?: 1e-12) + xi)
        if (intersect) inside = !inside
        j = i
    }
    return inside
}

fun countyForReport(atlas: UsAtlas, report: CivilReport): AtlasCounty? {
    val fips = report.county_fips.filter { it.isDigit() }.padStart(5, '0')
    atlas.county(fips)?.let { return it }
    if (report.county_name.isBlank()) return null
    return atlas.counties.firstOrNull { it.name.equals(report.county_name, ignoreCase = true) }
}

val STATE_ABBR = mapOf(
    "01" to "AL", "02" to "AK", "04" to "AZ", "05" to "AR", "06" to "CA",
    "08" to "CO", "09" to "CT", "10" to "DE", "11" to "DC", "12" to "FL",
    "13" to "GA", "15" to "HI", "16" to "ID", "17" to "IL", "18" to "IN",
    "19" to "IA", "20" to "KS", "21" to "KY", "22" to "LA", "23" to "ME",
    "24" to "MD", "25" to "MA", "26" to "MI", "27" to "MN", "28" to "MS",
    "29" to "MO", "30" to "MT", "31" to "NE", "32" to "NV", "33" to "NH",
    "34" to "NJ", "35" to "NM", "36" to "NY", "37" to "NC", "38" to "ND",
    "39" to "OH", "40" to "OK", "41" to "OR", "42" to "PA", "44" to "RI",
    "45" to "SC", "46" to "SD", "47" to "TN", "48" to "TX", "49" to "UT",
    "50" to "VT", "51" to "VA", "53" to "WA", "54" to "WV", "55" to "WI",
    "56" to "WY", "60" to "AS", "66" to "GU", "69" to "MP", "72" to "PR",
    "78" to "VI",
)
