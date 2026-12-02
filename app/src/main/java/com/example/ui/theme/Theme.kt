package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.AtmosphericPalette
import com.example.core.designsystem.AtmosphericPosture

/**
 * Curated studio theme finishes: clean light modes (default) + Midnight Obsidian dark mode.
 */
enum class LumeThemeMode(
    val label: String,
    val subtitle: String,
    val supportsAccentCustomization: Boolean,
    val isDark: Boolean = false
) {
    PURE_WHITE_MINIMAL(
        label = "Branco Puro",
        subtitle = "Fundo branco puro com cards brancos e borda fina",
        supportsAccentCustomization = false,
        isDark = false
    ),
    PURE_WHITE_ACCENT(
        label = "Branco + Cor",
        subtitle = "Fundo branco puro com seletor de cor de destaque",
        supportsAccentCustomization = true,
        isDark = false
    ),
    ICE_WHITE_ELEVATED(
        label = "Gelo Claro",
        subtitle = "Fundo gelo suave destacando os cards brancos",
        supportsAccentCustomization = true,
        isDark = false
    ),
    MIDNIGHT_DARK(
        label = "Escuro Profundo",
        subtitle = "Fundo meia-noite escuro com cards elevados e alto contraste",
        supportsAccentCustomization = true,
        isDark = true
    );

    companion object {
        fun fromStoredName(raw: String?): LumeThemeMode {
            if (raw.isNullOrBlank()) return PURE_WHITE_MINIMAL
            return entries.firstOrNull { it.name == raw } ?: PURE_WHITE_MINIMAL
        }
    }
}

enum class LumeAccentPreset(val label: String) {
    CORAL("Coral"),
    TERRACOTTA("Terracota"),
    CRIMSON("Carmim"),
    WHITE("Grafite"),
    EMERALD("Esmeralda"),
    SAPPHIRE("Safira"),
    VIOLET("Violeta"),
    GOLD("Ouro")
}

val LumeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

fun accentPreviewColor(accent: LumeAccentPreset): Color = when (accent) {
    LumeAccentPreset.CORAL -> CoralEditorialLight
    LumeAccentPreset.TERRACOTTA -> TerracottaLight
    LumeAccentPreset.CRIMSON -> CrimsonLight
    LumeAccentPreset.WHITE -> MonochromeSwatch
    LumeAccentPreset.EMERALD -> EmeraldAccentLight
    LumeAccentPreset.SAPPHIRE -> SapphireLight
    LumeAccentPreset.VIOLET -> VioletLight
    LumeAccentPreset.GOLD -> GoldLight
}

private fun accentTokens(accent: LumeAccentPreset): Triple<Color, Color, Color> = when (accent) {
    LumeAccentPreset.CORAL -> Triple(CoralEditorialLight, Color.White, CoralContainerLight)
    LumeAccentPreset.TERRACOTTA -> Triple(TerracottaLight, Color.White, TerracottaContainerLight)
    LumeAccentPreset.CRIMSON -> Triple(CrimsonLight, Color.White, CrimsonContainerLight)
    LumeAccentPreset.WHITE -> Triple(MonochromeLight, Color.White, MonochromeContainerLight)
    LumeAccentPreset.EMERALD -> Triple(EmeraldAccentLight, Color.White, EmeraldAccentContainerLight)
    LumeAccentPreset.SAPPHIRE -> Triple(SapphireLight, Color.White, SapphireContainerLight)
    LumeAccentPreset.VIOLET -> Triple(VioletLight, Color.White, VioletContainerLight)
    LumeAccentPreset.GOLD -> Triple(GoldLight, Color.White, GoldContainerLight)
}

private fun darkAccentTokens(accent: LumeAccentPreset): Triple<Color, Color, Color> = when (accent) {
    LumeAccentPreset.CORAL -> Triple(Color(0xFFFF6B57), Color.White, Color(0xFF3A1D1B))
    LumeAccentPreset.TERRACOTTA -> Triple(Color(0xFFE67E51), Color.White, Color(0xFF362218))
    LumeAccentPreset.CRIMSON -> Triple(Color(0xFFF43F5E), Color.White, Color(0xFF3B1824))
    LumeAccentPreset.WHITE -> Triple(MidnightIndigoPrimary, Color.White, MidnightIndigoContainer)
    LumeAccentPreset.EMERALD -> Triple(MidnightEmerald, Color(0xFF042216), MidnightEmeraldContainer)
    LumeAccentPreset.SAPPHIRE -> Triple(MidnightIndigoPrimary, Color.White, MidnightIndigoContainer)
    LumeAccentPreset.VIOLET -> Triple(Color(0xFF8B7AFF), Color.White, Color(0xFF282147))
    LumeAccentPreset.GOLD -> Triple(MidnightAmber, Color(0xFF1F1606), MidnightAmberContainer)
}

private fun midnightDarkColorScheme(accent: LumeAccentPreset): ColorScheme {
    val (primary, onPrimary, primaryContainer) = darkAccentTokens(accent)
    return darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = MidnightInkPrimary,
        secondary = MidnightEmerald,
        onSecondary = Color(0xFF052417),
        secondaryContainer = MidnightEmeraldContainer,
        onSecondaryContainer = MidnightEmeraldOnContainer,
        tertiary = MidnightAmber,
        onTertiary = Color(0xFF1F1605),
        tertiaryContainer = MidnightAmberContainer,
        onTertiaryContainer = MidnightAmberOnContainer,
        background = MidnightCanvas,
        onBackground = MidnightInkPrimary,
        surface = MidnightSurface,
        onSurface = MidnightInkPrimary,
        surfaceVariant = MidnightSurfaceVariant,
        onSurfaceVariant = MidnightInkSecondary,
        surfaceContainerLowest = Color(0xFF0B0E16),
        surfaceContainerLow = MidnightSurfaceLow,
        surfaceContainer = MidnightSurface,
        surfaceContainerHigh = MidnightSurfaceHigh,
        outline = MidnightBorder,
        outlineVariant = MidnightBorderSubtle,
        error = Color(0xFFF87171),
        onError = Color(0xFF3B0B0B)
    )
}

private fun whiteStudioColorScheme(
    themeMode: LumeThemeMode,
    accent: LumeAccentPreset
): ColorScheme {
    val effectiveAccent = if (themeMode == LumeThemeMode.PURE_WHITE_MINIMAL) {
        LumeAccentPreset.WHITE
    } else {
        accent
    }
    val (primary, onPrimary, primaryContainer) = accentTokens(effectiveAccent)
    val isIceCanvas = themeMode == LumeThemeMode.ICE_WHITE_ELEVATED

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
        background = if (isIceCanvas) IceWhiteCanvas else PureWhiteCanvas,
        onBackground = InkPrimary,
        surface = PureWhiteSurface,
        onSurface = InkPrimary,
        surfaceVariant = if (isIceCanvas) IceWhiteSurfaceVariant else PureWhiteSurfaceVariant,
        onSurfaceVariant = InkSecondary,
        surfaceContainerLowest = PureWhiteSurface,
        surfaceContainerLow = PureWhiteSurfaceLow,
        surfaceContainer = if (isIceCanvas) IceWhiteCanvas else PureWhiteSurfaceLow,
        surfaceContainerHigh = if (isIceCanvas) IceWhiteSurfaceVariant else PureWhiteSurfaceVariant,
        outline = if (isIceCanvas) IceWhiteBorder else PureWhiteBorder,
        outlineVariant = if (isIceCanvas) PureWhiteBorder else PureWhiteBorderSubtle,
        error = ErrorEditorial,
        onError = Color.White
    )
}

/**
 * Resolves the calibrated [AtmosphericPalette] for the active light or Midnight Dark posture.
 */
fun resolveAtmosphericPalette(
    accent: LumeAccentPreset,
    posture: AtmosphericPosture
): AtmosphericPalette {
    val (accentPrimary, _, _) = if (posture == AtmosphericPosture.MIDNIGHT_DARK) {
        darkAccentTokens(accent)
    } else {
        accentTokens(accent)
    }
    return when (posture) {
        AtmosphericPosture.PURE_WHITE_MINIMAL -> AtmosphericPalette(
            baseTop = PureWhiteCanvas,
            baseMid = PureWhiteCanvas,
            baseBottom = PureWhiteCanvas,
            primaryHaloCore = Color.Transparent,
            primaryHaloMid = Color.Transparent,
            secondaryHaloCore = Color.Transparent,
            secondaryHaloMid = Color.Transparent,
            bottomMistCore = Color.Transparent
        )

        AtmosphericPosture.PURE_WHITE_ACCENT -> AtmosphericPalette(
            baseTop = PureWhiteCanvas,
            baseMid = PureWhiteCanvas,
            baseBottom = PureWhiteCanvas,
            primaryHaloCore = accentPrimary.copy(alpha = 0.06f),
            primaryHaloMid = accentPrimary.copy(alpha = 0.015f),
            secondaryHaloCore = Color.Transparent,
            secondaryHaloMid = Color.Transparent,
            bottomMistCore = accentPrimary.copy(alpha = 0.03f)
        )

        AtmosphericPosture.ICE_WHITE_ELEVATED -> AtmosphericPalette(
            baseTop = Color(0xFFF6F8FB),
            baseMid = IceWhiteCanvas,
            baseBottom = Color(0xFFEFF3F8),
            primaryHaloCore = accentPrimary.copy(alpha = 0.055f),
            primaryHaloMid = accentPrimary.copy(alpha = 0.015f),
            secondaryHaloCore = Color.White.copy(alpha = 0.65f),
            secondaryHaloMid = Color.White.copy(alpha = 0.22f),
            bottomMistCore = Color(0xFFE7EDF6).copy(alpha = 0.42f)
        )

        AtmosphericPosture.MIDNIGHT_DARK -> AtmosphericPalette(
            baseTop = Color(0xFF111524),
            baseMid = MidnightCanvas,
            baseBottom = Color(0xFF0A0D15),
            primaryHaloCore = accentPrimary.copy(alpha = 0.14f),
            primaryHaloMid = accentPrimary.copy(alpha = 0.035f),
            secondaryHaloCore = Color(0xFF3E4A7A).copy(alpha = 0.16f),
            secondaryHaloMid = Color(0xFF283254).copy(alpha = 0.04f),
            bottomMistCore = Color(0xFF1A223A).copy(alpha = 0.30f)
        )
    }
}

@Composable
fun resolveAtmosphericPosture(themeMode: LumeThemeMode): AtmosphericPosture = when (themeMode) {
    LumeThemeMode.PURE_WHITE_MINIMAL -> AtmosphericPosture.PURE_WHITE_MINIMAL
    LumeThemeMode.PURE_WHITE_ACCENT -> AtmosphericPosture.PURE_WHITE_ACCENT
    LumeThemeMode.ICE_WHITE_ELEVATED -> AtmosphericPosture.ICE_WHITE_ELEVATED
    LumeThemeMode.MIDNIGHT_DARK -> AtmosphericPosture.MIDNIGHT_DARK
}

@Composable
fun LumeOfertasTheme(
    themeMode: LumeThemeMode = LumeThemeMode.PURE_WHITE_MINIMAL,
    accentPreset: LumeAccentPreset = LumeAccentPreset.CORAL,
    content: @Composable () -> Unit
) {
    val colorScheme = if (themeMode.isDark) {
        midnightDarkColorScheme(accent = accentPreset)
    } else {
        whiteStudioColorScheme(
            themeMode = themeMode,
            accent = accentPreset
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = LumeTypography,
        shapes = com.example.core.designsystem.LumeExpressiveShapes,
        content = content
    )
}
