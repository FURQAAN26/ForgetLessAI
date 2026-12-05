package com.forgetless.ai.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = Indigo40,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8E5FF),
    onPrimaryContainer = IndigoDark,
    secondary = Teal40,
    tertiary = Amber40,
    background = SurfaceLight,
    surface = SurfaceLightElevated,
    surfaceVariant = Color(0xFFECEFF8),
    outlineVariant = BorderLight
)

private val DarkColors = darkColorScheme(
    primary = Indigo80,
    onPrimary = IndigoDark,
    primaryContainer = Color(0xFF231E54),
    onPrimaryContainer = Color(0xFFE2DFFF),
    secondary = Teal80,
    onSecondary = Color(0xFF062E2A),
    tertiary = Amber80,
    background = SurfaceDark,
    surface = SurfaceDarkElevated,
    surfaceVariant = SurfaceDarkCard,
    outlineVariant = BorderDark
)

/** Three-way theme choice stored in Settings: SYSTEM follows the OS, others force a mode. */
enum class ThemePreference { SYSTEM, LIGHT, DARK }

@Composable
fun ForgetLessTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val useDark = when (themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        useDark -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        content = content
    )
}
