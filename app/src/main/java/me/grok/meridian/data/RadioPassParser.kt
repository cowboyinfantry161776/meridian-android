package me.grok.meridian.data

/**
 * Parser for Meridian radio passes. Matches the live desk at dailybriefing-fa.grok.me:
 *
 * `MR1 <F|L|R|M|S|O> <DDMM.MM[NS]>/<DDDMM.MM[EW]> [note]`
 *
 * Packets are at most 67 characters. Notes are at most 40 characters.
 * Coordinates convert from DDMM.MM / DDDMM.MM to decimal degrees rounded to 3 places.
 */
object RadioPassParser {
    const val MAX_PACKET = 67
    const val MAX_NOTE = 40

    private val packet = Regex(
        """^MR1 ([FLRMSO]) (\d{4}\.\d{2}[NS])/(\d{5}\.\d{2}[EW])(?: (.+))?$""",
    )

    private val categories = mapOf(
        "F" to "flood",
        "L" to "downed_lines",
        "R" to "road_closure",
        "M" to "medical",
        "S" to "security",
        "O" to "other",
    )

    fun parse(raw: String): RadioPass {
        val text = raw.trim()
        if (text.length > MAX_PACKET) {
            throw RadioPassException("That pass is longer than one packet.")
        }
        val match = packet.matchEntire(text)
            ?: throw RadioPassException("That is not a Meridian radio pass.")
        val category = categories[match.groupValues[1]]
            ?: throw RadioPassException("That pass has a bad category.")
        val note = match.groupValues.getOrNull(4)?.trim()?.ifBlank { null }
        if (note != null && note.length > MAX_NOTE) {
            throw RadioPassException("That note is too long for one packet.")
        }
        val lat = round3(decodeCoordinate(match.groupValues[2], degreeDigits = 2))
        val lon = round3(decodeCoordinate(match.groupValues[3], degreeDigits = 3))
        if (lat < -90.0 || lat > 90.0 || lon < -180.0 || lon > 180.0) {
            throw RadioPassException("That point cannot go on the radio.")
        }
        return RadioPass(
            packet = text,
            category = category,
            lat = lat,
            lon = lon,
            note = note,
        )
    }

    fun parseOrNull(raw: String): RadioPass? = runCatching { parse(raw) }.getOrNull()

    internal fun decodeCoordinate(token: String, degreeDigits: Int): Double {
        if (token.length < degreeDigits + 2) {
            throw RadioPassException("That pass has a bad position.")
        }
        val hemisphere = token.last()
        val body = token.dropLast(1)
        val degrees = body.take(degreeDigits).toDoubleOrNull()
        val minutes = body.drop(degreeDigits).toDoubleOrNull()
        if (degrees == null || minutes == null || !degrees.isFinite() || !minutes.isFinite() || minutes >= 60.0) {
            throw RadioPassException("That pass has a bad position.")
        }
        val signed = degrees + minutes / 60.0
        return if (hemisphere == 'S' || hemisphere == 'W') -signed else signed
    }

    private fun round3(value: Double): Double = Math.round(value * 1000.0) / 1000.0
}

data class RadioPass(
    val packet: String,
    val category: String,
    val lat: Double,
    val lon: Double,
    val note: String?,
)

class RadioPassException(message: String) : Exception(message)
