package me.grok.meridian.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.grok.meridian.data.AllFeedItem
import me.grok.meridian.data.AtlasCounty
import me.grok.meridian.data.AtlasShape
import me.grok.meridian.data.CivilReport
import me.grok.meridian.data.FeedKind
import me.grok.meridian.data.GeoBounds
import me.grok.meridian.data.boundsOf
import me.grok.meridian.data.pointInRings
import me.grok.meridian.ui.theme.Accent
import me.grok.meridian.ui.theme.Cyber
import me.grok.meridian.ui.theme.Down
import me.grok.meridian.ui.theme.Ink
import me.grok.meridian.ui.theme.InkSoft
import me.grok.meridian.ui.theme.Land
import me.grok.meridian.ui.theme.Paper
import me.grok.meridian.ui.theme.PaperInk
import me.grok.meridian.ui.theme.Rule

@Composable
fun WorldPlateMap(
    countries: List<AtlasShape>,
    items: List<AllFeedItem>,
    onSelect: (AllFeedItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bounds = GeoBounds(-180.0, -60.0, 180.0, 80.0)
    Column(modifier.fillMaxWidth().background(Paper).border(1.dp, Rule)) {
        Text(
            "Plate",
            color = PaperInk,
            modifier = Modifier.padding(start = 12.dp, top = 8.dp),
        )
        Text(
            "Circles are military. Blue diamonds are cyber. Teal squares are down.",
            color = InkSoft,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .pointerInput(items, bounds) {
                    detectTapGestures { tap ->
                        val hit = items.minByOrNull { item ->
                            val p = project(item.lng, item.lat, bounds, size.width.toFloat(), size.height.toFloat())
                            (p - tap).getDistance()
                        }
                        if (hit != null) {
                            val p = project(hit.lng, hit.lat, bounds, size.width.toFloat(), size.height.toFloat())
                            if ((p - tap).getDistance() <= 28f) onSelect(hit)
                        }
                    }
                },
        ) {
            drawRect(Paper)
            countries.forEach { drawShape(it.rings, bounds, Land, Ink.copy(alpha = 0.35f)) }
            items.forEach { item ->
                val p = project(item.lng, item.lat, bounds, size.width, size.height)
                drawMarker(p, item.kind)
            }
        }
    }
}

@Composable
fun CivilPlateMap(
    reports: List<CivilReport>,
    onSelect: (CivilReport) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pins = reports.filter { it.lat != null && it.lon != null }
    val bounds = GeoBounds(-125.0, 24.0, -66.0, 50.0)
    Column(modifier.fillMaxWidth().background(Paper).border(1.dp, Rule)) {
        Text(
            "Civil plate",
            color = PaperInk,
            modifier = Modifier.padding(start = 12.dp, top = 8.dp),
        )
        Text(
            "Filled pins are on the board. Hollow pins are waiting to sync.",
            color = InkSoft,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .pointerInput(pins, bounds) {
                    detectTapGestures { tap ->
                        val hit = pins.minByOrNull { report ->
                            val p = project(report.lon ?: 0.0, report.lat ?: 0.0, bounds, size.width.toFloat(), size.height.toFloat())
                            (p - tap).getDistance()
                        }
                        if (hit != null) {
                            val p = project(hit.lon ?: 0.0, hit.lat ?: 0.0, bounds, size.width.toFloat(), size.height.toFloat())
                            if ((p - tap).getDistance() <= 28f) onSelect(hit)
                        }
                    }
                },
        ) {
            drawRect(Paper)
            pins.forEach { report ->
                val p = project(report.lon ?: 0.0, report.lat ?: 0.0, bounds, size.width, size.height)
                if (report.pendingSync) {
                    drawCircle(Accent, radius = 8f, center = p, style = Stroke(width = 2.6f))
                    drawCircle(Paper, radius = 4.5f, center = p)
                } else {
                    drawCircle(Accent, radius = 6.5f, center = p)
                }
            }
        }
    }
}

@Composable
fun StateCountyMap(
    state: AtlasShape,
    counties: List<AtlasCounty>,
    selectedCountyId: String?,
    onCounty: (AtlasCounty) -> Unit,
    nws: Map<String, String> = emptyMap(),
    modifier: Modifier = Modifier,
) {
    val bounds = remember(state.id, counties) {
        boundsOf(state.rings + counties.flatMap { it.rings }) ?: GeoBounds(-125.0, 24.0, -66.0, 50.0)
    }
    Column(modifier.fillMaxWidth().background(Paper).border(1.dp, Rule)) {
        Text(
            state.name,
            color = PaperInk,
            modifier = Modifier.padding(start = 12.dp, top = 8.dp),
        )
        Text(
            if (nws.isEmpty()) "Tap a county to open its plate."
            else "Sienna outline is an extreme NWS alert. Solid ink is severe. A dashed line is moderate.",
            color = InkSoft,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .pointerInput(counties, bounds) {
                    detectTapGestures { tap ->
                        val lonLat = unproject(tap, bounds, size.width.toFloat(), size.height.toFloat())
                        val hit = counties.firstOrNull { pointInRings(lonLat.first, lonLat.second, it.rings) }
                        if (hit != null) onCounty(hit)
                    }
                },
        ) {
            drawRect(Paper)
            counties.forEach { county ->
                val fill = if (county.id == selectedCountyId) Accent.copy(alpha = 0.45f) else Land
                val mark = nwsStroke(nws[county.id])
                if (mark == null) {
                    drawShape(county.rings, bounds, fill, Ink.copy(alpha = 0.55f))
                } else {
                    drawShape(county.rings, bounds, fill, mark.first, strokeWidth = mark.second, dashed = mark.third)
                }
            }
            drawShape(state.rings, bounds, Color.Transparent, Ink, strokeWidth = 2.4f)
        }
    }
}

@Composable
fun CountySilhouetteMap(
    county: AtlasCounty,
    stateName: String,
    nws: Map<String, String> = emptyMap(),
    modifier: Modifier = Modifier,
) {
    val bounds = remember(county.id) { boundsOf(county.rings) ?: GeoBounds(-1.0, -1.0, 1.0, 1.0) }
    Column(modifier.fillMaxWidth().background(Paper).border(1.dp, Rule)) {
        Text(
            county.name,
            color = PaperInk,
            modifier = Modifier.padding(start = 12.dp, top = 8.dp),
        )
        Text(
            "$stateName · FIPS ${county.id}",
            color = InkSoft,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(240.dp),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Paper)
                val mark = nwsStroke(nws[county.id])
                drawShape(
                    county.rings,
                    bounds,
                    Land,
                    mark?.first ?: Accent,
                    strokeWidth = mark?.second ?: 2.8f,
                    dashed = mark?.third ?: false,
                )
            }
        }
    }
}

private fun DrawScope.drawShape(
    rings: List<List<List<Double>>>,
    bounds: GeoBounds,
    fill: Color,
    stroke: Color,
    strokeWidth: Float = 1.2f,
    dashed: Boolean = false,
) {
    val style = Stroke(
        width = strokeWidth,
        pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f) else null,
    )
    rings.forEach { ring ->
        if (ring.size < 3) return@forEach
        val path = Path()
        ring.forEachIndexed { index, pt ->
            if (pt.size < 2) return@forEachIndexed
            val p = project(pt[0], pt[1], bounds, size.width, size.height)
            if (index == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        path.close()
        if (fill.alpha > 0f) drawPath(path, fill)
        drawPath(path, stroke, style = style)
    }
}

private fun nwsStroke(rank: String?): Triple<Color, Float, Boolean>? = when (rank) {
    "Extreme" -> Triple(Accent, 2.6f, false)
    "Severe" -> Triple(Ink, 1.7f, false)
    "Moderate" -> Triple(InkSoft, 1.7f, true)
    else -> null
}

private fun DrawScope.drawMarker(center: Offset, kind: FeedKind) {
    when (kind) {
        FeedKind.Action -> drawCircle(Accent, radius = 6.5f, center = center)
        FeedKind.Cyber -> {
            val path = Path().apply {
                moveTo(center.x, center.y - 7f)
                lineTo(center.x + 7f, center.y)
                lineTo(center.x, center.y + 7f)
                lineTo(center.x - 7f, center.y)
                close()
            }
            drawPath(path, Cyber)
        }
        FeedKind.Down -> drawRect(
            Down,
            topLeft = Offset(center.x - 5.5f, center.y - 5.5f),
            size = androidx.compose.ui.geometry.Size(11f, 11f),
        )
    }
}

internal fun project(lon: Double, lat: Double, bounds: GeoBounds, width: Float, height: Float): Offset {
    val pad = 10f
    val usableW = (width - pad * 2).coerceAtLeast(1f)
    val usableH = (height - pad * 2).coerceAtLeast(1f)
    val scale = minOf(usableW / bounds.width.toFloat(), usableH / bounds.height.toFloat())
    val drawnW = bounds.width.toFloat() * scale
    val drawnH = bounds.height.toFloat() * scale
    val ox = pad + (usableW - drawnW) / 2f
    val oy = pad + (usableH - drawnH) / 2f
    val x = ox + ((lon - bounds.minLon) / bounds.width).toFloat() * drawnW
    val y = oy + ((bounds.maxLat - lat) / bounds.height).toFloat() * drawnH
    return Offset(x, y)
}

internal fun unproject(point: Offset, bounds: GeoBounds, width: Float, height: Float): Pair<Double, Double> {
    val pad = 10f
    val usableW = (width - pad * 2).coerceAtLeast(1f)
    val usableH = (height - pad * 2).coerceAtLeast(1f)
    val scale = minOf(usableW / bounds.width.toFloat(), usableH / bounds.height.toFloat())
    val drawnW = bounds.width.toFloat() * scale
    val drawnH = bounds.height.toFloat() * scale
    val ox = pad + (usableW - drawnW) / 2f
    val oy = pad + (usableH - drawnH) / 2f
    val lon = bounds.minLon + ((point.x - ox) / drawnW) * bounds.width
    val lat = bounds.maxLat - ((point.y - oy) / drawnH) * bounds.height
    return lon to lat
}
