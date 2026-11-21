package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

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
    surfaceContainerLow = Color(0xFFF5F2EB),
    surfaceContainer = Color(0xFFEFECE3),
    surfaceContainerHigh = Color(0xFFE9E4D9),
    outline = HairlineOutline,
    outlineVariant = SubtleOutlineVariant,
    error = OverdueError,
    onError = Color.White,
    errorContainer = OverdueErrorContainer,
    onErrorContainer = OnOverdueErrorContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = CyanGlowPrimary,
    onPrimary = CyanOnPrimary,
    primaryContainer = CyanContainerDark,
    onPrimaryContainer = CyanOnContainerDark,
    secondary = EmberSecondary,
    onSecondary = EmberOnSecondary,
    secondaryContainer = EmberContainerDark,
    onSecondaryContainer = EmberOnContainerDark,
    tertiary = IndigoAiTertiary,
    onTertiary = IndigoOnTertiary,
    tertiaryContainer = IndigoContainerDark,
    onTertiaryContainer = IndigoOnContainerDark,
    background = ObsidianVoidBackground,
    onBackground = CrispSnowInk,
    surface = ObsidianSurface,
    onSurface = CrispSnowInk,
    surfaceVariant = ObsidianGlassVariant,
    onSurfaceVariant = SlateMutedInk,
    surfaceContainerLowest = ObsidianGlassCard,
    surfaceContainerLow = ObsidianGlassElevated,
    surfaceContainer = ObsidianGlassHigh,
    surfaceContainerHigh = Color(0xFF26314A),
    outline = GlassBorderSubtle,
    outlineVariant = GlassBorderSoft,
    error = ErrorCrimsonDark,
    onError = ErrorOnDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark
)

val RecallShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RecallTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = RecallTypography,
        shapes = RecallShapes,
        content = content
    )
}
