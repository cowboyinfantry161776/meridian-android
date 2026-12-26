package me.grok.meridian

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.grok.meridian.data.Seroval
import me.grok.meridian.data.briefingFrom
import me.grok.meridian.data.civilBoardFrom
import org.junit.Test

class SerovalTest {
    @Test
    fun decodesLiveBriefingFixture() {
        val raw = resource("briefing.seroval.json")
        val result = Seroval.decodeResult(raw).jsonObject
        val briefing = briefingFrom(result)
        assertThat(briefing.anchor).isEqualTo("2026-12-21")
        assertThat(briefing.live).isTrue()
        assertThat(briefing.stale).isFalse()
        assertThat(briefing.actions).isNotEmpty()
        assertThat(briefing.actions.first().title).isNotEmpty()
        assertThat(briefing.cyber).isNotEmpty()
        assertThat(briefing.comms).isNotEmpty()
        assertThat(result["live"]!!.jsonPrimitive.boolean).isTrue()
    }

    @Test
    fun decodesCivilBoardFixture() {
        val raw = resource("civil-board.seroval.json")
        val board = civilBoardFrom(Seroval.decodeResult(raw).jsonObject)
        assertThat(board.session.token).isNotEmpty()
        assertThat(board.session.tier).isEqualTo("new")
        assertThat(board.admin.configured).isTrue()
        assertThat(board.reports).isEmpty()
    }

    @Test
    fun encodesCivilBoardRequest() {
        val encoded = Seroval.encodeDataMap(
            mapOf("token" to null, "hours" to 24, "adminToken" to null),
        )
        assertThat(encoded).contains("\"hours\"")
        assertThat(encoded).contains("\"f\":127")
        val decoded = Seroval.decode(encoded).jsonObject
        assertThat(decoded["data"]!!.jsonObject["hours"]!!.jsonPrimitive.int).isEqualTo(24)
    }

    @Test
    fun encodesUndefinedPostBody() {
        val decoded = Seroval.decode(Seroval.encodeUndefined())
        assertThat(decoded.toString()).isEqualTo("null")
    }

    private fun resource(name: String): String =
        checkNotNull(javaClass.classLoader!!.getResource(name)).readText()
}
