package io.github.nischaljs.hisab.ui.onboarding

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

private const val CYCLE_MS = 3600
private const val MESSAGES = 3

// Messages drop into a phone and stay there; a lock closes. Nothing leaves the phone.
@Composable
fun StaysOnPhone(modifier: Modifier = Modifier) {
    val outline = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val bubble = MaterialTheme.colorScheme.surfaceContainerHigh
    val time by rememberInfiniteTransition(label = "stays-on-phone").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(CYCLE_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "time",
    )

    Canvas(modifier.fillMaxWidth().height(180.dp)) {
        val phoneSize = Size(96.dp.toPx(), 168.dp.toPx())
        val phoneTopLeft = Offset((size.width - phoneSize.width) / 2, size.height - phoneSize.height)
        val inset = 14.dp.toPx()
        val rowHeight = 12.dp.toPx()
        val rowGap = 8.dp.toPx()

        repeat(MESSAGES) { index ->
            val start = index * 0.22f
            val local = ((time - start) / 0.3f).coerceIn(0f, 1f)
            if (time < start) return@repeat
            val landedY = phoneTopLeft.y + 28.dp.toPx() + index * (rowHeight + rowGap)
            val y = lerp(-rowHeight, landedY, FastOutSlowInEasing.transform(local))
            val fade = if (time > 0.9f) 1f - (time - 0.9f) / 0.1f else 1f
            drawRoundRect(
                color = if (local < 1f) accent.copy(alpha = 0.35f * fade) else bubble.copy(alpha = fade),
                topLeft = Offset(phoneTopLeft.x + inset, y),
                size = Size(phoneSize.width - inset * 2 - index * 10.dp.toPx(), rowHeight),
                cornerRadius = CornerRadius(rowHeight / 2),
            )
        }

        drawRoundRect(
            color = outline,
            topLeft = phoneTopLeft,
            size = phoneSize,
            cornerRadius = CornerRadius(16.dp.toPx()),
            style = Stroke(width = 2.dp.toPx()),
        )

        val lockProgress = ((time - 0.7f) / 0.12f).coerceIn(0f, 1f)
        val lockFade = if (time > 0.9f) 1f - (time - 0.9f) / 0.1f else 1f
        drawLock(Offset(size.width / 2, phoneTopLeft.y + phoneSize.height - 34.dp.toPx()), lockProgress, accent.copy(alpha = lockProgress * lockFade))
    }
}

private fun DrawScope.drawLock(center: Offset, closed: Float, color: androidx.compose.ui.graphics.Color) {
    if (closed <= 0f) return
    val body = Size(22.dp.toPx(), 16.dp.toPx())
    val shackleWidth = 14.dp.toPx()
    val lift = (1f - closed) * 6.dp.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(center.x - shackleWidth / 2, center.y - body.height / 2 - 10.dp.toPx() - lift),
        size = Size(shackleWidth, 18.dp.toPx()),
        cornerRadius = CornerRadius(shackleWidth / 2),
        style = Stroke(width = 2.5.dp.toPx()),
    )
    drawRoundRect(
        color = color,
        topLeft = Offset(center.x - body.width / 2, center.y - body.height / 2),
        size = body,
        cornerRadius = CornerRadius(4.dp.toPx()),
    )
}

private fun lerp(from: Float, to: Float, fraction: Float) = from + (to - from) * fraction
