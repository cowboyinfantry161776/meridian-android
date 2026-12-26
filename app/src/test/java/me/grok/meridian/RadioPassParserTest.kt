package me.grok.meridian

import com.google.common.truth.Truth.assertThat
import me.grok.meridian.data.RadioPassException
import me.grok.meridian.data.RadioPassParser
import org.junit.Assert.assertThrows
import org.junit.Test

class RadioPassParserTest {
    @Test
    fun parsesDeskExampleAndRoundsToThreeDecimals() {
        val pass = RadioPassParser.parse("MR1 F 3853.82N/07702.16W water over the bridge")
        assertThat(pass.category).isEqualTo("flood")
        assertThat(pass.lat).isEqualTo(38.897)
        assertThat(pass.lon).isEqualTo(-77.036)
        assertThat(pass.note).isEqualTo("water over the bridge")
        assertThat(pass.packet).isEqualTo("MR1 F 3853.82N/07702.16W water over the bridge")
    }

    @Test
    fun mapsEveryCategoryLetter() {
        assertThat(RadioPassParser.parse("MR1 F 0000.00N/00000.00E").category).isEqualTo("flood")
        assertThat(RadioPassParser.parse("MR1 L 0000.00N/00000.00E").category).isEqualTo("downed_lines")
        assertThat(RadioPassParser.parse("MR1 R 0000.00N/00000.00E").category).isEqualTo("road_closure")
        assertThat(RadioPassParser.parse("MR1 M 0000.00N/00000.00E").category).isEqualTo("medical")
        assertThat(RadioPassParser.parse("MR1 S 0000.00N/00000.00E").category).isEqualTo("security")
        assertThat(RadioPassParser.parse("MR1 O 0000.00N/00000.00E").category).isEqualTo("other")
    }

    @Test
    fun convertsSouthernAndEasternHemispheres() {
        val pass = RadioPassParser.parse("MR1 O 3352.10S/15112.50E")
        assertThat(pass.lat).isEqualTo(-33.868)
        assertThat(pass.lon).isEqualTo(151.208)
        assertThat(pass.note).isNull()
    }

    @Test
    fun rejectsPacketsLongerThanSixtySevenCharacters() {
        val tooLong = "MR1 F 3853.82N/07702.16W " + "x".repeat(43)
        assertThat(tooLong.length).isGreaterThan(67)
        val error = assertThrows(RadioPassException::class.java) { RadioPassParser.parse(tooLong) }
        assertThat(error.message).isEqualTo("That pass is longer than one packet.")
    }

    @Test
    fun rejectsMalformedPackets() {
        val error = assertThrows(RadioPassException::class.java) {
            RadioPassParser.parse("NOT A PASS")
        }
        assertThat(error.message).isEqualTo("That is not a Meridian radio pass.")
    }

    @Test
    fun rejectsMinutesAtOrAboveSixty() {
        val error = assertThrows(RadioPassException::class.java) {
            RadioPassParser.parse("MR1 F 3860.00N/07702.16W")
        }
        assertThat(error.message).isEqualTo("That pass has a bad position.")
    }

    @Test
    fun rejectsNotesLongerThanFortyCharacters() {
        val note = "n".repeat(41)
        val packet = "MR1 F 3853.82N/07702.16W $note"
        // 67-char cap fires first when the packet itself is too long.
        if (packet.length > 67) {
            val error = assertThrows(RadioPassException::class.java) { RadioPassParser.parse(packet) }
            assertThat(error.message).isEqualTo("That pass is longer than one packet.")
        }
        val shortPos = "MR1 F 0000.00N/00000.00E $note"
        if (shortPos.length <= 67) {
            val error = assertThrows(RadioPassException::class.java) { RadioPassParser.parse(shortPos) }
            assertThat(error.message).isEqualTo("That note is too long for one packet.")
        }
    }

    @Test
    fun trimsWhitespaceAroundThePacket() {
        val pass = RadioPassParser.parse("  MR1 M 3853.82N/07702.16W  ")
        assertThat(pass.category).isEqualTo("medical")
        assertThat(pass.note).isNull()
    }
}
