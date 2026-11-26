package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class LumeThemeMode(val label: String) {
    SYSTEM("Automático"),
    LIGHT("Claro Editorial"),
    DARK_GRAPHITE("Noturno Grafite"),
    DARK_AMOLED("AMOLED Puro")
}

enum class LumeAccentPreset(val label: String) {
    CORAL("Coral Editorial"),
    TERRACOTTA("Terracota"),
    CRIMSON("Carmim Vivo")
}

val LumeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private fun accentTokens(accent: LumeAccentPreset, dark: Boolean): Triple<Color, Color, Color> =
    when (accent) {
        LumeAccentPreset.CORAL -> if (dark) {
            Triple(CoralEditorialDark, Color(0xFF1A0704), CoralContainerDark)
        } else {
            Triple(CoralEditorialLight, Color.White, CoralContainerLight)
        }
        LumeAccentPreset.TERRACOTTA -> if (dark) {
            Triple(TerracottaDark, Color(0xFF1A0A04), TerracottaContainerDark)
        } else {
            Triple(TerracottaLight, Color.White, TerracottaContainerLight)
        }
        LumeAccentPreset.CRIMSON -> if (dark) {
            Triple(CrimsonDark, Color(0xFF1A040A), CrimsonContainerDark)
        } else {
            Triple(CrimsonLight, Color.White, CrimsonContainerLight)
        }
    }

private fun editorialLightScheme(accent: LumeAccentPreset): ColorScheme {
    val (primary, onPrimary, primaryContainer) = accentTokens(accent, dark = false)
    return lightColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = InkPrimary,
        secondary = EmeraldConversion,
        onSecondary = Color.White,
        secondaryContainer = EmeraldContainerLight,
        onSecondaryContainer = Color(0xFF064E3B),
        tertiary = AmberWarning,
        onTertiary = Color.White,
        tertiaryContainer = AmberContainerLight,
        onTertiaryContainer = Color(0xFF78350F),
        background = PaperCanvas,
        onBackground = InkPrimary,
        surface = PaperElevated,
        onSurface = InkPrimary,
        surfaceVariant = PaperSurfaceVariant,
        onSurfaceVariant = InkSecondary,
        surfaceContainerLowest = PaperElevated,
        surfaceContainerLow = Color(0xFFF6F2EC),
        surfaceContainer = PaperSurfaceVariant,
        surfaceContainerHigh = Color(0xFFEAE3D9),
        outline = PaperBorder,
        outlineVariant = Color(0xFFEDE7DE),
        error = ErrorEditorial,
        onError = Color.White
    )
}

private fun editorialDarkScheme(accent: LumeAccentPreset, amoled: Boolean): ColorScheme {
    val (primary, onPrimary, primaryContainer) = accentTokens(accent, dark = true)
    val bg = if (amoled) AmoledCanvas else GraphiteCanvas
    val surface = if (amoled) AmoledSurface else GraphiteSurface
    val surfaceVariant = if (amoled) AmoledSurfaceVariant else GraphiteSurfaceVariant
    val outline = if (amoled) AmoledBorder else GraphiteBorder
    return darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = IvoryInk,
        secondary = Color(0xFF34D399),
        onSecondary = Color(0xFF022C22),
        secondaryContainer = EmeraldContainerDark,
        onSecondaryContainer = Color(0xFFA7F3D0),
        tertiary = Color(0xFFFBBF24),
        onTertiary = Color(0xFF2E1A00),
        tertiaryContainer = AmberContainerDark,
        onTertiaryContainer = Color(0xFFFDE68A),
        background = bg,
        onBackground = IvoryInk,
        surface = surface,
        onSurface = IvoryInk,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = IvorySecondary,
        surfaceContainerLowest = bg,
        surfaceContainerLow = surface,
        surfaceContainer = surfaceVariant,
        surfaceContainerHigh = Color(0xFF2D2D35),
        outline = outline,
        outlineVariant = Color(0xFF24242A),
        error = Color(0xFFF87171),
        onError = Color(0xFF2D0606)
    )
}

@Composable
fun LumeOfertasTheme(
    themeMode: LumeThemeMode = LumeThemeMode.SYSTEM,
    accentPreset: LumeAccentPreset = LumeAccentPreset.CORAL,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val colorScheme = when (themeMode) {
        LumeThemeMode.SYSTEM -> if (systemDark) editorialDarkScheme(accentPreset, amoled = false) else editorialLightScheme(accentPreset)
        LumeThemeMode.LIGHT -> editorialLightScheme(accentPreset)
        LumeThemeMode.DARK_GRAPHITE -> editorialDarkScheme(accentPreset, amoled = false)
        LumeThemeMode.DARK_AMOLED -> editorialDarkScheme(accentPreset, amoled = true)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = LumeTypography,
        shapes = com.example.core.designsystem.LumeExpressiveShapes,
        content = content
    )
}
