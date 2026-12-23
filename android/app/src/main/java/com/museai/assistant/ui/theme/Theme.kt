package com.museai.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val MuseDarkColors = darkColorScheme(
    primary = MuseViolet,
    secondary = MuseCyan,
    tertiary = MuseMagenta,
    background = DarkBg,
    surface = DarkSurface,
    surfaceVariant = DarkSurfaceElevated,
    onPrimary = DarkTextPrimary,
    onSecondary = DarkBg,
    onBackground = DarkTextPrimary,
    onSurface = DarkTextPrimary,
    onSurfaceVariant = DarkTextMuted,
    error = MuseRose
)

private val MuseLightColors = lightColorScheme(
    primary = MuseViolet,
    secondary = MuseCyan,
    tertiary = MuseMagenta,
    background = LightBg,
    surface = LightSurface,
    surfaceVariant = LightSurfaceElevated,
    onPrimary = LightSurface,
    onSecondary = LightTextPrimary,
    onBackground = LightTextPrimary,
    onSurface = LightTextPrimary,
    onSurfaceVariant = LightTextMuted,
    error = MuseRose
)

@Composable
fun MuseTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) MuseDarkColors else MuseLightColors,
        content = content
    )
}
