package app.tinolabs.tino

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas

/**
 * Spotlight tutorial (senior-friendly, per user feedback): a dimmed scrim over
 * the whole screen with a rounded cut-out around the REAL element being
 * explained, plus a short tooltip. Elements register their position with
 * [tutorialTarget]; the overlay walks through [TUTORIAL_STEPS].
 */
class TutorialState {
    /** -1 = off; otherwise index into TUTORIAL_STEPS. */
    var step by mutableIntStateOf(-1)
    val targets = mutableStateMapOf<String, Rect>()
    var overlayOrigin by androidx.compose.runtime.mutableStateOf(Offset.Zero)
    var overlayHeightPx by androidx.compose.runtime.mutableStateOf(0f)
}

val LocalTutorial = compositionLocalOf<TutorialState?> { null }

/** step key -> explanation string resource (targets are keyed the same). */
internal val TUTORIAL_STEPS: List<Pair<String, Int>> = listOf(
    "hero" to R.string.tut_hero,
    "tiles" to R.string.tut_tiles,
    "months" to R.string.tut_months,
    "list" to R.string.tut_list,
    "unknown" to R.string.tut_unknown,
    "insights" to R.string.tut_insights,
    "menu" to R.string.tut_menu,
)

/** Attach to any composable to make it spotlight-able under [key]. */
internal fun Modifier.tutorialTarget(state: TutorialState?, key: String): Modifier =
    if (state == null) this
    else onGloballyPositioned { state.targets[key] = it.boundsInRoot() }

@Composable
internal fun TutorialOverlay(state: TutorialState, onDone: () -> Unit) {
    val stepIndex = state.step
    if (stepIndex < 0 || stepIndex >= TUTORIAL_STEPS.size) return
    val (key, textRes) = TUTORIAL_STEPS[stepIndex]
    val target = state.targets[key] ?: run {
        // Element not on screen (e.g. two-pane differences): skip this step.
        state.step = stepIndex + 1
        if (stepIndex + 1 >= TUTORIAL_STEPS.size) onDone()
        return
    }

    fun next() {
        if (stepIndex + 1 >= TUTORIAL_STEPS.size) { state.step = -1; onDone() }
        else state.step = stepIndex + 1
    }

    val density = LocalDensity.current
    // Convert window coordinates into this overlay's own coordinate space.
    val local = target.translate(-state.overlayOrigin)

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                state.overlayOrigin = it.positionInRoot()
                state.overlayHeightPx = it.size.height.toFloat()
            },
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                // Offscreen compositing so BlendMode.Clear punches a real hole.
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .pointerInput(stepIndex) { detectTapGestures { next() } },
        ) {
            drawRect(Color.Black.copy(alpha = 0.70f))
            val pad = 12.dp.toPx()
            drawRoundRect(
                color = Color.Transparent,
                topLeft = Offset(local.left - pad, local.top - pad),
                size = Size(local.width + pad * 2, local.height + pad * 2),
                cornerRadius = CornerRadius(24.dp.toPx()),
                blendMode = BlendMode.Clear,
                style = Fill,
            )
        }

        // Tooltip near the target: below it when the target sits in the upper
        // half of the screen, above it otherwise. Large text for readability.
        val showBelow = local.center.y < state.overlayHeightPx / 2f
        val tooltipY = with(density) {
            if (showBelow) (local.bottom + 24.dp.toPx()).toDp()
            else ((local.top - 200.dp.toPx()).coerceAtLeast(0f)).toDp()
        }
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .align(androidx.compose.ui.Alignment.TopCenter)
                .offset(y = tooltipY)
                .padding(horizontal = 24.dp)
                .fillMaxWidth(0.9f),
        ) {
            Column(Modifier.padding(18.dp)) {
                Text(
                    stringResource(R.string.tut_step_counter, stepIndex + 1, TUTORIAL_STEPS.size),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(textRes),
                    fontSize = 16.sp, lineHeight = 24.sp,
                    fontWeight = FontWeight.Medium,
                )
                Button(onClick = { next() }, modifier = Modifier.padding(top = 10.dp)) {
                    Text(
                        stringResource(
                            if (stepIndex + 1 >= TUTORIAL_STEPS.size) R.string.tut_done
                            else R.string.tut_next
                        )
                    )
                }
            }
        }
    }
}
