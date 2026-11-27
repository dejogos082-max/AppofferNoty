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
import com.example.core.designsystem.AtmosphericPalette
import com.example.core.designsystem.AtmosphericPosture

enum class LumeThemeMode(val label: String) {
    SYSTEM("Automático"),
    LIGHT("Claro Editorial"),
    DARK_GRAPHITE("Noturno Grafite"),
    DARK_AMOLED("AMOLED Puro")
}

enum class LumeAccentPreset(val label: String) {
    CORAL("Coral"),
    TERRACOTTA("Terracota"),
    CRIMSON("Carmim"),
    WHITE("Branco"),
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

        LumeAccentPreset.WHITE -> if (dark) {
            Triple(MonochromeDark, Color(0xFF111114), MonochromeContainerDark)
        } else {
            Triple(MonochromeLight, Color.White, MonochromeContainerLight)
        }

        LumeAccentPreset.EMERALD -> if (dark) {
            Triple(EmeraldAccentDark, Color(0xFF032318), EmeraldAccentContainerDark)
        } else {
            Triple(EmeraldAccentLight, Color.White, EmeraldAccentContainerLight)
        }

        LumeAccentPreset.SAPPHIRE -> if (dark) {
            Triple(SapphireDark, Color(0xFF071A38), SapphireContainerDark)
        } else {
            Triple(SapphireLight, Color.White, SapphireContainerLight)
        }

        LumeAccentPreset.VIOLET -> if (dark) {
            Triple(VioletDark, Color(0xFF1C0A3A), VioletContainerDark)
        } else {
            Triple(VioletLight, Color.White, VioletContainerLight)
        }

        LumeAccentPreset.GOLD -> if (dark) {
            Triple(GoldDark, Color(0xFF261802), GoldContainerDark)
        } else {
            Triple(GoldLight, Color.White, GoldContainerLight)
        }
    }

private fun lightCanvasForAccent(accent: LumeAccentPreset): Pair<Color, Color> = when (accent) {
    LumeAccentPreset.WHITE -> Color(0xFFF6F7FA) to Color(0xFFECEEF3)
    LumeAccentPreset.EMERALD -> Color(0xFFF1F9F5) to Color(0xFFE3F2EB)
    LumeAccentPreset.SAPPHIRE -> Color(0xFFF2F6FC) to Color(0xFFE4ECF8)
    LumeAccentPreset.VIOLET -> Color(0xFFF6F3FC) to Color(0xFFEBE4F8)
    LumeAccentPreset.GOLD -> Color(0xFFFCF8EE) to Color(0xFFF4ECDA)
    LumeAccentPreset.CRIMSON -> Color(0xFFFCF3F6) to Color(0xFFF5E5EB)
    LumeAccentPreset.CORAL, LumeAccentPreset.TERRACOTTA -> PaperCanvas to PaperSurfaceVariant
}

private fun darkCanvasForAccent(accent: LumeAccentPreset): Pair<Color, Color> = when (accent) {
    LumeAccentPreset.WHITE -> Color(0xFF111215) to Color(0xFF23252C)
    LumeAccentPreset.EMERALD -> Color(0xFF0D1412) to Color(0xFF1C2925)
    LumeAccentPreset.SAPPHIRE -> Color(0xFF0D1119) to Color(0xFF1C2333)
    LumeAccentPreset.VIOLET -> Color(0xFF120F1A) to Color(0xFF241E33)
    LumeAccentPreset.GOLD -> Color(0xFF14120D) to Color(0xFF282319)
    LumeAccentPreset.CRIMSON -> Color(0xFF150E12) to Color(0xFF2A1E24)
    LumeAccentPreset.CORAL, LumeAccentPreset.TERRACOTTA -> GraphiteCanvas to GraphiteSurfaceVariant
}

private fun editorialLightScheme(accent: LumeAccentPreset): ColorScheme {
    val (primary, onPrimary, primaryContainer) = accentTokens(accent, dark = false)
    val (canvas, surfaceVar) = lightCanvasForAccent(accent)
    val surfaceLow = if (accent == LumeAccentPreset.WHITE || accent == LumeAccentPreset.SAPPHIRE) {
        Color(0xFFF4F6FA)
    } else {
        Color(0xFFF7EFE6)
    }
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
        background = canvas,
        onBackground = InkPrimary,
        surface = PaperElevated,
        onSurface = InkPrimary,
        surfaceVariant = surfaceVar,
        onSurfaceVariant = InkSecondary,
        surfaceContainerLowest = PaperElevated,
        surfaceContainerLow = surfaceLow,
        surfaceContainer = surfaceVar,
        surfaceContainerHigh = surfaceVar,
        outline = PaperBorder,
        outlineVariant = Color(0xFFECE2D7),
        error = ErrorEditorial,
        onError = Color.White
    )
}

private fun editorialDarkScheme(accent: LumeAccentPreset, amoled: Boolean): ColorScheme {
    val (primary, onPrimary, primaryContainer) = accentTokens(accent, dark = true)
    val (darkCanvas, darkVar) = darkCanvasForAccent(accent)
    val bg = if (amoled) AmoledCanvas else darkCanvas
    val surface = if (amoled) AmoledSurface else Color(
        red = (darkCanvas.red + 0.04f).coerceAtMost(1f),
        green = (darkCanvas.green + 0.035f).coerceAtMost(1f),
        blue = (darkCanvas.blue + 0.04f).coerceAtMost(1f)
    )
    val surfaceVariant = if (amoled) AmoledSurfaceVariant else darkVar
    val outline = if (amoled) AmoledBorder else GraphiteBorder
    val containerHigh = if (amoled) Color(0xFF222126) else Color(
        red = (darkVar.red + 0.04f).coerceAtMost(1f),
        green = (darkVar.green + 0.035f).coerceAtMost(1f),
        blue = (darkVar.blue + 0.04f).coerceAtMost(1f)
    )
    val outlineVar = if (amoled) Color(0xFF26242A) else Color(0xFF2E2A31)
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
        surfaceContainerHigh = containerHigh,
        outline = outline,
        outlineVariant = outlineVar,
        error = Color(0xFFF87171),
        onError = Color(0xFF2D0606)
    )
}

/**
 * Resolves the accent-harmonized [AtmosphericPalette] for any combination of
 * [LumeAccentPreset] and [AtmosphericPosture] (Light, Dark Graphite, AMOLED).
 */
fun resolveAtmosphericPalette(
    accent: LumeAccentPreset,
    posture: AtmosphericPosture
): AtmosphericPalette = when (accent) {
    LumeAccentPreset.CORAL -> when (posture) {
        AtmosphericPosture.LIGHT -> AtmosphericPalette(
            baseTop = Color(0xFFFBF5EE),
            baseMid = Color(0xFFF5EAE0),
            baseBottom = Color(0xFFEFE2D5),
            primaryHaloCore = CoralEditorialLight.copy(alpha = 0.22f),
            primaryHaloMid = CoralEditorialLight.copy(alpha = 0.07f),
            secondaryHaloCore = Color(0xFFF5A623).copy(alpha = 0.20f),
            secondaryHaloMid = Color(0xFFF2B05E).copy(alpha = 0.06f),
            bottomMistCore = Color(0xFFF39C7B).copy(alpha = 0.19f)
        )

        AtmosphericPosture.DARK_GRAPHITE -> AtmosphericPalette(
            baseTop = Color(0xFF131012),
            baseMid = Color(0xFF191316),
            baseBottom = Color(0xFF111014),
            primaryHaloCore = CoralEditorialDark.copy(alpha = 0.26f),
            primaryHaloMid = CoralEditorialDark.copy(alpha = 0.08f),
            secondaryHaloCore = Color(0xFFF5A623).copy(alpha = 0.17f),
            secondaryHaloMid = Color(0xFFD97706).copy(alpha = 0.05f),
            bottomMistCore = Color(0xFFE06A4B).copy(alpha = 0.18f)
        )

        AtmosphericPosture.DARK_AMOLED -> AtmosphericPalette(
            baseTop = Color.Black,
            baseMid = Color.Black,
            baseBottom = Color.Black,
            primaryHaloCore = CoralEditorialDark.copy(alpha = 0.17f),
            primaryHaloMid = CoralEditorialDark.copy(alpha = 0.045f),
            secondaryHaloCore = Color(0xFFF5A623).copy(alpha = 0.11f),
            secondaryHaloMid = Color(0xFFD97706).copy(alpha = 0.03f),
            bottomMistCore = CoralEditorialDark.copy(alpha = 0.14f)
        )
    }

    LumeAccentPreset.TERRACOTTA -> when (posture) {
        AtmosphericPosture.LIGHT -> AtmosphericPalette(
            baseTop = Color(0xFFFAF3EB),
            baseMid = Color(0xFFF3E6DA),
            baseBottom = Color(0xFFEBDBCC),
            primaryHaloCore = TerracottaLight.copy(alpha = 0.22f),
            primaryHaloMid = TerracottaLight.copy(alpha = 0.07f),
            secondaryHaloCore = Color(0xFFE09F3E).copy(alpha = 0.20f),
            secondaryHaloMid = Color(0xFFD98A3C).copy(alpha = 0.06f),
            bottomMistCore = Color(0xFFD97B54).copy(alpha = 0.18f)
        )

        AtmosphericPosture.DARK_GRAPHITE -> AtmosphericPalette(
            baseTop = Color(0xFF15100E),
            baseMid = Color(0xFF1C1411),
            baseBottom = Color(0xFF120F10),
            primaryHaloCore = TerracottaDark.copy(alpha = 0.26f),
            primaryHaloMid = TerracottaDark.copy(alpha = 0.08f),
            secondaryHaloCore = Color(0xFFE5A44D).copy(alpha = 0.16f),
            secondaryHaloMid = Color(0xFFC97B2B).copy(alpha = 0.05f),
            bottomMistCore = Color(0xFFD4724E).copy(alpha = 0.17f)
        )

        AtmosphericPosture.DARK_AMOLED -> AtmosphericPalette(
            baseTop = Color.Black,
            baseMid = Color.Black,
            baseBottom = Color.Black,
            primaryHaloCore = TerracottaDark.copy(alpha = 0.17f),
            primaryHaloMid = TerracottaDark.copy(alpha = 0.045f),
            secondaryHaloCore = Color(0xFFE5A44D).copy(alpha = 0.10f),
            secondaryHaloMid = Color(0xFFC97B2B).copy(alpha = 0.025f),
            bottomMistCore = TerracottaDark.copy(alpha = 0.14f)
        )
    }

    LumeAccentPreset.CRIMSON -> when (posture) {
        AtmosphericPosture.LIGHT -> AtmosphericPalette(
            baseTop = Color(0xFFFDF3F6),
            baseMid = Color(0xFFF7E7EE),
            baseBottom = Color(0xFFF0DCE5),
            primaryHaloCore = CrimsonLight.copy(alpha = 0.20f),
            primaryHaloMid = CrimsonLight.copy(alpha = 0.065f),
            secondaryHaloCore = Color(0xFFF472B6).copy(alpha = 0.18f),
            secondaryHaloMid = Color(0xFFFB7185).copy(alpha = 0.055f),
            bottomMistCore = Color(0xFFE86C8D).copy(alpha = 0.17f)
        )

        AtmosphericPosture.DARK_GRAPHITE -> AtmosphericPalette(
            baseTop = Color(0xFF150E12),
            baseMid = Color(0xFF1D1218),
            baseBottom = Color(0xFF120E14),
            primaryHaloCore = CrimsonDark.copy(alpha = 0.26f),
            primaryHaloMid = CrimsonDark.copy(alpha = 0.08f),
            secondaryHaloCore = Color(0xFFF472B6).copy(alpha = 0.15f),
            secondaryHaloMid = Color(0xFFBE185D).copy(alpha = 0.045f),
            bottomMistCore = Color(0xFFDB4B72).copy(alpha = 0.17f)
        )

        AtmosphericPosture.DARK_AMOLED -> AtmosphericPalette(
            baseTop = Color.Black,
            baseMid = Color.Black,
            baseBottom = Color.Black,
            primaryHaloCore = CrimsonDark.copy(alpha = 0.17f),
            primaryHaloMid = CrimsonDark.copy(alpha = 0.045f),
            secondaryHaloCore = Color(0xFFF472B6).copy(alpha = 0.10f),
            secondaryHaloMid = Color(0xFFBE185D).copy(alpha = 0.025f),
            bottomMistCore = CrimsonDark.copy(alpha = 0.13f)
        )
    }

    // Monochrome White / Pearl Platinum Atmosphere
    LumeAccentPreset.WHITE -> when (posture) {
        AtmosphericPosture.LIGHT -> AtmosphericPalette(
            baseTop = Color(0xFFFAFBFE),
            baseMid = Color(0xFFF0F2F7),
            baseBottom = Color(0xFFE5E9F0),
            primaryHaloCore = Color(0xFFFFFFFF).copy(alpha = 0.85f),
            primaryHaloMid = Color(0xFFD6DCE8).copy(alpha = 0.28f),
            secondaryHaloCore = Color(0xFFC5CEE0).copy(alpha = 0.30f),
            secondaryHaloMid = Color(0xFFDCE2EE).copy(alpha = 0.10f),
            bottomMistCore = Color(0xFFB8C2D6).copy(alpha = 0.26f)
        )

        AtmosphericPosture.DARK_GRAPHITE -> AtmosphericPalette(
            baseTop = Color(0xFF111216),
            baseMid = Color(0xFF171920),
            baseBottom = Color(0xFF0F1014),
            primaryHaloCore = Color(0xFFFFFFFF).copy(alpha = 0.19f),
            primaryHaloMid = Color(0xFFD8DEE9).copy(alpha = 0.065f),
            secondaryHaloCore = Color(0xFFB8C4D8).copy(alpha = 0.14f),
            secondaryHaloMid = Color(0xFF94A3B8).copy(alpha = 0.045f),
            bottomMistCore = Color(0xFFE2E8F0).copy(alpha = 0.15f)
        )

        AtmosphericPosture.DARK_AMOLED -> AtmosphericPalette(
            baseTop = Color.Black,
            baseMid = Color.Black,
            baseBottom = Color.Black,
            primaryHaloCore = Color(0xFFFFFFFF).copy(alpha = 0.15f),
            primaryHaloMid = Color(0xFFD8DEE9).copy(alpha = 0.04f),
            secondaryHaloCore = Color(0xFFC0CADB).copy(alpha = 0.10f),
            secondaryHaloMid = Color(0xFF94A3B8).copy(alpha = 0.025f),
            bottomMistCore = Color(0xFFFFFFFF).copy(alpha = 0.12f)
        )
    }

    LumeAccentPreset.EMERALD -> when (posture) {
        AtmosphericPosture.LIGHT -> AtmosphericPalette(
            baseTop = Color(0xFFF1FAF6),
            baseMid = Color(0xFFE5F4EC),
            baseBottom = Color(0xFFD9EDE3),
            primaryHaloCore = EmeraldAccentLight.copy(alpha = 0.20f),
            primaryHaloMid = EmeraldAccentLight.copy(alpha = 0.065f),
            secondaryHaloCore = Color(0xFF14B8A6).copy(alpha = 0.18f),
            secondaryHaloMid = Color(0xFF2DD4BF).copy(alpha = 0.055f),
            bottomMistCore = Color(0xFF34D399).copy(alpha = 0.18f)
        )

        AtmosphericPosture.DARK_GRAPHITE -> AtmosphericPalette(
            baseTop = Color(0xFF0C1412),
            baseMid = Color(0xFF111D19),
            baseBottom = Color(0xFF0B1110),
            primaryHaloCore = EmeraldAccentDark.copy(alpha = 0.24f),
            primaryHaloMid = EmeraldAccentDark.copy(alpha = 0.075f),
            secondaryHaloCore = Color(0xFF2DD4BF).copy(alpha = 0.16f),
            secondaryHaloMid = Color(0xFF0D9488).copy(alpha = 0.045f),
            bottomMistCore = Color(0xFF10B981).copy(alpha = 0.17f)
        )

        AtmosphericPosture.DARK_AMOLED -> AtmosphericPalette(
            baseTop = Color.Black,
            baseMid = Color.Black,
            baseBottom = Color.Black,
            primaryHaloCore = EmeraldAccentDark.copy(alpha = 0.16f),
            primaryHaloMid = EmeraldAccentDark.copy(alpha = 0.045f),
            secondaryHaloCore = Color(0xFF2DD4BF).copy(alpha = 0.10f),
            secondaryHaloMid = Color(0xFF0D9488).copy(alpha = 0.025f),
            bottomMistCore = EmeraldAccentDark.copy(alpha = 0.13f)
        )
    }

    LumeAccentPreset.SAPPHIRE -> when (posture) {
        AtmosphericPosture.LIGHT -> AtmosphericPalette(
            baseTop = Color(0xFFF2F7FE),
            baseMid = Color(0xFFE6EFFB),
            baseBottom = Color(0xFFDCE7F7),
            primaryHaloCore = SapphireLight.copy(alpha = 0.20f),
            primaryHaloMid = SapphireLight.copy(alpha = 0.065f),
            secondaryHaloCore = Color(0xFF06B6D4).copy(alpha = 0.18f),
            secondaryHaloMid = Color(0xFF38BDF8).copy(alpha = 0.055f),
            bottomMistCore = Color(0xFF60A5FA).copy(alpha = 0.19f)
        )

        AtmosphericPosture.DARK_GRAPHITE -> AtmosphericPalette(
            baseTop = Color(0xFF0C101A),
            baseMid = Color(0xFF111827),
            baseBottom = Color(0xFF0B0F17),
            primaryHaloCore = SapphireDark.copy(alpha = 0.25f),
            primaryHaloMid = SapphireDark.copy(alpha = 0.08f),
            secondaryHaloCore = Color(0xFF38BDF8).copy(alpha = 0.16f),
            secondaryHaloMid = Color(0xFF0284C7).copy(alpha = 0.045f),
            bottomMistCore = Color(0xFF3B82F6).copy(alpha = 0.18f)
        )

        AtmosphericPosture.DARK_AMOLED -> AtmosphericPalette(
            baseTop = Color.Black,
            baseMid = Color.Black,
            baseBottom = Color.Black,
            primaryHaloCore = SapphireDark.copy(alpha = 0.17f),
            primaryHaloMid = SapphireDark.copy(alpha = 0.045f),
            secondaryHaloCore = Color(0xFF38BDF8).copy(alpha = 0.11f),
            secondaryHaloMid = Color(0xFF0284C7).copy(alpha = 0.025f),
            bottomMistCore = SapphireDark.copy(alpha = 0.13f)
        )
    }

    LumeAccentPreset.VIOLET -> when (posture) {
        AtmosphericPosture.LIGHT -> AtmosphericPalette(
            baseTop = Color(0xFFF7F3FE),
            baseMid = Color(0xFFEEE6FB),
            baseBottom = Color(0xFFE5DBF7),
            primaryHaloCore = VioletLight.copy(alpha = 0.20f),
            primaryHaloMid = VioletLight.copy(alpha = 0.065f),
            secondaryHaloCore = Color(0xFFD946EF).copy(alpha = 0.15f),
            secondaryHaloMid = Color(0xFFC084FC).copy(alpha = 0.055f),
            bottomMistCore = Color(0xFFA78BFA).copy(alpha = 0.19f)
        )

        AtmosphericPosture.DARK_GRAPHITE -> AtmosphericPalette(
            baseTop = Color(0xFF120E1A),
            baseMid = Color(0xFF191326),
            baseBottom = Color(0xFF100D17),
            primaryHaloCore = VioletDark.copy(alpha = 0.26f),
            primaryHaloMid = VioletDark.copy(alpha = 0.08f),
            secondaryHaloCore = Color(0xFFE879F9).copy(alpha = 0.15f),
            secondaryHaloMid = Color(0xFF9333EA).copy(alpha = 0.045f),
            bottomMistCore = Color(0xFF8B5CF6).copy(alpha = 0.18f)
        )

        AtmosphericPosture.DARK_AMOLED -> AtmosphericPalette(
            baseTop = Color.Black,
            baseMid = Color.Black,
            baseBottom = Color.Black,
            primaryHaloCore = VioletDark.copy(alpha = 0.17f),
            primaryHaloMid = VioletDark.copy(alpha = 0.045f),
            secondaryHaloCore = Color(0xFFE879F9).copy(alpha = 0.10f),
            secondaryHaloMid = Color(0xFF9333EA).copy(alpha = 0.025f),
            bottomMistCore = VioletDark.copy(alpha = 0.14f)
        )
    }

    LumeAccentPreset.GOLD -> when (posture) {
        AtmosphericPosture.LIGHT -> AtmosphericPalette(
            baseTop = Color(0xFFFCF8EE),
            baseMid = Color(0xFFF6EDD9),
            baseBottom = Color(0xFFEFE2C6),
            primaryHaloCore = GoldLight.copy(alpha = 0.21f),
            primaryHaloMid = GoldLight.copy(alpha = 0.07f),
            secondaryHaloCore = Color(0xFFF59E0B).copy(alpha = 0.20f),
            secondaryHaloMid = Color(0xFFFCD34D).copy(alpha = 0.065f),
            bottomMistCore = Color(0xFFE5A93B).copy(alpha = 0.19f)
        )

        AtmosphericPosture.DARK_GRAPHITE -> AtmosphericPalette(
            baseTop = Color(0xFF14120D),
            baseMid = Color(0xFF1C1810),
            baseBottom = Color(0xFF110F0B),
            primaryHaloCore = GoldDark.copy(alpha = 0.24f),
            primaryHaloMid = GoldDark.copy(alpha = 0.075f),
            secondaryHaloCore = Color(0xFFF59E0B).copy(alpha = 0.16f),
            secondaryHaloMid = Color(0xFFB45309).copy(alpha = 0.045f),
            bottomMistCore = Color(0xFFD99B26).copy(alpha = 0.17f)
        )

        AtmosphericPosture.DARK_AMOLED -> AtmosphericPalette(
            baseTop = Color.Black,
            baseMid = Color.Black,
            baseBottom = Color.Black,
            primaryHaloCore = GoldDark.copy(alpha = 0.16f),
            primaryHaloMid = GoldDark.copy(alpha = 0.045f),
            secondaryHaloCore = Color(0xFFF59E0B).copy(alpha = 0.10f),
            secondaryHaloMid = Color(0xFFB45309).copy(alpha = 0.025f),
            bottomMistCore = GoldDark.copy(alpha = 0.13f)
        )
    }
}

@Composable
fun resolveAtmosphericPosture(themeMode: LumeThemeMode): AtmosphericPosture {
    val systemDark = isSystemInDarkTheme()
    return when (themeMode) {
        LumeThemeMode.SYSTEM -> if (systemDark) {
            AtmosphericPosture.DARK_GRAPHITE
        } else {
            AtmosphericPosture.LIGHT
        }

        LumeThemeMode.LIGHT -> AtmosphericPosture.LIGHT
        LumeThemeMode.DARK_GRAPHITE -> AtmosphericPosture.DARK_GRAPHITE
        LumeThemeMode.DARK_AMOLED -> AtmosphericPosture.DARK_AMOLED
    }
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
