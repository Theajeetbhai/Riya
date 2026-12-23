package com.museai.assistant.ui.components

import android.graphics.Matrix
import android.graphics.SweepGradient
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.museai.assistant.data.model.AssistantOrbState
import com.museai.assistant.ui.theme.MuseAmber
import com.museai.assistant.ui.theme.MuseCyan
import com.museai.assistant.ui.theme.MuseEmerald
import com.museai.assistant.ui.theme.MuseMagenta
import com.museai.assistant.ui.theme.MuseViolet

/**
 * Apple Intelligence / Siri-inspired full-screen animated edge glow.
 * Stays locked to the phone bezel while iridescent light sweeps smoothly around all 4 edges.
 */
@Composable
fun SiriEdgeGlowOverlay(
    state: AssistantOrbState,
    audioLevel: Float,
    modifier: Modifier = Modifier
) {
    val active = state != AssistantOrbState.IDLE && state != AssistantOrbState.ERROR
    val transition = rememberInfiniteTransition(label = "siri_edge")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (active) 2200 else 6500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "angle"
    )
    val breath by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (active) 800 else 2200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )

    val palette = when (state) {
        AssistantOrbState.LISTENING -> intArrayOf(
            MuseCyan.toArgb(), MuseEmerald.toArgb(), MuseViolet.toArgb(), MuseCyan.toArgb()
        )
        AssistantOrbState.THINKING -> intArrayOf(
            MuseViolet.toArgb(), MuseMagenta.toArgb(), MuseCyan.toArgb(), MuseViolet.toArgb()
        )
        AssistantOrbState.SPEAKING -> intArrayOf(
            MuseMagenta.toArgb(), MuseAmber.toArgb(), MuseCyan.toArgb(), MuseViolet.toArgb(), MuseMagenta.toArgb()
        )
        else -> intArrayOf(
            MuseViolet.copy(alpha = 0.55f).toArgb(),
            MuseCyan.copy(alpha = 0.4f).toArgb(),
            MuseMagenta.copy(alpha = 0.35f).toArgb(),
            MuseViolet.copy(alpha = 0.55f).toArgb()
        )
    }

    val boost = if (active) 1f + audioLevel.coerceIn(0f, 1f) * 0.85f else 0.45f
    val strokeOuter = (20f * breath * boost).dp
    val strokeMid = (10f * breath * boost).dp
    val strokeCore = (3.5f * breath * boost).dp

    Canvas(modifier = modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val shader = SweepGradient(cx, cy, palette, null).apply {
            val matrix = Matrix()
            matrix.setRotate(angle, cx, cy)
            setLocalMatrix(matrix)
        }
        val brush = ShaderBrush(shader)
        val corner = CornerRadius(28.dp.toPx(), 28.dp.toPx())

        drawRoundRect(
            brush = brush,
            cornerRadius = corner,
            style = Stroke(width = strokeOuter.toPx()),
            alpha = if (active) 0.28f else 0.12f
        )
        drawRoundRect(
            brush = brush,
            cornerRadius = corner,
            style = Stroke(width = strokeMid.toPx()),
            alpha = if (active) 0.58f else 0.22f
        )
        drawRoundRect(
            brush = brush,
            cornerRadius = corner,
            style = Stroke(width = strokeCore.toPx()),
            alpha = if (active) 0.96f else 0.40f
        )
    }
}
