package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.model.AppThemeMode

private val LightColorScheme = lightColorScheme(
    primary = ForestPrimary,
    onPrimary = ForestOnPrimary,
    primaryContainer = SageContainer,
    onPrimaryContainer = SageOnContainer,
    secondary = TerracottaSecondary,
    onSecondary = TerracottaOnSecondary,
    secondaryContainer = TerracottaContainer,
    onSecondaryContainer = TerracottaOnContainer,
    tertiary = SlateTertiary,
    onTertiary = SlateOnTertiary,
    tertiaryContainer = SlateContainer,
    onTertiaryContainer = SlateOnContainer,
    background = LinenBackground,
    onBackground = CharcoalInk,
    surface = WarmPaperSurface,
    onSurface = CharcoalInk,
    surfaceVariant = WarmStoneSurfaceVariant,
    onSurfaceVariant = MutedMossOnSurfaceVariant,
    surfaceContainerLowest = ElevatedIvorySurface,
    surfaceContainerLow = Color(0xFFF5F5F5),
    surfaceContainer = Color(0xFFEEEEEE),
    surfaceContainerHigh = Color(0xFFE5E5E5),
    outline = HairlineOutline,
    outlineVariant = SubtleOutlineVariant,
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

@Composable
fun RecallTheme(
    themeMode: AppThemeMode = AppThemeMode.YOUTUBE_DARK,
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        !darkTheme -> LightColorScheme
        themeMode == AppThemeMode.CLEAN_LIGHT -> LightColorScheme
        themeMode == AppThemeMode.AMOLED_BLACK -> AmoledDarkColorScheme
        else -> YouTubeDarkColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = RecallTypography,
        shapes = RecallShapes,
        content = content
    )
}
