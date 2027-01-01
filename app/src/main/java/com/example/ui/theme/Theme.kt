package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.model.AnimationLevel

val LocalElderlyReadingMode = staticCompositionLocalOf { false }
val LocalIsDarkTheme = staticCompositionLocalOf { false }
val LocalAnimationLevel = staticCompositionLocalOf { AnimationLevel.FULL }
val LocalLightweightMode = staticCompositionLocalOf { false }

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
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F4EE),
    surfaceContainer = CardSurfaceLight,
    surfaceContainerHigh = SurfaceVariantLight,
    surfaceContainerHighest = Color(0xFFDEDAD0),
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight
)

private val HighContrastLightColorScheme = LightColorScheme.copy(
    primary = HighContrastEmeraldLight,
    background = HighContrastBgLight,
    surface = HighContrastBgLight,
    surfaceContainer = Color(0xFFFFFFFF),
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
    surfaceContainerLowest = Color(0xFF141617),
    surfaceContainerLow = Color(0xFF1C1F21),
    surfaceContainer = CardSurfaceDark,
    surfaceContainerHigh = SurfaceVariantDark,
    surfaceContainerHighest = Color(0xFF313538),
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark
)

private val HighContrastDarkColorScheme = DarkColorScheme.copy(
    primary = HighContrastTurquoiseDark,
    background = HighContrastBgDark,
    surface = HighContrastBgDark,
    surfaceContainer = Color(0xFF1C1F21),
    onBackground = HighContrastStarlightDark,
    onSurface = HighContrastStarlightDark,
    onSurfaceVariant = HighContrastMutedDark,
    outline = HighContrastOutlineDark,
    outlineVariant = HighContrastOutlineVariantDark
)

val VakitShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private tailrec fun Context.findActivityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}

@Composable
fun VakitTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    elderlyReadingMode: Boolean = false,
    animationLevel: AnimationLevel = AnimationLevel.FULL,
    lightweightMode: Boolean = false,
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

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivityOrNull()?.window ?: return@SideEffect
            runCatching {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(
        LocalElderlyReadingMode provides elderlyReadingMode,
        LocalIsDarkTheme provides darkTheme,
        LocalAnimationLevel provides animationLevel,
        LocalLightweightMode provides lightweightMode
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = VakitShapes,
            content = content
        )
    }
}
