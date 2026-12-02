package com.example.engine.theme

import androidx.compose.foundation.Canvas
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.example.engine.text.AbsFonts

/*
 * Deluxe Edition: the Absolution theme built from the reference boards.
 * - deluxeColorScheme(): a full Material 3 dark scheme derived from an AbsPalette.
 * - deluxeTypography(): display styles switch to the Archivo Black hero face.
 * - DeluxeBackdrop(): the drawn wallpaper (gradient field, two neon glows, faint HUD grid, corner brackets,
 *   blade marks). One static Canvas: it only redraws when the size or palette changes, never per frame.
 */

/** Readable ink on [c]: black on bright accents (neon green, mint), white on deep ones (magenta). */
private fun onColor(c: Color): Color = if (c.luminance() > 0.45f) Color(0xFF0B0B10) else Color.White

/** A full dark Material scheme from the palette. Surfaces step from the background toward the panel colour. */
fun deluxeColorScheme(p: AbsPalette): ColorScheme {
    fun mix(t: Float) = lerp(p.bg, p.panel, t)
    return darkColorScheme(
        primary = p.primary,
        onPrimary = onColor(p.primary),
        primaryContainer = lerp(p.panel, p.primary, 0.35f),
        onPrimaryContainer = Color.White,
        inversePrimary = p.accent2,
        secondary = p.accent,
        onSecondary = onColor(p.accent),
        secondaryContainer = lerp(p.panel, p.accent, 0.30f),
        onSecondaryContainer = Color.White,
        tertiary = p.accent2,
        onTertiary = onColor(p.accent2),
        tertiaryContainer = lerp(p.panel, p.accent2, 0.35f),
        onTertiaryContainer = Color.White,
        background = p.bg,
        onBackground = p.ink,
        surface = mix(0.25f),
        onSurface = p.ink,
        surfaceVariant = mix(0.70f),
        onSurfaceVariant = p.inkDim,
        surfaceTint = p.primary,
        inverseSurface = Color(0xFFF4F0F6),
        inverseOnSurface = p.bg,
        error = Color(0xFFFF4D5E),
        onError = Color.White,
        errorContainer = Color(0xFF5C1020),
        onErrorContainer = Color(0xFFFFDADF),
        outline = lerp(p.panel, Color.White, 0.38f),
        outlineVariant = lerp(p.panel, Color.White, 0.16f),
        scrim = Color.Black,
        surfaceBright = mix(1.0f),
        surfaceDim = p.bg,
        surfaceContainerLowest = mix(0.18f),
        surfaceContainerLow = mix(0.35f),
        surfaceContainer = mix(0.50f),
        surfaceContainerHigh = mix(0.68f),
        surfaceContainerHighest = mix(0.85f),
    )
}

/** Same sizes as [base]; the display styles take the hero face. */
fun deluxeTypography(base: Typography): Typography = base.copy(
    displayLarge = base.displayLarge.copy(fontFamily = AbsFonts.Hero),
    displayMedium = base.displayMedium.copy(fontFamily = AbsFonts.Hero),
    displaySmall = base.displaySmall.copy(fontFamily = AbsFonts.Hero),
)

/** The Deluxe wallpaper. Static: drawn once per size / palette. */
@Composable
fun DeluxeBackdrop(p: AbsPalette, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        // 1. Field: deep background into the panel colour, like the magenta hero board.
        drawRect(Brush.verticalGradient(0f to p.bg, 0.55f to lerp(p.bg, p.panel, 0.55f), 1f to lerp(p.panel, p.accent2, 0.35f)))
        // 2. Two soft neon glows (top-right primary, bottom-left accent), like the dark neon art app.
        glow(p.primary.copy(alpha = 0.34f), Offset(w * 0.92f, h * 0.08f), maxOf(w, h) * 0.55f)
        glow(p.accent.copy(alpha = 0.22f), Offset(w * 0.05f, h * 0.80f), maxOf(w, h) * 0.50f)
        // 3. Faint HUD grid + crosshairs (anime stories board).
        val step = w / 6f
        val grid = p.line.copy(alpha = p.line.alpha * 0.32f)
        var x = step
        while (x < w) { drawLine(grid, Offset(x, 0f), Offset(x, h), 1f); x += step }
        var y = step
        while (y < h) { drawLine(grid, Offset(0f, y), Offset(w, y), 1f); y += step }
        val cross = p.line.copy(alpha = p.line.alpha * 0.9f)
        val arm = step * 0.09f
        var cy = step * 2
        while (cy < h - step) {
            for (cx in listOf(step, w - step)) {
                drawLine(cross, Offset(cx - arm, cy), Offset(cx + arm, cy), 1.5f)
                drawLine(cross, Offset(cx, cy - arm), Offset(cx, cy + arm), 1.5f)
            }
            cy += step * 2
        }
        // 4. Corner brackets framing the screen.
        val b = step * 0.32f; val m = step * 0.18f; val t = 2.2f
        val bc = p.ink.copy(alpha = 0.28f)
        drawLine(bc, Offset(m, m), Offset(m + b, m), t); drawLine(bc, Offset(m, m), Offset(m, m + b), t)
        drawLine(bc, Offset(w - m, m), Offset(w - m - b, m), t); drawLine(bc, Offset(w - m, m), Offset(w - m, m + b), t)
        drawLine(bc, Offset(m, h - m), Offset(m + b, h - m), t); drawLine(bc, Offset(m, h - m), Offset(m, h - m - b), t)
        drawLine(bc, Offset(w - m, h - m), Offset(w - m - b, h - m), t); drawLine(bc, Offset(w - m, h - m), Offset(w - m, h - m - b), t)
        // 5. Two blade marks (the shuriken ornaments), very faint.
        blade(Offset(w * 0.86f, h * 0.30f), step * 0.55f, p.ink.copy(alpha = 0.07f))
        blade(Offset(w * 0.14f, h * 0.62f), step * 0.40f, p.ink.copy(alpha = 0.05f))
    }
}

private fun DrawScope.glow(c: Color, center: Offset, radius: Float) {
    drawCircle(Brush.radialGradient(listOf(c, c.copy(alpha = 0f)), center = center, radius = radius), radius = radius, center = center)
}

/** Four-point blade star. */
private fun DrawScope.blade(c: Offset, r: Float, color: Color) {
    val k = r * 0.22f
    val path = Path().apply {
        moveTo(c.x, c.y - r); lineTo(c.x + k, c.y - k)
        lineTo(c.x + r, c.y); lineTo(c.x + k, c.y + k)
        lineTo(c.x, c.y + r); lineTo(c.x - k, c.y + k)
        lineTo(c.x - r, c.y); lineTo(c.x - k, c.y - k)
        close()
    }
    drawPath(path, color)
}
