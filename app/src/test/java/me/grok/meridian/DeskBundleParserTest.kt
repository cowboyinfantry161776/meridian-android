package me.grok.meridian

import com.google.common.truth.Truth.assertThat
import me.grok.meridian.data.DeskBundleParser
import me.grok.meridian.data.parseJsLiteral
import org.junit.Test

class DeskBundleParserTest {
    @Test
    fun parsesTheaterAndActionLiteralsFromDeskSnippet() {
        val js = resource("desk-snippet.js")
        val theaters = DeskBundleParser.parseTheaters(js)
        val actions = DeskBundleParser.parseFallbackActions(js)
        val cyber = DeskBundleParser.parseFallbackCyber(js)
        assertThat(theaters.map { it.id }).contains("ru-ua")
        assertThat(theaters.first { it.id == "ru-ua" }.weekEvents).isEqualTo(1011)
        assertThat(actions).isNotEmpty()
        assertThat(actions.first().theaterId).isEqualTo("ru-ua")
        assertThat(cyber).isNotEmpty()
        assertThat(cyber.first().sector).isNotEmpty()
    }

    @Test
    fun discoversServerFunctionIds() {
        val js = resource("desk-fns-snippet.js")
        val ids = DeskBundleParser.parseServerFns(js)
        assertThat(ids.briefingGet).hasLength(64)
        assertThat(ids.briefingRefresh).hasLength(64)
        assertThat(ids.views).hasLength(64)
        assertThat(ids.civilBoard).isEqualTo(DeskBundleParser.FALLBACK_IDS.civilBoard)
    }

    @Test
    fun findsDeskAssetInHtml() {
        val html = """<link rel="modulepreload" href="/assets/desk-BQ9sZNbX.js"/>"""
        assertThat(DeskBundleParser.findDeskAsset(html)).isEqualTo("/assets/desk-BQ9sZNbX.js")
    }

    @Test
    fun parsesBacktickObjectLiteral() {
        val value = parseJsLiteral("{id:`ru-ua`,weekEvents:1011,countries:[`Ukraine`,`Russia`],lat:48.4}")
        assertThat(value.toString()).contains("ru-ua")
    }

    private fun resource(name: String): String =
        checkNotNull(javaClass.classLoader!!.getResource(name)).readText()
}
