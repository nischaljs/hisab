package io.github.nischaljs.hisab.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.nischaljs.hisab.R

data class TourStep(val target: String, val title: Int, val body: Int)

class TourState {
    val targets = mutableStateMapOf<String, Rect>()
    var step by mutableIntStateOf(0)
}

val LocalTour = staticCompositionLocalOf<TourState?> { null }

fun Modifier.tourTarget(key: String): Modifier = composed {
    val tour = LocalTour.current ?: return@composed this
    DisposableEffect(key) { onDispose { tour.targets.remove(key) } }
    onGloballyPositioned { tour.targets[key] = it.boundsInRoot() }
}

// Dims the screen, cuts a hole around one part, and explains it. Tap anywhere for the next tip.
@Composable
fun TourOverlay(state: TourState, steps: List<TourStep>, onDone: () -> Unit) {
    val visible = remember(state) { steps.filter { it.target in state.targets } }.filter { it.target in state.targets }
    val step = visible.getOrNull(state.step)
    if (step == null) {
        LaunchedEffect(Unit) { onDone() }
        return
    }
    val hole = state.targets.getValue(step.target).inflate(with(LocalDensity.current) { 8.dp.toPx() })
    val next: () -> Unit = { if (state.step + 1 >= visible.size) onDone() else state.step += 1 }

    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(state.step) { detectTapGestures { next() } }) {
        val scrim = Color.Black.copy(alpha = 0.62f)
        Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
            drawRect(scrim)
            drawRoundRect(Color.Black, Offset(hole.left, hole.top), hole.size, CornerRadius(16.dp.toPx()), blendMode = BlendMode.Clear)
        }
        val density = LocalDensity.current
        val below = hole.center.y < constraints.maxHeight / 2
        val cardY = if (below) hole.bottom + with(density) { 12.dp.toPx() } else hole.top - with(density) { 196.dp.toPx() }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth().offset { IntOffset(0, cardY.toInt().coerceAtLeast(0)) },
        ) {
            Column(Modifier.padding(20.dp)) {
                Text(stringResource(step.title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(step.body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    TextButton(onClick = onDone) { Text(stringResource(R.string.tour_skip)) }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = next) {
                        Text(stringResource(if (state.step + 1 >= visible.size) R.string.tour_done else R.string.tour_next))
                    }
                }
            }
        }
    }
}
