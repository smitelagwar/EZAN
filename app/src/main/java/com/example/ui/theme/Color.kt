package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Anatolian Serenity — Light Palette (Warm Alabaster, Deep Emerald & Antique Gold)
val EmeraldPrimary = Color(0xFF0F4C45)
val EmeraldOnPrimary = Color(0xFFFFFFFF)
val EmeraldPrimaryContainer = Color(0xFFCDEEE8)
val EmeraldOnPrimaryContainer = Color(0xFF062C27)

val AntiqueGoldSecondary = Color(0xFF9C6F23)
val AntiqueGoldOnSecondary = Color(0xFFFFFFFF)
val AntiqueGoldContainer = Color(0xFFF9E6C4)
val AntiqueGoldOnContainer = Color(0xFF3A2500)

val TerracottaTertiary = Color(0xFF9F4D3B)
val TerracottaOnTertiary = Color(0xFFFFFFFF)
val TerracottaContainer = Color(0xFFFFDAD2)
val TerracottaOnContainer = Color(0xFF3C1209)

val AlabasterBackground = Color(0xFFF7F4EE)
val InkOnBackground = Color(0xFF141D1B)
val AlabasterSurface = Color(0xFFF7F4EE)
val CardSurfaceLight = Color(0xFFFFFFFF)
val SurfaceVariantLight = Color(0xFFEBE5DA)
val OnSurfaceVariantLight = Color(0xFF495754)
val OutlineLight = Color(0xFFC7BFB1)
val OutlineVariantLight = Color(0xFFE2DCD1)

// Anatolian Night — Dark Palette (Midnight Sapphire, Luminous Turquoise & Warm Brass)
val TurquoisePrimaryDark = Color(0xFF4FD1BC)
val TurquoiseOnPrimaryDark = Color(0xFF003730)
val TurquoisePrimaryContainerDark = Color(0xFF0D4A42)
val TurquoiseOnPrimaryContainerDark = Color(0xFFC7F7EE)

val BrassGoldSecondaryDark = Color(0xFFE8B85A)
val BrassGoldOnSecondaryDark = Color(0xFF3E2900)
val BrassGoldContainerDark = Color(0xFF5A3D06)
val BrassGoldOnContainerDark = Color(0xFFFFE4B5)

val CoralTertiaryDark = Color(0xFFF09D8B)
val CoralOnTertiaryDark = Color(0xFF4C190F)
val CoralContainerDark = Color(0xFF6B2D20)
val CoralOnContainerDark = Color(0xFFFFDAD2)

val MidnightBackground = Color(0xFF0B1319)
val StarlightOnBackground = Color(0xFFE7EFEA)
val MidnightSurface = Color(0xFF0B1319)
val CardSurfaceDark = Color(0xFF132029)
val SurfaceVariantDark = Color(0xFF1C2D38)
val OnSurfaceVariantDark = Color(0xFFA7B8B5)
val OutlineDark = Color(0xFF384C58)
val OutlineVariantDark = Color(0xFF213440)

// High-Contrast Tokens for Elder-Friendly Easy Reading Mode
val HighContrastEmeraldLight = Color(0xFF073A34)
val HighContrastInkLight = Color(0xFF050B0A)
val HighContrastMutedLight = Color(0xFF1F2D2A)
val HighContrastOutlineLight = Color(0xFF5D6C68)
val HighContrastOutlineVariantLight = Color(0xFF8C9A96)
val HighContrastBgLight = Color(0xFFFCFBF8)

val HighContrastTurquoiseDark = Color(0xFF78F3DD)
val HighContrastStarlightDark = Color(0xFFFFFFFF)
val HighContrastMutedDark = Color(0xFFD5E5E1)
val HighContrastOutlineDark = Color(0xFF7B98A8)
val HighContrastOutlineVariantDark = Color(0xFF476270)
val HighContrastBgDark = Color(0xFF050B10)

// Dynamic Time-of-Day Celestial Gradients (Hero Atmosphere)
data class SkyAtmosphere(
    val topColor: Color,
    val midColor: Color,
    val bottomColor: Color,
    val accentGlow: Color,
    val onSkyPrimary: Color = Color(0xFFFDFBF7),
    val onSkyMuted: Color = Color(0xFFD5E3DF)
)

object PrayerAtmospheres {
    val Imsak = SkyAtmosphere(
        topColor = Color(0xFF111834),
        midColor = Color(0xFF23305C),
        bottomColor = Color(0xFF3F4668),
        accentGlow = Color(0xFFE9B96E)
    )
    val Gunes = SkyAtmosphere(
        topColor = Color(0xFF1D4350),
        midColor = Color(0xFF3F6A6A),
        bottomColor = Color(0xFFB57C43),
        accentGlow = Color(0xFFFFD88A)
    )
    val Ogle = SkyAtmosphere(
        topColor = Color(0xFF0A433D),
        midColor = Color(0xFF13635A),
        bottomColor = Color(0xFF1F7D71),
        accentGlow = Color(0xFFE7C576)
    )
    val Ikindi = SkyAtmosphere(
        topColor = Color(0xFF1A4346),
        midColor = Color(0xFF425D56),
        bottomColor = Color(0xFFA66B3B),
        accentGlow = Color(0xFFF4C57A)
    )
    val Aksam = SkyAtmosphere(
        topColor = Color(0xFF1B1B3A),
        midColor = Color(0xFF4A2C4A),
        bottomColor = Color(0xFF9C4D47),
        accentGlow = Color(0xFFF5BA73)
    )
    val Yatsi = SkyAtmosphere(
        topColor = Color(0xFF08141E),
        midColor = Color(0xFF0E2936),
        bottomColor = Color(0xFF163D44),
        accentGlow = Color(0xFFE5B95C)
    )
}
