package com.folio.core.ui

import android.graphics.Paint
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Global restrained deceleration curve from `UI_DESIGN_SYSTEM.md` §5:
 * `cubic-bezier(0.22, 1, 0.36, 1)`.
 */
val FolioEaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * Hairline separator (1px / 0.75dp) using strict 4-tier tokens.
 */
@Composable
fun FolioHairlineDivider(
    modifier: Modifier = Modifier,
    strong: Boolean = false,
) {
    val tokens = FolioDesign.tokens
    HorizontalDivider(
        modifier = modifier,
        thickness = 0.75.dp,
        color = if (strong) tokens.hairlineStrong else tokens.hairline,
    )
}

/**
 * Clean tactile raised container without straight-line top artifacts on circles/pills.
 */
@Composable
fun Modifier.folioRaisedSurface(
    shape: Shape = RoundedCornerShape(16.dp),
    backgroundColor: Color = FolioDesign.tokens.surface,
    borderColor: Color = FolioDesign.tokens.hairline,
    elevation: Dp = 2.dp,
): Modifier {
    val tokens = FolioDesign.tokens
    val withShadow = if (elevation > 0.dp) {
        this.shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = if (tokens.isDark) 0.48f else 0.08f),
            spotColor = Color.Black.copy(alpha = if (tokens.isDark) 0.56f else 0.10f),
        )
    } else {
        this
    }
    return withShadow
        .clip(shape)
        .background(backgroundColor)
        .then(
            if (borderColor != Color.Transparent) {
                Modifier.border(width = 0.75.dp, color = borderColor, shape = shape)
            } else {
                Modifier
            },
        )
}

/**
 * 1:1 HTML `.bottom-dock` floating outer shadow modifier (near anchor + ambient lift).
 */
@Composable
fun Modifier.folioFrostedDockShadow(): Modifier = folioDualGlassShadow(cornerRadius = null)

/**
 * Floating frosted surface shadow matching [folioFrostedDockShadow] for rounded rectangle popovers.
 */
@Composable
fun Modifier.folioFrostedSurfaceShadow(cornerRadius: Dp = 16.dp): Modifier =
    folioDualGlassShadow(cornerRadius = cornerRadius)

@Composable
private fun Modifier.folioDualGlassShadow(cornerRadius: Dp?): Modifier {
    val isDark = FolioDesign.tokens.isDark
    val density = LocalDensity.current
    val ambientShadow = if (isDark) Color(0xB8000000) else Color(0x26111111)
    val nearShadow = if (isDark) Color(0x88000000) else Color(0x16111111)
    val ambientPaint = remember(isDark, density) {
        with(density) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.TRANSPARENT
                setShadowLayer(24.dp.toPx(), 0f, 10.dp.toPx(), ambientShadow.toArgb())
            }
        }
    }
    val nearPaint = remember(isDark, density) {
        with(density) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.TRANSPARENT
                setShadowLayer(6.dp.toPx(), 0f, 2.dp.toPx(), nearShadow.toArgb())
            }
        }
    }

    return this.drawBehind {
        val maxRadius = size.height / 2f
        val radius = (cornerRadius?.toPx() ?: maxRadius).coerceAtMost(maxRadius)
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRoundRect(
                0f,
                0f,
                size.width,
                size.height,
                radius,
                radius,
                ambientPaint,
            )
            canvas.nativeCanvas.drawRoundRect(
                0f,
                0f,
                size.width,
                size.height,
                radius,
                radius,
                nearPaint,
            )
        }
    }
}

/**
 * Real-time frosted acrylic backdrop layer (`backdrop-filter: blur(22px)` on API 31+,
 * milky frosted surface fallback on API 28-30) + curved inner highlight & glass border.
 */
@Composable
fun FolioFrostedDockBackdrop(
    backdropLayer: GraphicsLayer?,
    backdropOffset: Offset = Offset.Zero,
    modifier: Modifier = Modifier,
    backdropOffsetProvider: (() -> Offset)? = null,
) {
    val isDark = FolioDesign.tokens.isDark
    val supportsBackdropBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdropLayer != null
    FolioFrostedBackdropImpl(
        backdropLayer = backdropLayer,
        backdropOffset = backdropOffset,
        backdropOffsetProvider = backdropOffsetProvider,
        clipShape = CircleShape,
        cornerRadius = null,
        blurRadius = 22.dp,
        glassFillTop = when {
            isDark && supportsBackdropBlur -> Color(0xD8202026)
            isDark -> Color(0xF21E1E23)
            supportsBackdropBlur -> Color(0xD8F1F1F4)
            else -> Color(0xF2EFEFF2)
        },
        glassFillBottom = when {
            isDark && supportsBackdropBlur -> Color(0xCE19191E)
            isDark -> Color(0xED19191E)
            supportsBackdropBlur -> Color(0xCEEAEAEF)
            else -> Color(0xECEAEAEF)
        },
        modifier = modifier,
    )
}

/**
 * Real-time frosted acrylic backdrop layer for anchored popovers and floating menus.
 */
@Composable
fun FolioFrostedSurfaceBackdrop(
    backdropLayer: GraphicsLayer?,
    backdropOffset: Offset = Offset.Zero,
    cornerRadius: Dp = 16.dp,
    blurRadius: Dp = 24.dp,
    modifier: Modifier = Modifier,
    backdropOffsetProvider: (() -> Offset)? = null,
) {
    val isDark = FolioDesign.tokens.isDark
    val supportsBackdropBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdropLayer != null
    FolioFrostedBackdropImpl(
        backdropLayer = backdropLayer,
        backdropOffset = backdropOffset,
        backdropOffsetProvider = backdropOffsetProvider,
        clipShape = RoundedCornerShape(cornerRadius),
        cornerRadius = cornerRadius,
        blurRadius = blurRadius,
        glassFillTop = when {
            isDark && supportsBackdropBlur -> Color(0xD4222228)
            isDark -> Color(0xF2202026)
            supportsBackdropBlur -> Color(0xD4F6F6F8)
            else -> Color(0xF2F4F4F7)
        },
        glassFillBottom = when {
            isDark && supportsBackdropBlur -> Color(0xC81B1B21)
            isDark -> Color(0xED1B1B21)
            supportsBackdropBlur -> Color(0xC8EFEFF3)
            else -> Color(0xECECECF0)
        },
        modifier = modifier,
    )
}

/**
 * Real-time frosted acrylic backdrop layer for morphing capsules whose position tracks IME frames.
 * Reads [backdropOffsetProvider] strictly in the draw phase to avoid per-frame recomposition.
 */
@Composable
fun FolioFrostedCapsuleBackdrop(
    backdropLayer: GraphicsLayer?,
    backdropOffsetProvider: () -> Offset,
    cornerRadius: Dp = 27.dp,
    modifier: Modifier = Modifier,
) {
    val isDark = FolioDesign.tokens.isDark
    val supportsBackdropBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdropLayer != null
    FolioFrostedBackdropImpl(
        backdropLayer = backdropLayer,
        backdropOffset = Offset.Zero,
        backdropOffsetProvider = backdropOffsetProvider,
        clipShape = RoundedCornerShape(cornerRadius),
        cornerRadius = cornerRadius,
        blurRadius = if (isDark) 28.dp else 24.dp,
        glassFillTop = when {
            isDark && supportsBackdropBlur -> Color(0xE8282830)
            isDark -> Color(0xF526262E)
            supportsBackdropBlur -> Color(0xDEF2F2F5)
            else -> Color(0xF2F0F0F4)
        },
        glassFillBottom = when {
            isDark && supportsBackdropBlur -> Color(0xE0202027)
            isDark -> Color(0xF21F1F26)
            supportsBackdropBlur -> Color(0xD4EAEAEF)
            else -> Color(0xECEAEAEF)
        },
        innerRimTopOverride = if (isDark) Color(0x36FFFFFF) else null,
        outerBorderOverride = if (isDark) Color(0x34F5F5F7) else null,
        modifier = modifier,
    )
}

@Composable
private fun FolioFrostedBackdropImpl(
    backdropLayer: GraphicsLayer?,
    backdropOffset: Offset,
    clipShape: Shape,
    cornerRadius: Dp?,
    blurRadius: Dp,
    glassFillTop: Color,
    glassFillBottom: Color,
    modifier: Modifier = Modifier,
    backdropOffsetProvider: (() -> Offset)? = null,
    innerRimTopOverride: Color? = null,
    outerBorderOverride: Color? = null,
) {
    val isDark = FolioDesign.tokens.isDark
    val innerRimTop = innerRimTopOverride ?: if (isDark) Color(0x28FFFFFF) else Color(0xEEFFFFFF)
    val innerRimBottom = if (isDark) Color(0x55000000) else Color(0x12111111)
    val outerBorder = outerBorderOverride ?: if (isDark) Color(0x2CF5F5F7) else Color(0x20111111)
    val fillBrush = remember(glassFillTop, glassFillBottom) {
        Brush.verticalGradient(colors = listOf(glassFillTop, glassFillBottom))
    }
    val rimBrush = remember(innerRimTop, innerRimBottom) {
        Brush.verticalGradient(colors = listOf(innerRimTop, Color.Transparent, innerRimBottom))
    }

    Box(modifier = modifier.clip(clipShape)) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdropLayer != null) {
            val blurPx = with(LocalDensity.current) { blurRadius.toPx() }
            val cachedBlurEffect = remember(blurPx) { BlurEffect(blurPx, blurPx, TileMode.Clamp) }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        renderEffect = cachedBlurEffect
                        clip = true
                    }
                    .drawBehind {
                        val offset = backdropOffsetProvider?.invoke() ?: backdropOffset
                        translate(left = -offset.x, top = -offset.y) {
                            drawLayer(backdropLayer)
                        }
                    },
            )
        }

        Box(
            modifier = Modifier
                .matchParentSize()
                .background(brush = fillBrush)
                .drawWithContent {
                    drawContent()
                    val strokePx = 1.dp.toPx()
                    val inset = strokePx / 2f
                    val maxRadiusPx = size.height / 2f
                    val radiusPx = (cornerRadius?.toPx() ?: maxRadiusPx).coerceAtMost(maxRadiusPx)
                    val corner = CornerRadius(radiusPx, radiusPx)
                    drawRoundRect(
                        brush = rimBrush,
                        topLeft = Offset(inset + 0.5.dp.toPx(), inset + 0.5.dp.toPx()),
                        size = Size(
                            size.width - (inset + 0.5.dp.toPx()) * 2f,
                            size.height - (inset + 0.5.dp.toPx()) * 2f,
                        ),
                        cornerRadius = corner,
                        style = Stroke(width = strokePx),
                    )
                    drawRoundRect(
                        color = outerBorder,
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - strokePx, size.height - strokePx),
                        cornerRadius = corner,
                        style = Stroke(width = 0.75.dp.toPx()),
                    )
                },
        )
    }
}

/**
 * 1:1 HTML `.dock-pill-bg` active sliding capsule:
 * Pure canvas surface + curved inner top highlight + soft contact shadow.
 */
@Composable
fun Modifier.folioDockActivePill(): Modifier {
    val tokens = FolioDesign.tokens
    val isDark = tokens.isDark
    val density = LocalDensity.current
    val fill = if (isDark) Color(0xFF2B2B33) else Color(0xFFFAFAFC)
    val rimTop = if (isDark) Color(0x22FFFFFF) else Color(0xF0FFFFFF)
    val rimBottom = if (isDark) Color(0x66000000) else Color(0x10111111)
    val contactShadow = if (isDark) Color(0x80000000) else Color(0x18111111)
    val shadowPaint = remember(isDark, density) {
        with(density) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.TRANSPARENT
                setShadowLayer(
                    8.dp.toPx(),
                    0f,
                    2.5.dp.toPx(),
                    contactShadow.toArgb(),
                )
            }
        }
    }
    val rimBrush = remember(isDark) {
        Brush.verticalGradient(colors = listOf(rimTop, Color.Transparent, rimBottom))
    }

    return this
        .drawBehind {
            val radius = size.height / 2f
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRoundRect(
                    0f,
                    0f,
                    size.width,
                    size.height,
                    radius,
                    radius,
                    shadowPaint,
                )
            }
        }
        .clip(CircleShape)
        .background(fill)
        .drawWithContent {
            drawContent()
            val strokePx = 0.85.dp.toPx()
            val inset = strokePx / 2f
            val corner = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(
                brush = rimBrush,
                topLeft = Offset(inset, inset),
                size = Size(size.width - strokePx, size.height - strokePx),
                cornerRadius = corner,
                style = Stroke(width = strokePx),
            )
        }
}

/**
 * Clean flat surface well for repost quote blocks and article previews (no murky top shadow).
 */
@Composable
fun Modifier.folioRecessedWell(
    shape: Shape = RoundedCornerShape(14.dp),
    backgroundColor: Color = FolioDesign.tokens.surface,
    leftAnchorColor: Color? = null,
    leftAnchorWidth: Dp = 2.5.dp,
): Modifier {
    val tokens = FolioDesign.tokens
    return this
        .clip(shape)
        .background(backgroundColor)
        .border(width = 0.75.dp, color = tokens.hairline, shape = shape)
        .drawWithContent {
            drawContent()
            if (leftAnchorColor != null) {
                drawRect(
                    color = leftAnchorColor,
                    topLeft = Offset.Zero,
                    size = Size(leftAnchorWidth.toPx(), size.height),
                )
            }
        }
}

/**
 * Tactile pill button with active press collapse (`scale 0.95` + surface press tint).
 */
@Composable
fun FolioTactilePillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    leadingIcon: ImageVector? = null,
    height: Dp = 36.dp,
) {
    val tokens = FolioDesign.tokens
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = FolioMotion.pressSpring(),
        label = "pillScale",
    )
    val bg by animateColorAsState(
        targetValue = when {
            accent && pressed -> tokens.accentPressed
            accent -> tokens.accent
            pressed -> tokens.surfacePressed
            else -> tokens.surface
        },
        animationSpec = FolioMotion.colorSpec(),
        label = "pillBg",
    )
    val fg = if (accent) Color.White else tokens.inkPrimary

    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = if (pressed) 0.5.dp.toPx() else 0f
            }
            .height(height)
            .folioRaisedSurface(
                shape = CircleShape,
                backgroundColor = bg,
                borderColor = if (accent) Color.Transparent else tokens.hairline,
                elevation = if (pressed) 0.dp else if (accent) 3.dp else 1.dp,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Grouped tactile menu container (`16.dp` radius, `--surface`, hairline border).
 */
@Composable
fun FolioGroupedCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .folioRaisedSurface(
                shape = RoundedCornerShape(16.dp),
                backgroundColor = FolioDesign.tokens.surface,
                borderColor = FolioDesign.tokens.hairline,
                elevation = 1.dp,
            ),
        content = content,
    )
}

/**
 * Single row inside an [FolioGroupedCard] or Action Sheet.
 */
@Composable
fun FolioGroupedRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    trailingText: String? = null,
    badgeCount: Int? = null,
    destructive: Boolean = false,
    showChevron: Boolean = true,
    showDivider: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val tokens = FolioDesign.tokens
    val titleColor = if (destructive) tokens.semanticRed else tokens.inkPrimary
    val iconTint = if (destructive) tokens.semanticRed else tokens.inkSecondary

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null) {
                        Modifier.clickable(onClick = onClick)
                    } else {
                        Modifier
                    },
                )
                .heightIn(min = 50.dp)
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.inkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailingContent != null) {
                trailingContent()
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (badgeCount != null && badgeCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(tokens.semanticRed)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = Color.White,
                            )
                        }
                    }
                    if (!trailingText.isNullOrBlank()) {
                        Text(
                            text = trailingText,
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.inkSecondary,
                            maxLines = 1,
                        )
                    }
                    if (showChevron && onClick != null) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = tokens.inkSecondary.copy(alpha = 0.65f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        if (showDivider) {
            FolioHairlineDivider(modifier = Modifier.padding(start = if (leadingIcon != null) 48.dp else 16.dp))
        }
    }
}

/**
 * Restrained iOS-style tactile switch (`44×26.dp`, `20.dp` white thumb, Accent active track).
 */
@Composable
fun FolioSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val trackColor by animateColorAsState(
        targetValue = if (checked) tokens.accent else tokens.hairlineStrong,
        animationSpec = FolioMotion.colorSpec(),
        label = "switchTrack",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 21.dp else 3.dp,
        animationSpec = FolioMotion.microDpSpring(),
        label = "switchThumb",
    )

    Box(
        modifier = modifier
            .size(width = 44.dp, height = 26.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptics.toggle(!checked)
                    onCheckedChange(!checked)
                },
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(20.dp)
                .shadow(elevation = 1.5.dp, shape = CircleShape)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

/**
 * Centered drag handle for bottom sheets (`36×4.dp`).
 */
@Composable
fun FolioSheetHandle(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 4.dp)
                .clip(CircleShape)
                .background(FolioDesign.tokens.hairlineStrong),
        )
    }
}

/**
 * Bottom sheet header with strictly centered title (`UI_DESIGN_SYSTEM.md` §4.2).
 */
@Composable
fun FolioSheetHeader(
    title: String,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp),
    ) {
        if (leading != null) {
            Box(modifier = Modifier.align(Alignment.CenterStart)) {
                leading()
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = FolioDesign.tokens.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center),
        )
        if (trailing != null) {
            Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                trailing()
            }
        }
    }
}

/**
 * Circular tactile icon button (zero straight-line bevel artifacts; optional shadow).
 */
@Composable
fun FolioCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp,
    containerColor: Color = FolioDesign.tokens.surface,
    pressedColor: Color = FolioDesign.tokens.surfacePressed,
    contentColor: Color = FolioDesign.tokens.inkPrimary,
    borderColor: Color = FolioDesign.tokens.hairline,
    elevation: Dp = 0.dp,
    shadowTint: Color? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = FolioMotion.pressSpring(),
        label = "circleBtnScale",
    )
    val bg by animateColorAsState(
        targetValue = if (pressed) pressedColor else containerColor,
        animationSpec = FolioMotion.colorSpec(),
        label = "circleBtnBg",
    )

    val customShadowMod = if (!pressed && elevation > 0.dp && shadowTint != null) {
        Modifier.drawBehind {
            val r = size.toPx() / 2f
            drawIntoCanvas { canvas ->
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.TRANSPARENT
                    setShadowLayer(
                        elevation.toPx() * 2f,
                        0f,
                        elevation.toPx() * 0.65f,
                        shadowTint.toArgb(),
                    )
                }
                canvas.nativeCanvas.drawCircle(center.x, center.y, r, p)
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = if (pressed) 0.5.dp.toPx() else 0f
            }
            .then(customShadowMod)
            .size(size)
            .folioRaisedSurface(
                shape = CircleShape,
                backgroundColor = bg,
                borderColor = borderColor,
                elevation = if (pressed || shadowTint != null) 0.dp else elevation,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = contentColor,
            modifier = Modifier.size(iconSize),
        )
    }
}
