package me.grok.meridian

import com.google.common.truth.Truth.assertThat
import me.grok.meridian.data.BriefingFilters
import me.grok.meridian.data.DEFAULT_BASE_URL
import me.grok.meridian.data.DeskBundleParser
import me.grok.meridian.data.MeridianClient
import me.grok.meridian.data.Seroval
import me.grok.meridian.data.briefingFrom
import me.grok.meridian.data.civilBoardFrom
import org.junit.Test

class MeridianLiveClientTest {
    private val client = MeridianClient()

    @Test
    fun loadsLiveDeskHomepageBundleAndBriefing() {
        val html = client.getText(DEFAULT_BASE_URL, "/")
        assertThat(html).contains("Meridian")
        val desk = DeskBundleParser.findDeskAsset(html)
        assertThat(desk).isNotNull()
        val js = client.getText(DEFAULT_BASE_URL, desk!!)
        val ids = DeskBundleParser.parseServerFns(js)
        val theaters = DeskBundleParser.parseTheaters(js)
        assertThat(theaters).isNotEmpty()
        val briefing = briefingFrom(client.callGet(DEFAULT_BASE_URL, ids.briefingGet))
        assertThat(briefing.actions).isNotEmpty()
        val views = client.fetchViews(DEFAULT_BASE_URL, ids.views)
        assertThat(views).isNotNull()
        val civil = civilBoardFrom(
            client.callPost(
                DEFAULT_BASE_URL,
                ids.civilBoard,
                Seroval.encodeDataMap(mapOf("token" to null, "hours" to 24, "adminToken" to null)),
            ),
        )
        assertThat(civil.session.token).isNotEmpty()
        assertThat(BriefingFilters.normalizeBaseUrl(DEFAULT_BASE_URL)).isEqualTo(DEFAULT_BASE_URL)
    }
}
