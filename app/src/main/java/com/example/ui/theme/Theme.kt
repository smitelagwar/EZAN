package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

val LocalElderlyReadingMode = staticCompositionLocalOf { false }

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldPrimaryContainer,
    onPrimaryContainer = EmeraldOnPrimaryContainer,
    secondary = AntiqueGoldSecondary,
    onSecondary = AntiqueGoldOnSecondary,
    secondaryContainer = AntiqueGoldContainer,
    onSecondaryContainer = AntiqueGoldOnContainer,
    tertiary = TerracottaTertiary,
    onTertiary = TerracottaOnTertiary,
    tertiaryContainer = TerracottaContainer,
    onTertiaryContainer = TerracottaOnContainer,
    background = AlabasterBackground,
    onBackground = InkOnBackground,
    surface = AlabasterSurface,
    onSurface = InkOnBackground,
    surfaceContainerLowest = CardSurfaceLight,
    surfaceContainerLow = ColorTokens.LightCardElevated,
    surfaceContainer = CardSurfaceLight,
    surfaceContainerHigh = SurfaceVariantLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight
)

private val HighContrastLightColorScheme = LightColorScheme.copy(
    primary = HighContrastEmeraldLight,
    background = HighContrastBgLight,
    surface = HighContrastBgLight,
    onBackground = HighContrastInkLight,
    onSurface = HighContrastInkLight,
    onSurfaceVariant = HighContrastMutedLight,
    outline = HighContrastOutlineLight,
    outlineVariant = HighContrastOutlineVariantLight
)

private val DarkColorScheme = darkColorScheme(
    primary = TurquoisePrimaryDark,
    onPrimary = TurquoiseOnPrimaryDark,
    primaryContainer = TurquoisePrimaryContainerDark,
    onPrimaryContainer = TurquoiseOnPrimaryContainerDark,
    secondary = BrassGoldSecondaryDark,
    onSecondary = BrassGoldOnSecondaryDark,
    secondaryContainer = BrassGoldContainerDark,
    onSecondaryContainer = BrassGoldOnContainerDark,
    tertiary = CoralTertiaryDark,
    onTertiary = CoralOnTertiaryDark,
    tertiaryContainer = CoralContainerDark,
    onTertiaryContainer = CoralOnContainerDark,
    background = MidnightBackground,
    onBackground = StarlightOnBackground,
    surface = MidnightSurface,
    onSurface = StarlightOnBackground,
    surfaceContainerLowest = ColorTokens.DarkCardDeep,
    surfaceContainerLow = CardSurfaceDark,
    surfaceContainer = CardSurfaceDark,
    surfaceContainerHigh = SurfaceVariantDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark
)

private val HighContrastDarkColorScheme = DarkColorScheme.copy(
    primary = HighContrastTurquoiseDark,
    background = HighContrastBgDark,
    surface = HighContrastBgDark,
    onBackground = HighContrastStarlightDark,
    onSurface = HighContrastStarlightDark,
    onSurfaceVariant = HighContrastMutedDark,
    outline = HighContrastOutlineDark,
    outlineVariant = HighContrastOutlineVariantDark
)

private object ColorTokens {
    val LightCardElevated = androidx.compose.ui.graphics.Color(0xFFFDFCF9)
    val DarkCardDeep = androidx.compose.ui.graphics.Color(0xFF0F1A22)
}

val VakitShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun VakitTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    elderlyReadingMode: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        darkTheme && elderlyReadingMode -> HighContrastDarkColorScheme
        darkTheme -> DarkColorScheme
        elderlyReadingMode -> HighContrastLightColorScheme
        else -> LightColorScheme
    }
    val typography = remember(elderlyReadingMode) {
        createScaledTypography(elderlyReadingMode)
    }

    CompositionLocalProvider(LocalElderlyReadingMode provides elderlyReadingMode) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = VakitShapes,
            content = content
        )
    }
}
