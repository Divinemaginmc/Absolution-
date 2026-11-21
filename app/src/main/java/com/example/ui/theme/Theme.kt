package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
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
    primary = DarkSagePrimary,
    onPrimary = DarkForestOnPrimary,
    primaryContainer = DarkForestContainer,
    onPrimaryContainer = DarkSageOnContainer,
    secondary = DarkCoralSecondary,
    onSecondary = DarkTerracottaOnSecondary,
    secondaryContainer = DarkTerracottaContainer,
    onSecondaryContainer = DarkCoralOnContainer,
    tertiary = DarkSlateTertiary,
    onTertiary = DarkSlateOnTertiary,
    tertiaryContainer = DarkSlateContainer,
    onTertiaryContainer = DarkSlateOnContainer,
    background = DarkMossBackground,
    onBackground = WarmIvoryInk,
    surface = DarkMossBackground,
    onSurface = WarmIvoryInk,
    surfaceVariant = DarkMossSurfaceVariant,
    onSurfaceVariant = DarkMutedMossText,
    surfaceContainerLowest = Color(0xFF0E1210),
    surfaceContainerLow = Color(0xFF171D1A),
    surfaceContainer = Color(0xFF1D2420),
    surfaceContainerHigh = Color(0xFF252D28),
    outline = DarkOutline,
    outlineVariant = Color(0xFF2B332E),
    error = Color(0xFFF28B82),
    onError = Color(0xFF56130E),
    errorContainer = Color(0xFF6B1E18),
    onErrorContainer = Color(0xFFFCDAD7)
)

val RecallShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RecallTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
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
