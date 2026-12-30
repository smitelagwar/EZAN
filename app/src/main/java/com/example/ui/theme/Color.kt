package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// =============================================================================
// "ezan vakti — Gün" Unified Minimalist Palette
// Rooted strictly in Gün Ink (#181A1B), Gün Paper (#E8E5DE), and calm Emerald
// =============================================================================

// Light Palette — Gün Kağıt (Warm Stone Paper, Charcoal Ink, Calm Architectural Emerald)
val EmeraldPrimary = Color(0xFF0E7C5F)
val EmeraldOnPrimary = Color(0xFFFFFFFF)
val EmeraldPrimaryContainer = Color(0xFFDDF2EB)
val EmeraldOnPrimaryContainer = Color(0xFF073B2D)

val AntiqueGoldSecondary = Color(0xFF8C6A30)
val AntiqueGoldOnSecondary = Color(0xFFFFFFFF)
val AntiqueGoldContainer = Color(0xFFF2E7D3)
val AntiqueGoldOnContainer = Color(0xFF3A280A)

val TerracottaTertiary = Color(0xFFB44C3D)
val TerracottaOnTertiary = Color(0xFFFFFFFF)
val TerracottaContainer = Color(0xFFFCE0DB)
val TerracottaOnContainer = Color(0xFF47150E)

val AlabasterBackground = Color(0xFFF0EDE6)
val InkOnBackground = Color(0xFF181A1B)
val AlabasterSurface = Color(0xFFF0EDE6)
val CardSurfaceLight = Color(0xFFFAF9F6)
val SurfaceVariantLight = Color(0xFFE6E2D9)
val OnSurfaceVariantLight = Color(0xFF606360)
val OutlineLight = Color(0xFFBDB8AE)
val OutlineVariantLight = Color(0xFFDDD9D0)

// Dark Palette — Gün Mürekkep (Charcoal Ink #181A1B, Gün Paper #E8E5DE, Luminous Emerald)
val TurquoisePrimaryDark = Color(0xFF10C48F)
val TurquoiseOnPrimaryDark = Color(0xFF08241C)
val TurquoisePrimaryContainerDark = Color(0xFF16372D)
val TurquoiseOnPrimaryContainerDark = Color(0xFFA7F5DC)

val BrassGoldSecondaryDark = Color(0xFFD9B56F)
val BrassGoldOnSecondaryDark = Color(0xFF332508)
val BrassGoldContainerDark = Color(0xFF362D1C)
val BrassGoldOnContainerDark = Color(0xFFF3DFB6)

val CoralTertiaryDark = Color(0xFFE87A6D)
val CoralOnTertiaryDark = Color(0xFF421510)
val CoralContainerDark = Color(0xFF4A211C)
val CoralOnContainerDark = Color(0xFFFFDBD6)

val MidnightBackground = Color(0xFF181A1B)
val StarlightOnBackground = Color(0xFFE8E5DE)
val MidnightSurface = Color(0xFF181A1B)
val CardSurfaceDark = Color(0xFF212426)
val SurfaceVariantDark = Color(0xFF2A2E30)
val OnSurfaceVariantDark = Color(0xFF9E9C96)
val OutlineDark = Color(0xFF474C50)
val OutlineVariantDark = Color(0xFF303538)

// High-Contrast Tokens for Elder-Friendly Easy Reading Mode
val HighContrastEmeraldLight = Color(0xFF095E47)
val HighContrastInkLight = Color(0xFF0C0E0F)
val HighContrastMutedLight = Color(0xFF2B2F2E)
val HighContrastOutlineLight = Color(0xFF6E6B64)
val HighContrastOutlineVariantLight = Color(0xFFB5B0A5)
val HighContrastBgLight = Color(0xFFF6F4EE)

val HighContrastTurquoiseDark = Color(0xFF2BE3AC)
val HighContrastStarlightDark = Color(0xFFF7F5F0)
val HighContrastMutedDark = Color(0xFFD5D2CA)
val HighContrastOutlineDark = Color(0xFF7B8085)
val HighContrastOutlineVariantDark = Color(0xFF474D52)
val HighContrastBgDark = Color(0xFF101213)

// Dedicated Success Emerald for green checkmarks across Light & Dark themes
val VakitSuccessEmeraldLight = Color(0xFF0E8A68)
val VakitSuccessEmeraldDark = Color(0xFF10C994)

// Calm Architectural Time-of-Day Hero Atmospheres (Rooted in Gün Ink #181A1B)
data class SkyAtmosphere(
    val topColor: Color,
    val midColor: Color,
    val bottomColor: Color,
    val accentGlow: Color,
    val onSkyPrimary: Color = Color(0xFFE8E5DE),
    val onSkyMuted: Color = Color(0xFFA7A59F)
)

object PrayerAtmospheres {
    val Imsak = SkyAtmosphere(
        topColor = Color(0xFF161922),
        midColor = Color(0xFF1C202B),
        bottomColor = Color(0xFF232836),
        accentGlow = Color(0xFF74D9B8)
    )
    val Gunes = SkyAtmosphere(
        topColor = Color(0xFF1D2022),
        midColor = Color(0xFF272A2B),
        bottomColor = Color(0xFF39342C),
        accentGlow = Color(0xFFE5C07B)
    )
    val Ogle = SkyAtmosphere(
        topColor = Color(0xFF181C1D),
        midColor = Color(0xFF1E2526),
        bottomColor = Color(0xFF253030),
        accentGlow = Color(0xFF10C48F)
    )
    val Ikindi = SkyAtmosphere(
        topColor = Color(0xFF1B1D1E),
        midColor = Color(0xFF242626),
        bottomColor = Color(0xFF332D26),
        accentGlow = Color(0xFFDAB673)
    )
    val Aksam = SkyAtmosphere(
        topColor = Color(0xFF1A191E),
        midColor = Color(0xFF252128),
        bottomColor = Color(0xFF36282A),
        accentGlow = Color(0xFFE4A578)
    )
    val Yatsi = SkyAtmosphere(
        topColor = Color(0xFF151718),
        midColor = Color(0xFF1A1D1E),
        bottomColor = Color(0xFF212628),
        accentGlow = Color(0xFF10C48F)
    )
}
