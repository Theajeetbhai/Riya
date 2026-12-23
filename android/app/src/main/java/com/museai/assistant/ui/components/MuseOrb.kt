package com.museai.assistant.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.museai.assistant.data.model.AssistantOrbState
import com.museai.assistant.ui.theme.MuseAmber
import com.museai.assistant.ui.theme.MuseCyan
import com.museai.assistant.ui.theme.MuseEmerald
import com.museai.assistant.ui.theme.MuseMagenta
import com.museai.assistant.ui.theme.MuseRose
import com.museai.assistant.ui.theme.MuseViolet
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun MuseOrb(
    state: AssistantOrbState,
    audioLevel: Float,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "muse_orb")
    val pulse by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (state == AssistantOrbState.THINKING) 650 else 1700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    val (coreA, coreB, statusLabel) = when (state) {
        AssistantOrbState.IDLE -> Triple(MuseViolet, MuseCyan, "Tap or say \"Hey Muse\"")
        AssistantOrbState.LISTENING -> Triple(MuseCyan, MuseEmerald, "Listening…")
        AssistantOrbState.THINKING -> Triple(MuseViolet, MuseMagenta, "Thinking…")
        AssistantOrbState.SPEAKING -> Triple(MuseMagenta, MuseAmber, "Speaking… (tap to interrupt)")
        AssistantOrbState.ERROR -> Triple(MuseRose, MuseAmber, "Tap to retry")
    }

    val boostedScale = pulse + (audioLevel.coerceIn(0f, 1f) * 0.22f)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(164.dp)
                .semantics { contentDescription = "MUSE AI Voice Orb: $statusLabel" }
                .clickable(onClick = onTap)
        ) {
            Canvas(modifier = Modifier.size(164.dp)) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseRadius = size.minDimension * 0.30f * boostedScale

                // Outer halo glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(coreA.copy(alpha = 0.38f), Color.Transparent),
                        center = center,
                        radius = baseRadius * 2.0f
                    ),
                    radius = baseRadius * 2.0f,
                    center = center
                )

                // Orbiting energy rings
                drawCircle(
                    color = coreB.copy(alpha = 0.55f),
                    radius = baseRadius * 1.24f,
                    center = center,
                    style = Stroke(width = 3.5f)
                )

                val orbitX = center.x + kotlin.math.cos(phase.toDouble()).toFloat() * baseRadius * 1.24f
                val orbitY = center.y + sin(phase.toDouble()).toFloat() * baseRadius * 1.24f
                drawCircle(
                    color = Color.White.copy(alpha = 0.9f),
                    radius = 6f,
                    center = Offset(orbitX, orbitY)
                )

                // Core sphere
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(coreA, coreB),
                        start = Offset(center.x - baseRadius, center.y - baseRadius),
                        end = Offset(center.x + baseRadius, center.y + baseRadius)
                    ),
                    radius = baseRadius,
                    center = center
                )

                // Inner specular highlight
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.5f), Color.Transparent),
                        center = Offset(center.x - baseRadius * 0.32f, center.y - baseRadius * 0.32f),
                        radius = baseRadius * 0.7f
                    ),
                    radius = baseRadius * 0.6f,
                    center = Offset(center.x - baseRadius * 0.25f, center.y - baseRadius * 0.25f)
                )
            }
        }

        // Live waveform visualizer
        VoiceWaveformBars(
            active = state == AssistantOrbState.LISTENING || state == AssistantOrbState.SPEAKING,
            level = if (state == AssistantOrbState.SPEAKING) 0.55f else audioLevel,
            phase = phase,
            accent = coreB
        )

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = statusLabel,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun VoiceWaveformBars(
    active: Boolean,
    level: Float,
    phase: Float,
    accent: Color
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(26.dp)
    ) {
        val barCount = 11
        repeat(barCount) { idx ->
            val wave = ((sin((phase * 2.2f + idx * 0.6f).toDouble()) + 1.0) / 2.0).toFloat()
            val targetHeight = if (active) {
                (6f + (18f * (0.25f + level.coerceIn(0f, 1f) * 0.75f) * wave)).dp
            } else {
                5.dp
            }
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(targetHeight)
                    .clip(RoundedCornerShape(50))
                    .background(accent.copy(alpha = if (active) 0.92f else 0.32f))
            )
        }
    }
}
