package me.grok.meridian

import com.google.common.truth.Truth.assertThat
import me.grok.meridian.data.BriefingFilters
import me.grok.meridian.data.MilitaryAction
import me.grok.meridian.data.Theater
import me.grok.meridian.data.TimeWindow
import org.junit.Test

class BriefingFiltersTest {
    private val theaters = listOf(
        Theater(id = "ru-ua", name = "Russia–Ukraine", region = "Europe", level = "critical"),
        Theater(id = "gulf", name = "Iran, the Gulf, and Hormuz", region = "Middle East", level = "elevated"),
    )
    private val actions = listOf(
        MilitaryAction(id = "a1", theaterId = "ru-ua", date = "2026-12-20", kind = "missile", level = "critical", place = "Kyiv", title = "Missiles on Kyiv"),
        MilitaryAction(id = "a2", theaterId = "gulf", date = "2026-12-10", kind = "naval", level = "elevated", place = "Hormuz", title = "Tankers off Hormuz"),
    )

    @Test
    fun sevenDayWindowUsesHeldFileAnchor() {
        assertThat(BriefingFilters.inWindow("2026-12-20", TimeWindow.Days7, "2026-12-21")).isTrue()
        assertThat(BriefingFilters.inWindow("2026-12-10", TimeWindow.Days7, "2026-12-21")).isFalse()
        assertThat(BriefingFilters.inWindow("2026-12-10", TimeWindow.Quarter, "2026-12-21")).isTrue()
    }

    @Test
    fun filtersByRegionKindAndQuery() {
        val filtered = BriefingFilters.filterActions(
            actions = actions,
            theaters = theaters,
            query = "kyiv",
            window = TimeWindow.All,
            anchor = "2026-12-21",
            region = "Europe",
            kind = "missile",
            theaterId = "all",
            watchedOnly = false,
            watched = emptySet(),
        )
        assertThat(filtered.map { it.id }).containsExactly("a1")
    }

    @Test
    fun formatsHeldFileDatesLikeTheDesk() {
        assertThat(BriefingFilters.formatDate("2026-12-12")).isEqualTo("12 Dec 2026")
    }

    @Test
    fun normalizesBaseUrl() {
        assertThat(BriefingFilters.normalizeBaseUrl("dailybriefing-fa.grok.me/"))
            .isEqualTo("https://dailybriefing-fa.grok.me")
        assertThat(BriefingFilters.normalizeBaseUrl("")).isEqualTo("https://dailybriefing-fa.grok.me")
        assertThat(BriefingFilters.normalizeBaseUrl("http://dailybriefing-fa.grok.me/"))
            .isEqualTo("https://dailybriefing-fa.grok.me")
    }
}
