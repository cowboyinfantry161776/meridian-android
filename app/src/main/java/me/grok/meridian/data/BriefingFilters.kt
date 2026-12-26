package me.grok.meridian.data

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

object BriefingFilters {
    private val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private val iso = DateTimeFormatter.ISO_LOCAL_DATE

    fun formatDate(isoDate: String, precision: String = "day"): String {
        val parts = isoDate.split("-")
        if (parts.size < 3) return isoDate
        val year = parts[0]
        val month = parts[1].toIntOrNull() ?: return isoDate
        val day = parts[2].toIntOrNull() ?: return isoDate
        val mon = months.getOrElse(month - 1) { "" }
        return if (precision == "month") "$mon $year" else "$day $mon $year"
    }

    fun inWindow(date: String, window: TimeWindow, anchor: String): Boolean {
        if (window == TimeWindow.All) return true
        val days = daysBetween(date, anchor) ?: return false
        if (days < 0) return false
        return when (window) {
            TimeWindow.Hours48 -> days <= 2
            TimeWindow.Days7 -> days <= 7
            TimeWindow.Quarter -> days <= 92
            TimeWindow.All -> true
        }
    }

    fun daysBetween(date: String, anchor: String): Long? {
        return try {
            val start = LocalDate.parse(date.take(10), iso)
            val end = LocalDate.parse(anchor.take(10), iso)
            java.time.temporal.ChronoUnit.DAYS.between(start, end)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    fun matchesQuery(query: String, vararg fields: String?): Boolean {
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) return true
        return fields.any { it?.lowercase(Locale.US)?.contains(q) == true }
    }

    fun filterActions(
        actions: List<MilitaryAction>,
        theaters: List<Theater>,
        query: String,
        window: TimeWindow,
        anchor: String,
        region: String,
        kind: String,
        theaterId: String,
        watchedOnly: Boolean,
        watched: Set<String>,
    ): List<MilitaryAction> {
        val theaterById = theaters.associateBy { it.id }
        return actions.filter { action ->
            inWindow(action.date, window, anchor) &&
                (kind == "all" || action.kind == kind) &&
                (theaterId == "all" || action.theaterId == theaterId) &&
                (!watchedOnly || action.id in watched) &&
                (region == "all" || theaterById[action.theaterId]?.region == region) &&
                matchesQuery(
                    query,
                    action.title,
                    action.place,
                    action.summary,
                    action.actors,
                    action.source,
                    theaterById[action.theaterId]?.name,
                    kindLabel(action.kind),
                )
        }
    }

    fun filterTheaters(
        theaters: List<Theater>,
        query: String,
        region: String,
    ): List<Theater> = theaters.filter { theater ->
        (region == "all" || theater.region == region) &&
            matchesQuery(query, theater.name, theater.region, theater.parties, theater.summary, theater.countries.joinToString())
    }

    fun filterCyber(
        items: List<CyberIncident>,
        query: String,
        window: TimeWindow,
        anchor: String,
        region: String,
        sector: String,
        watchedOnly: Boolean,
        watched: Set<String>,
    ): List<CyberIncident> = items.filter { item ->
        inWindow(item.date, window, anchor) &&
            (region == "all" || item.region == region) &&
            (sector == "all" || item.sector == sector) &&
            (!watchedOnly || item.id in watched) &&
            matchesQuery(query, item.title, item.place, item.summary, item.actors, item.source, item.sector, item.country, item.region)
    }

    fun filterComms(
        items: List<CommsIncident>,
        query: String,
        window: TimeWindow,
        anchor: String,
        region: String,
        medium: String,
        watchedOnly: Boolean,
        watched: Set<String>,
    ): List<CommsIncident> = items.filter { item ->
        inWindow(item.date, window, anchor) &&
            (region == "all" || item.region == region) &&
            (medium == "all" || item.medium == medium) &&
            (!watchedOnly || item.id in watched) &&
            matchesQuery(query, item.title, item.place, item.summary, item.actors, item.source, item.medium, item.status, item.country)
    }

    fun unifiedFeed(
        actions: List<MilitaryAction>,
        cyber: List<CyberIncident>,
        comms: List<CommsIncident>,
        theaters: List<Theater>,
    ): List<AllFeedItem> {
        val theaterById = theaters.associateBy { it.id }
        val items = buildList {
            actions.forEach { action ->
                val theater = theaterById[action.theaterId]
                add(
                    AllFeedItem(
                        id = action.id,
                        kind = FeedKind.Action,
                        date = action.date,
                        precision = action.precision,
                        title = action.title,
                        meta = listOfNotNull(action.place, theater?.name).joinToString(" · "),
                        kicker = "${kindLabel(action.kind)} · ${levelLabel(action.level)}",
                        lat = action.lat,
                        lng = action.lng,
                        critical = action.level == "critical",
                    ),
                )
            }
            cyber.forEach { item ->
                add(
                    AllFeedItem(
                        id = item.id,
                        kind = FeedKind.Cyber,
                        date = item.date,
                        precision = item.precision,
                        title = item.title,
                        meta = item.place,
                        kicker = "${item.kind.replaceFirstChar { it.uppercase() }} · ${item.sector}",
                        lat = item.lat,
                        lng = item.lng,
                        critical = item.level == "critical",
                    ),
                )
            }
            comms.forEach { item ->
                add(
                    AllFeedItem(
                        id = item.id,
                        kind = FeedKind.Down,
                        date = item.date,
                        precision = item.precision,
                        title = item.title,
                        meta = item.place,
                        kicker = "${statusLabel(item.status)} · ${item.medium}",
                        lat = item.lat,
                        lng = item.lng,
                        critical = item.status != "restored",
                    ),
                )
            }
        }
        return items.sortedWith(compareByDescending<AllFeedItem> { it.date }.thenBy { it.kind.ordinal }.thenBy { it.title })
    }

    fun normalizeBaseUrl(raw: String): String {
        var url = raw.trim()
        if (url.isEmpty()) return DEFAULT_BASE_URL
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            url = "https://$url"
        }
        if (url.startsWith("http://") && !isLoopbackHttp(url)) {
            url = "https://" + url.removePrefix("http://")
        }
        return url.trimEnd('/')
    }

    private fun isLoopbackHttp(url: String): Boolean {
        val host = url.removePrefix("http://").substringBefore('/').substringBefore(':').lowercase()
        return host == "localhost" || host == "127.0.0.1" || host == "10.0.2.2"
    }
}
