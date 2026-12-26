package me.grok.meridian.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import me.grok.meridian.ui.theme.Accent
import me.grok.meridian.ui.theme.Line

@Composable
fun HorizontalScrollRail(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scroll)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
        VisibleScrollbar(
            orientation = Orientation.Horizontal,
            fractionVisible = visibleFraction(scroll.viewportSize, scroll.maxValue),
            fractionOffset = offsetFraction(scroll.value, scroll.maxValue),
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .padding(horizontal = 12.dp),
        )
    }
}

@Composable
fun VerticalScrollRail(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scroll = rememberScrollState()
    Row(modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) { content() }
        VisibleScrollbar(
            orientation = Orientation.Vertical,
            fractionVisible = visibleFraction(scroll.viewportSize, scroll.maxValue),
            fractionOffset = offsetFraction(scroll.value, scroll.maxValue),
            modifier = Modifier
                .fillMaxHeight()
                .width(6.dp)
                .padding(vertical = 8.dp),
        )
    }
}

@Composable
fun LazyListScrollbar(
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val info = listState.layoutInfo
    val total = info.totalItemsCount.coerceAtLeast(1)
    val visible = info.visibleItemsInfo.size.coerceAtLeast(1)
    val first = info.visibleItemsInfo.firstOrNull()?.index ?: 0
    VisibleScrollbar(
        orientation = Orientation.Vertical,
        fractionVisible = (visible.toFloat() / total).coerceIn(0.12f, 1f),
        fractionOffset = (first.toFloat() / total).coerceIn(0f, 1f),
        modifier = modifier,
    )
}

@Composable
fun VisibleScrollbar(
    orientation: Orientation,
    fractionVisible: Float,
    fractionOffset: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val track = if (orientation == Orientation.Horizontal) size.width else size.height
        val thickness = if (orientation == Orientation.Horizontal) size.height else size.width
        drawRoundRect(
            color = Line,
            cornerRadius = CornerRadius(thickness, thickness),
        )
        if (fractionVisible >= 0.999f) return@Canvas
        val thumb = (track * fractionVisible).coerceAtLeast(thickness * 3)
        val travel = (track - thumb).coerceAtLeast(0f)
        val start = travel * fractionOffset.coerceIn(0f, 1f)
        if (orientation == Orientation.Horizontal) {
            drawRoundRect(
                color = Accent,
                topLeft = Offset(start, 0f),
                size = Size(thumb, thickness),
                cornerRadius = CornerRadius(thickness, thickness),
            )
        } else {
            drawRoundRect(
                color = Accent,
                topLeft = Offset(0f, start),
                size = Size(thickness, thumb),
                cornerRadius = CornerRadius(thickness, thickness),
            )
        }
    }
}

private fun visibleFraction(viewport: Int, maxValue: Int): Float {
    if (viewport <= 0) return 1f
    val content = viewport + maxValue
    return (viewport.toFloat() / content.toFloat()).coerceIn(0.12f, 1f)
}

private fun offsetFraction(value: Int, maxValue: Int): Float {
    if (maxValue <= 0) return 0f
    return (value.toFloat() / maxValue.toFloat()).coerceIn(0f, 1f)
}
