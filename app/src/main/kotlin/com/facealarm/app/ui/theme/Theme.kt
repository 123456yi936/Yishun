package com.facealarm.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightScheme = lightColorScheme(
    primary = Palette.Copper,
    onPrimary = Palette.WarmWhite,
    primaryContainer = Palette.CopperSoft,
    onPrimaryContainer = Palette.Ink,
    secondary = Palette.InkSoft,
    onSecondary = Palette.WarmWhite,
    background = Palette.WarmWhite,
    onBackground = Palette.Ink,
    surface = Palette.WarmWhite,
    onSurface = Palette.Ink,
    surfaceVariant = Palette.SoftSand,
    onSurfaceVariant = Palette.MutedInk,
    outline = Palette.CopperSoft,
    error = Palette.Danger,
    onError = Palette.WarmWhite,
)

private val DarkScheme = darkColorScheme(
    primary = Palette.Copper,
    onPrimary = Palette.Night,
    primaryContainer = Palette.CopperSoft,
    onPrimaryContainer = Palette.Night,
    secondary = Palette.NightMuted,
    onSecondary = Palette.Night,
    background = Palette.Night,
    onBackground = Palette.NightInk,
    surface = Palette.NightSurface,
    onSurface = Palette.NightInk,
    surfaceVariant = Palette.NightSurface,
    onSurfaceVariant = Palette.NightMuted,
    outline = Palette.CopperSoft,
    error = Palette.Danger,
    onError = Palette.WarmWhite,
)

@Composable
fun FaceAlarmTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = FaceAlarmTypography,
        shapes = FaceAlarmShapes.material,
        content = content,
    )
}