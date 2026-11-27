package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val TelehostDarkScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = Color(0xFF04121D),
    primaryContainer = CyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = TelegramAzure,
    onSecondary = Color(0xFF04121D),
    secondaryContainer = CardSurfaceElevated,
    onSecondaryContainer = AlabasterText,
    tertiary = IndigoAccent,
    onTertiary = Color(0xFF0B1020),
    background = ObsidianBg,
    onBackground = AlabasterText,
    surface = SlateSurface,
    onSurface = AlabasterText,
    surfaceVariant = CardSurface,
    onSurfaceVariant = MutedSteel,
    outline = GlassBorder,
    error = CoralError,
    onError = Color.White,
)

private val TelehostLightScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF075985),
    secondary = Color(0xFF0EA5E9),
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = LightText,
    tertiary = Color(0xFF4F46E5),
    background = LightBg,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightMuted,
    outline = Color(0xFFCBD5E1),
    error = CoralError,
    onError = Color.White,
)

val TelehostShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
)

enum class ThemePreference { DARK, LIGHT, SYSTEM }

@Composable
fun TelehostTheme(
    themePreference: ThemePreference = ThemePreference.DARK,
    content: @Composable () -> Unit,
) {
    val useDark = when (themePreference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (useDark) TelehostDarkScheme else TelehostLightScheme,
        typography = TelehostTypography,
        shapes = TelehostShapes,
        content = content,
    )
}
