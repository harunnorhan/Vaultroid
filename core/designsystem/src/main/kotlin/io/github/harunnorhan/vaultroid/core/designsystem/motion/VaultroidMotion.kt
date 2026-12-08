package io.github.harunnorhan.vaultroid.core.designsystem.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidColors

object VaultroidMotion {
    const val Press = 120
    const val Small = 180
    const val Expand = 250
    const val Transition = 300
    const val Success = 600
    const val Error = 400
    const val Shimmer = 1100
    const val Loader = 1000
    const val Refresh = 400
}

@Composable
internal fun vaultroidMotionReduced(reduceMotion: Boolean): Boolean {
    val motionScale = rememberCoroutineScope().coroutineContext[MotionDurationScale]
    return reduceMotion || motionScale?.scaleFactor == 0f
}

/** Draws a decorative mark for the result supplied by the caller. */
@Composable
fun VaultroidResultMark(success: Boolean, reduceMotion: Boolean, modifier: Modifier = Modifier) {
    val animation = if (vaultroidMotionReduced(reduceMotion)) {
        null
    } else {
        val progress = remember(success) { Animatable(0f) }
        LaunchedEffect(progress) {
            val duration = if (success) VaultroidMotion.Success else VaultroidMotion.Error
            progress.animateTo(1f, tween(durationMillis = duration))
        }
        progress
    }
    val color = if (success) VaultroidColors.Success else VaultroidColors.Error

    Canvas(modifier.size(72.dp)) {
        val progress = animation?.value ?: 1f
        val strokeWidth = 3.dp.toPx()
        drawCircle(
            color = color.copy(alpha = progress),
            radius = size.minDimension * 0.43f,
            style = Stroke(strokeWidth),
        )

        fun drawSegment(start: Offset, end: Offset, fraction: Float) {
            if (fraction > 0f) {
                drawLine(
                    color = color,
                    start = start,
                    end = start + (end - start) * fraction,
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round,
                )
            }
        }

        if (success) {
            val start = Offset(size.width * 0.30f, size.height * 0.50f)
            val corner = Offset(size.width * 0.45f, size.height * 0.65f)
            val end = Offset(size.width * 0.72f, size.height * 0.35f)
            drawSegment(start, corner, (progress * 2f).coerceAtMost(1f))
            drawSegment(corner, end, (progress * 2f - 1f).coerceAtLeast(0f))
        } else {
            val left = size.width * 0.35f
            val right = size.width * 0.65f
            val top = size.height * 0.35f
            val bottom = size.height * 0.65f
            drawSegment(Offset(left, top), Offset(right, bottom), progress)
            drawSegment(Offset(right, top), Offset(left, bottom), progress)
        }
    }
}
