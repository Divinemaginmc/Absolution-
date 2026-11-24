package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.model.AppSettings
import com.example.model.BackdropMode
import com.example.ui.theme.CapCutSkyWashMid
import com.example.ui.theme.CapCutSkyWashTop
import com.example.ui.theme.GoogleBlue
import com.example.ui.theme.GoogleGreen
import com.example.ui.theme.GoogleRed
import com.example.ui.theme.GoogleYellow
import com.example.ui.theme.IchigoCyan

val LocalCardOpacity = compositionLocalOf { 0.96f }
val LocalHasBackdropMedia = compositionLocalOf { false }

/**
 * Transformative atmospheric backdrop supporting:
 * - Clean Studio (CapCut airy sky-blue top wash in Light, clean dark surface in Dark)
 * - Bundled Ichigo Neon artwork
 * - Custom Gallery photo via Photo Picker
 * Plus user-controlled Blur, Dim scrim, Card Opacity, and the faint "ABSOLUTION" watermark.
 */
@Composable
fun AtmosphericBackdrop(
    settings: AppSettings = AppSettings(),
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val context = LocalContext.current
    val bgColor = MaterialTheme.colorScheme.background
    val isLight = bgColor.luminance() > 0.5f

    val hasMediaBackdrop = settings.backdropMode == BackdropMode.ICHIGO_ARTWORK ||
        (settings.backdropMode == BackdropMode.CUSTOM_PHOTO && !settings.customBackdropUri.isNullOrBlank())

    val effectiveCardOpacity = if (hasMediaBackdrop) settings.cardOpacity.coerceIn(0.55f, 1.0f) else 1.0f

    CompositionLocalProvider(
        LocalCardOpacity provides effectiveCardOpacity,
        LocalHasBackdropMedia provides hasMediaBackdrop
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(bgColor)
        ) {
            when (settings.backdropMode) {
                BackdropMode.CLEAN_SURFACE -> {
                    if (isLight) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(290.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            CapCutSkyWashTop.copy(alpha = 0.72f),
                                            CapCutSkyWashMid.copy(alpha = 0.42f),
                                            bgColor.copy(alpha = 0f)
                                        )
                                    )
                                )
                        )
                    }
                }

                BackdropMode.ICHIGO_ARTWORK -> {
                    val blurModifier = if (settings.backdropBlurDp > 0.5f) {
                        Modifier.blur(settings.backdropBlurDp.dp)
                    } else {
                        Modifier
                    }
                    Image(
                        painter = painterResource(id = R.drawable.bg_ichigo_neon),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(blurModifier)
                    )
                    val scrimColor = if (isLight) Color.White else Color(0xFF06080E)
                    val dimAlpha = if (isLight) {
                        (settings.backdropDimAlpha + 0.35f).coerceIn(0.35f, 0.90f)
                    } else {
                        settings.backdropDimAlpha.coerceIn(0.10f, 0.85f)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(scrimColor.copy(alpha = dimAlpha))
                    )
                }

                BackdropMode.CUSTOM_PHOTO -> {
                    val uri = settings.customBackdropUri
                    if (!uri.isNullOrBlank()) {
                        val blurModifier = if (settings.backdropBlurDp > 0.5f) {
                            Modifier.blur(settings.backdropBlurDp.dp)
                        } else {
                            Modifier
                        }
                        AsyncImage(
                            model = remember(uri, context) {
                                ImageRequest.Builder(context).data(uri).crossfade(false).build()
                            },
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(blurModifier)
                        )
                        val scrimColor = if (isLight) Color.White else Color.Black
                        val dimAlpha = if (isLight) {
                            (settings.backdropDimAlpha + 0.28f).coerceIn(0.28f, 0.88f)
                        } else {
                            settings.backdropDimAlpha.coerceIn(0.12f, 0.85f)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(scrimColor.copy(alpha = dimAlpha))
                        )
                    }
                }
            }

            // Faint Watermark Layer ("ABSOLUTION" or user-customized in Settings)
            if (settings.watermarkEnabled && settings.watermarkText.isNotBlank()) {
                val watermarkColor = if (isLight) {
                    MaterialTheme.colorScheme.primary
                } else {
                    IchigoCyan
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(settings.watermarkOpacity.coerceIn(0.02f, 0.35f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = settings.watermarkText.uppercase(),
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 10.sp,
                        color = watermarkColor,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.rotate(-22f)
                    )
                }
            }

            content()
        }
    }
}

/**
 * Crisp card/surface respecting backdrop transparency when image/artwork backdrops are active.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    shadowElevation: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val cardOpacity = LocalCardOpacity.current
    val resolvedColor = remember(containerColor, cardOpacity) {
        if (cardOpacity < 0.99f) {
            containerColor.copy(alpha = (containerColor.alpha * cardOpacity).coerceIn(0.45f, 1f))
        } else {
            containerColor
        }
    }
    val borderStroke = remember(borderColor) { BorderStroke(1.dp, borderColor) }
    val interactiveModifier = if (onClick != null) {
        Modifier
            .clip(shape)
            .clickable(onClick = onClick)
    } else {
        Modifier
    }

    Surface(
        color = resolvedColor,
        shape = shape,
        shadowElevation = shadowElevation,
        border = borderStroke,
        modifier = modifier.then(interactiveModifier),
        content = content
    )
}

/**
 * Small crisp 4-color Google "G" emblem drawn cleanly on Canvas without external bitmaps.
 */
@Composable
fun GoogleGLogo(
    size: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val strokeWidth = this.size.minDimension * 0.22f
        val inset = strokeWidth / 2f
        val arcSize = Size(this.size.width - strokeWidth, this.size.height - strokeWidth)
        val topLeft = Offset(inset, inset)

        // Top red arc
        drawArc(
            color = GoogleRed,
            startAngle = -145f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Left yellow arc
        drawArc(
            color = GoogleYellow,
            startAngle = 140f,
            sweepAngle = 78f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Bottom green arc
        drawArc(
            color = GoogleGreen,
            startAngle = 35f,
            sweepAngle = 108f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Right blue arc
        drawArc(
            color = GoogleBlue,
            startAngle = -5f,
            sweepAngle = 52f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Horizontal blue crossbar
        val cy = this.size.height / 2f
        drawLine(
            color = GoogleBlue,
            start = Offset(this.size.width * 0.50f, cy),
            end = Offset(this.size.width - inset * 0.6f, cy),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Butt
        )
    }
}

/**
 * App logo with clean 1:1 crop and crisp border.
 */
@Composable
fun GlowingBrandLogo(
    size: Dp,
    cornerRadius: Dp = 14.dp,
    @Suppress("UNUSED_PARAMETER") glowIntensity: Float = 0.35f,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(cornerRadius)
    val borderColor = MaterialTheme.colorScheme.outline

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size)
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_absolute_magin_icon),
            contentDescription = "Absolute Magin logo",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .aspectRatio(1f)
                .clip(shape)
                .border(width = 1.dp, color = borderColor, shape = shape)
        )
    }
}

data class FloatingNavDestination<T>(
    val route: T,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val badgeCount: Int = 0,
    val testTag: String
)

/**
 * CapCut + YouTube inspired 4-tab bottom navigation bar with crisp icons, pill highlight,
 * and minimum 48dp accessible touch targets.
 */
@Composable
fun <T> FloatingGlassNavBar(
    destinations: List<FloatingNavDestination<T>>,
    currentRoute: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val surfaceColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
    val dividerColor = MaterialTheme.colorScheme.outlineVariant

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
            shape = RoundedCornerShape(30.dp),
            shadowElevation = 8.dp,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)),
            modifier = Modifier
                .widthIn(max = 540.dp)
                .fillMaxWidth()
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                destinations.forEach { dest ->
                    val selected = dest.route == currentRoute
                    val contentColor = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val pillBg = if (selected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                    } else {
                        Color.Transparent
                    }
                    val iconTint = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(
                                indication = ripple(),
                                interactionSource = remember { MutableInteractionSource() },
                                onClick = {
                                    if (!selected) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onSelect(dest.route)
                                }
                            )
                            .padding(vertical = 2.dp)
                            .testTag(dest.testTag)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(pillBg)
                                    .padding(horizontal = 14.dp, vertical = 4.dp)
                            ) {
                                val icon = if (selected) dest.selectedIcon else dest.unselectedIcon
                                if (dest.badgeCount > 0) {
                                    BadgedBox(
                                        badge = {
                                            Badge(
                                                containerColor = MaterialTheme.colorScheme.secondary,
                                                contentColor = Color.White
                                            ) {
                                                Text("${dest.badgeCount}")
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = dest.label,
                                            tint = iconTint,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = dest.label,
                                        tint = iconTint,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Text(
                                text = dest.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = contentColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Lightweight static skeleton cards for fast loading.
 */
@Composable
fun MemorySkeletonList(
    count: Int = 3,
    modifier: Modifier = Modifier
) {
    val placeholderColor = MaterialTheme.colorScheme.surfaceVariant

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        repeat(count) { index ->
            GlassSurface(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(placeholderColor)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(placeholderColor)
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(if (index % 2 == 0) 0.72f else 0.56f)
                                    .height(16.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(placeholderColor)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.45f)
                                    .height(12.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(placeholderColor)
                            )
                        }
                    }
                }
            }
        }
    }
}
