package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.example.model.AccentPalette
import com.example.model.AppThemeMode
import com.example.model.FontScalePreset

private val CleanLightColorScheme = lightColorScheme(
    primary = CapCutPrimaryBlue,
    onPrimary = Color.White,
    primaryContainer = CapCutPrimaryBlueContainer,
    onPrimaryContainer = Color(0xFF00204A),
    secondary = YtRed,
    onSecondary = Color.White,
    secondaryContainer = TerracottaContainer,
    onSecondaryContainer = TerracottaOnContainer,
    tertiary = SlateTertiary,
    onTertiary = SlateOnTertiary,
    tertiaryContainer = SlateContainer,
    onTertiaryContainer = SlateOnContainer,
    background = CapCutBackground,
    onBackground = CapCutInk,
    surface = CapCutSurface,
    onSurface = CapCutInk,
    surfaceVariant = CapCutSurfaceVariant,
    onSurfaceVariant = CapCutMutedInk,
    surfaceContainerLowest = CapCutSurface,
    surfaceContainerLow = CapCutSurfaceLow,
    surfaceContainer = CapCutSurfaceVariant,
    surfaceContainerHigh = Color(0xFFDCE4EE),
    outline = CapCutOutline,
    outlineVariant = CapCutOutlineVariant,
    error = OverdueError,
    onError = Color.White,
    errorContainer = OverdueErrorContainer,
    onErrorContainer = OnOverdueErrorContainer
)

private val YouTubeDarkColorScheme = darkColorScheme(
    primary = YtBlue,
    onPrimary = CyanOnPrimary,
    primaryContainer = YtBlueContainer,
    onPrimaryContainer = CyanOnContainerDark,
    secondary = YtRed,
    onSecondary = Color.White,
    secondaryContainer = YtRedContainer,
    onSecondaryContainer = Color(0xFFFFD9DF),
    tertiary = YtEmerald,
    onTertiary = IndigoOnTertiary,
    tertiaryContainer = YtEmeraldContainer,
    onTertiaryContainer = IndigoOnContainerDark,
    background = YtVoidBackground,
    onBackground = YtTextPrimary,
    surface = YtSurface,
    onSurface = YtTextPrimary,
    surfaceVariant = YtChipSurface,
    onSurfaceVariant = YtTextSecondary,
    surfaceContainerLowest = YtSurface,
    surfaceContainerLow = YtSurfaceElevated,
    surfaceContainer = YtChipSurface,
    surfaceContainerHigh = Color(0xFF333333),
    outline = YtSurfaceBorder,
    outlineVariant = GlassBorderSoft,
    error = ErrorCrimsonDark,
    onError = ErrorOnDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark
)

private val IchigoNeonColorScheme = darkColorScheme(
    primary = IchigoCyan,
    onPrimary = Color(0xFF002026),
    primaryContainer = IchigoCyanContainer,
    onPrimaryContainer = Color(0xFFBDF7FF),
    secondary = ObsidianYouTubeRed,
    onSecondary = Color.White,
    secondaryContainer = IchigoCrimsonContainer,
    onSecondaryContainer = Color(0xFFFFD6DC),
    tertiary = ObsidianMemoryAmber,
    onTertiary = Color(0xFF2B1C00),
    tertiaryContainer = IchigoGoldContainer,
    onTertiaryContainer = Color(0xFFFFEAC2),
    background = ObsidianCanvas,
    onBackground = ObsidianPrimaryText,
    surface = ObsidianCardSurface,
    onSurface = ObsidianPrimaryText,
    surfaceVariant = Color(0xFF1E2028),
    onSurfaceVariant = ObsidianMutedText,
    surfaceContainerLowest = ObsidianCardSurface,
    surfaceContainerLow = IchigoSurfaceElevated,
    surfaceContainer = Color(0xFF21242E),
    surfaceContainerHigh = Color(0xFF272B38),
    outline = ObsidianHairlineBorder,
    outlineVariant = ObsidianHairlineBorder,
    error = ObsidianYouTubeRed,
    onError = Color.White,
    errorContainer = IchigoCrimsonContainer,
    onErrorContainer = Color(0xFFFFD6DC)
)

private val AmoledDarkColorScheme = YouTubeDarkColorScheme.copy(
    background = YtAmoledBackground,
    surface = Color(0xFF0A0A0A),
    surfaceContainerLowest = Color(0xFF101010),
    surfaceContainerLow = Color(0xFF181818),
    surfaceContainer = Color(0xFF222222)
)

val RecallShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

private fun TextUnit.scaled(factor: Float): TextUnit =
    if (this == TextUnit.Unspecified) this else this * factor

private fun TextStyle.scaled(factor: Float): TextStyle =
    if (factor == 1f) this else copy(
        fontSize = fontSize.scaled(factor),
        lineHeight = lineHeight.scaled(factor)
    )

private fun scaledTypography(base: Typography, factor: Float): Typography {
    if (factor == 1f) return base
    return Typography(
        displaySmall = base.displaySmall.scaled(factor),
        headlineMedium = base.headlineMedium.scaled(factor),
        headlineSmall = base.headlineSmall.scaled(factor),
        titleLarge = base.titleLarge.scaled(factor),
        titleMedium = base.titleMedium.scaled(factor),
        titleSmall = base.titleSmall.scaled(factor),
        bodyLarge = base.bodyLarge.scaled(factor),
        bodyMedium = base.bodyMedium.scaled(factor),
        bodySmall = base.bodySmall.scaled(factor),
        labelLarge = base.labelLarge.scaled(factor),
        labelMedium = base.labelMedium.scaled(factor),
        labelSmall = base.labelSmall.scaled(factor)
    )
}

@Composable
fun RecallTheme(
    themeMode: AppThemeMode = AppThemeMode.ICHIGO_NEON,
    accentPalette: AccentPalette = AccentPalette.NEON_CYAN,
    fontScalePreset: FontScalePreset = FontScalePreset.STANDARD,
    darkTheme: Boolean? = null,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = darkTheme ?: when (themeMode) {
        AppThemeMode.CLEAN_LIGHT -> false
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.ICHIGO_NEON,
        AppThemeMode.YOUTUBE_DARK,
        AppThemeMode.AMOLED_BLACK -> true
    }

    val baseScheme = when {
        !useDark -> CleanLightColorScheme
        themeMode == AppThemeMode.ICHIGO_NEON -> IchigoNeonColorScheme
        themeMode == AppThemeMode.AMOLED_BLACK -> AmoledDarkColorScheme
        else -> YouTubeDarkColorScheme
    }

    val colorScheme = remember(baseScheme, accentPalette, useDark) {
        when (accentPalette) {
            AccentPalette.SKY_BLUE -> baseScheme.copy(
                primary = if (useDark) YtBlue else CapCutPrimaryBlue,
                primaryContainer = if (useDark) YtBlueContainer else CapCutPrimaryBlueContainer
            )
            AccentPalette.NEON_CYAN -> baseScheme.copy(
                primary = if (useDark) IchigoCyan else Color(0xFF008FA8),
                primaryContainer = if (useDark) IchigoCyanContainer else Color(0xFFD0F6FC)
            )
            AccentPalette.YOUTUBE_RED -> baseScheme.copy(
                primary = YtRed,
                primaryContainer = if (useDark) YtRedContainer else Color(0xFFFFE4E8)
            )
            AccentPalette.AMBER_GOLD -> baseScheme.copy(
                primary = if (useDark) IchigoGold else Color(0xFFD97706),
                primaryContainer = if (useDark) IchigoGoldContainer else Color(0xFFFEF3C7)
            )
            AccentPalette.VIOLET_PULSE -> baseScheme.copy(
                primary = if (useDark) IchigoViolet else Color(0xFF7C3AED),
                primaryContainer = if (useDark) IchigoVioletContainer else Color(0xFFEDE9FE)
            )
        }
    }

    val typography = remember(fontScalePreset) {
        scaledTypography(RecallTypography, fontScalePreset.scaleFactor)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        shapes = RecallShapes,
        content = content
    )
}
