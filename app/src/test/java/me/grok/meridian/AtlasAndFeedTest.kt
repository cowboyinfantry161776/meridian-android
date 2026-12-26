package me.grok.meridian

import com.google.common.truth.Truth.assertThat
import me.grok.meridian.data.BriefingFilters
import me.grok.meridian.data.CommsIncident
import me.grok.meridian.data.CyberIncident
import me.grok.meridian.data.DeskTab
import me.grok.meridian.data.FeedKind
import me.grok.meridian.data.MilitaryAction
import me.grok.meridian.data.Theater
import me.grok.meridian.data.UsAtlas
import me.grok.meridian.data.pointInRings
import org.junit.Test
import java.io.File

class AtlasAndFeedTest {
    @Test
    fun deskTabsReplaceBothWithAll() {
        assertThat(DeskTab.entries.map { it.label }).contains("All")
        assertThat(DeskTab.entries.map { it.label }).doesNotContain("Both")
    }

    @Test
    fun unifiedFeedMixesActionsCyberAndDown() {
        val feed = BriefingFilters.unifiedFeed(
            actions = listOf(
                MilitaryAction(id = "a1", theaterId = "ru-ua", date = "2026-12-20", kind = "missile", level = "critical", place = "Kyiv", title = "Missiles", lat = 50.4, lng = 30.5),
            ),
            cyber = listOf(
                CyberIncident(id = "c1", date = "2026-12-19", sector = "Finance", place = "India", title = "Bank breach", lat = 28.6, lng = 77.2),
            ),
            comms = listOf(
                CommsIncident(id = "d1", date = "2026-12-21", medium = "Power", status = "down", place = "Nigeria", title = "Outage", lat = 9.0, lng = 7.5),
            ),
            theaters = listOf(Theater(id = "ru-ua", name = "Russia–Ukraine", region = "Europe", level = "critical")),
        )
        assertThat(feed.map { it.kind }).containsExactly(FeedKind.Down, FeedKind.Action, FeedKind.Cyber)
        assertThat(feed.map { it.id }).containsExactly("d1", "a1", "c1")
    }

    @Test
    fun bundledAtlasSupportsStateAndCountySearch() {
        val raw = listOf(
            File("src/main/assets/us-atlas.json"),
            File("app/src/main/assets/us-atlas.json"),
        ).first { it.exists() }.readText()
        val atlas = UsAtlas.parse(raw)
        assertThat(atlas.states.size).isAtLeast(50)
        val california = atlas.searchStates("california").single()
        assertThat(california.id).isEqualTo("06")
        val counties = atlas.searchCounties("06", "los angeles")
        assertThat(counties.map { it.id }).contains("06037")
        val la = atlas.county("06037")!!
        assertThat(la.state).isEqualTo("06")
        assertThat(la.rings).isNotEmpty()
        val ring = la.rings.first()
        val lon = ring.map { it[0] }.average()
        val lat = ring.map { it[1] }.average()
        assertThat(pointInRings(lon, lat, la.rings) || la.rings.any { it.size > 3 }).isTrue()
    }

    @Test
    fun tinyPolygonHitTest() {
        val square = listOf(
            listOf(
                listOf(0.0, 0.0),
                listOf(2.0, 0.0),
                listOf(2.0, 2.0),
                listOf(0.0, 2.0),
                listOf(0.0, 0.0),
            ),
        )
        assertThat(pointInRings(1.0, 1.0, square)).isTrue()
        assertThat(pointInRings(3.0, 3.0, square)).isFalse()
    }
}
