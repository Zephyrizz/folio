package com.folio.core.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val XRepostGreen = Color(0xFF00BA7C)

private val XLikeParticleColors = listOf(
    Color(0xFFE5483A), // Folio brand red
    Color(0xFFF91880), // X rose pink
    Color(0xFFFF9500), // Warm orange
    Color(0xFFAF52DE), // Violet
    Color(0xFF0A84FF), // Azure blue
    Color(0xFF00BA7C), // Emerald green
    Color(0xFFFFCC00), // Bright yellow
)

internal data class LikeThumbTransform(
    val scale: Float,
    val rotationDeg: Float,
)

internal data class BurstRingState(
    val radiusFraction: Float,
    val strokeFraction: Float,
    val alpha: Float,
)

internal data class BurstParticleState(
    val distanceFraction: Float,
    val radiusFraction: Float,
    val alpha: Float,
)

private fun easeOutCubic(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    val inv = 1f - c
    return 1f - inv * inv * inv
}

private fun lerp(start: Float, end: Float, fraction: Float): Float =
    start + (end - start) * fraction

internal fun evaluateLikeThumbTransform(progress: Float): LikeThumbTransform {
    val p = progress.coerceIn(0f, 1f)
    return when {
        p <= 0f || p >= 1f -> LikeThumbTransform(scale = 1f, rotationDeg = 0f)
        p < 0.14f -> {
            val t = easeOutCubic(p / 0.14f)
            LikeThumbTransform(
                scale = lerp(1f, 0.72f, t),
                rotationDeg = 0f,
            )
        }
        p < 0.42f -> {
            val t = easeOutCubic((p - 0.14f) / 0.28f)
            LikeThumbTransform(
                scale = lerp(0.72f, 1.32f, t),
                rotationDeg = lerp(0f, -12f, t),
            )
        }
        p < 0.68f -> {
            val t = easeOutCubic((p - 0.42f) / 0.26f)
            LikeThumbTransform(
                scale = lerp(1.32f, 0.94f, t),
                rotationDeg = lerp(-12f, 2f, t),
            )
        }
        else -> {
            val t = easeOutCubic((p - 0.68f) / 0.32f)
            LikeThumbTransform(
                scale = lerp(0.94f, 1f, t),
                rotationDeg = lerp(2f, 0f, t),
            )
        }
    }
}

internal fun evaluateLikeBurstRing(progress: Float): BurstRingState {
    val p = progress.coerceIn(0f, 1f)
    if (p <= 0f || p >= 0.48f) {
        return BurstRingState(radiusFraction = if (p <= 0f) 0f else 1f, strokeFraction = 0f, alpha = 0f)
    }
    val t = easeOutCubic(p / 0.48f)
    return BurstRingState(
        radiusFraction = t,
        strokeFraction = (1f - t).coerceIn(0f, 1f),
        alpha = (1f - t * t).coerceIn(0f, 1f),
    )
}

internal fun evaluateLikeBurstParticle(progress: Float): BurstParticleState {
    val p = progress.coerceIn(0f, 1f)
    if (p < 0.18f || p >= 1f) {
        return BurstParticleState(distanceFraction = if (p < 0.18f) 0f else 1f, radiusFraction = 0f, alpha = 0f)
    }
    val t = (p - 0.18f) / 0.82f
    val eased = easeOutCubic(t)
    val radius = when {
        t < 0.2f -> lerp(0.55f, 1f, t / 0.2f)
        else -> lerp(1f, 0f, ((t - 0.2f) / 0.8f).coerceIn(0f, 1f))
    }
    val alpha = when {
        t < 0.15f -> lerp(0f, 1f, t / 0.15f)
        t < 0.55f -> 1f
        else -> lerp(1f, 0f, ((t - 0.55f) / 0.45f).coerceIn(0f, 1f))
    }
    return BurstParticleState(
        distanceFraction = eased,
        radiusFraction = radius.coerceIn(0f, 1f),
        alpha = alpha.coerceIn(0f, 1f),
    )
}

internal fun evaluateRepostSpinDegrees(progress: Float): Float {
    val p = progress.coerceIn(0f, 1f)
    if (p <= 0f || p >= 1f) return 0f
    return easeOutCubic(p) * 180f
}

internal fun evaluateRepostScale(progress: Float): Float {
    val p = progress.coerceIn(0f, 1f)
    return when {
        p <= 0f || p >= 1f -> 1f
        p < 0.18f -> lerp(1f, 0.80f, easeOutCubic(p / 0.18f))
        p < 0.52f -> lerp(0.80f, 1.24f, easeOutCubic((p - 0.18f) / 0.34f))
        else -> lerp(1.24f, 1f, easeOutCubic((p - 0.52f) / 0.48f))
    }
}

/**
 * Vertically rolling counter mimicking X web engagement numbers.
 * Keyed strictly by [itemKey] so `LazyColumn` recycling never replays count transitions.
 */
@Composable
fun RollingActionCountText(
    count: Int,
    fallbackLabel: String?,
    itemKey: Any,
    color: Color,
    formatter: (Int) -> String,
    textStyle: TextStyle? = null,
    modifier: Modifier = Modifier,
) {
    val resolvedStyle = (textStyle ?: MaterialTheme.typography.labelMedium.copy(
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Medium,
    )).copy(fontFeatureSettings = "tnum")
    key(itemKey) {
        AnimatedContent(
            targetState = count,
            transitionSpec = {
                val increasing = targetState > initialState
                val enter = slideInVertically(
                    animationSpec = tween(210, easing = FolioEaseOut),
                ) { height -> if (increasing) height else -height } +
                    fadeIn(tween(150, easing = FolioEaseOut))
                val exit = slideOutVertically(
                    animationSpec = tween(210, easing = FolioEaseOut),
                ) { height -> if (increasing) -height else height } +
                    fadeOut(tween(120, easing = FolioEaseOut))
                enter togetherWith exit
            },
            label = "rollingActionCount",
            modifier = modifier,
        ) { value ->
            val label = if (value > 0) formatter(value) else fallbackLabel
            if (label != null) {
                Text(
                    text = label,
                    style = resolvedStyle,
                    color = color,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * X-web-inspired Like button with burst ring, 7 pairs (14) of colored confetti particles,
 * elastic icon pop with subtle tilt (`-12° -> 2° -> 0°`), soft red press halo, and rolling count.
 * Defaults preserve Folio's Home feed thumb icon & brand red; comments pass heart icons & `burstScale = 0.82f`.
 */
@Composable
fun XLikeActionCounter(
    liked: Boolean,
    count: Int,
    itemKey: Any,
    formatter: (Int) -> String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    activeIcon: ImageVector = Icons.Rounded.ThumbUp,
    inactiveIcon: ImageVector = Icons.Outlined.ThumbUp,
    iconSize: Dp = 18.dp,
    burstScale: Float = 1f,
    fallbackLabel: String? = "赞",
    contentDescription: String = "赞",
    textStyle: TextStyle? = null,
    modifier: Modifier = Modifier,
) {
    val tokens = FolioDesign.tokens
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val tint by animateColorAsState(
        targetValue = if (liked) tokens.semanticRed else tokens.inkSecondary,
        animationSpec = FolioMotion.colorSpec(),
        label = "xLikeTint",
    )
    val haloAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.14f else 0f,
        animationSpec = tween(110, easing = FolioEaseOut),
        label = "xLikeHaloAlpha",
    )

    val burstProgress = remember(itemKey) { Animatable(0f) }
    val unlikeScale = remember(itemKey) { Animatable(1f) }
    var prevLiked by remember(itemKey) { mutableStateOf(liked) }

    LaunchedEffect(itemKey, liked) {
        val justLiked = liked && !prevLiked
        val justUnliked = !liked && prevLiked
        prevLiked = liked
        if (justLiked) {
            unlikeScale.snapTo(1f)
            burstProgress.snapTo(0f)
            burstProgress.animateTo(1f, tween(durationMillis = 560, easing = LinearEasing))
            burstProgress.snapTo(0f)
        } else if (justUnliked) {
            burstProgress.snapTo(0f)
            unlikeScale.snapTo(1f)
            unlikeScale.animateTo(0.86f, tween(durationMillis = 80, easing = FolioEaseOut))
            unlikeScale.animateTo(1f, FolioMotion.microSpring())
        }
    }

    val ringColor = tokens.semanticRed
    val hasLabelSpace = count > 0 || fallbackLabel != null

    Row(
        modifier = modifier
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick,
                        onLongClick = onLongClick,
                    )
                } else {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick,
                    )
                },
            )
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (hasLabelSpace) 5.dp else 0.dp),
    ) {
        Box(
            modifier = Modifier
                .size(iconSize)
                .drawBehind {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    if (haloAlpha > 0.001f) {
                        drawCircle(
                            color = ringColor.copy(alpha = haloAlpha),
                            radius = 15.dp.toPx() * burstScale,
                            center = c,
                        )
                    }

                    val p = burstProgress.value
                    if (p > 0.001f && p < 1f) {
                        val ring = evaluateLikeBurstRing(p)
                        if (ring.alpha > 0.001f) {
                            val radius = ring.radiusFraction * 17.dp.toPx() * burstScale
                            val strokeW = (ring.strokeFraction * 3.2.dp.toPx() * burstScale).coerceAtLeast(0.5f)
                            drawCircle(
                                color = ringColor.copy(alpha = ring.alpha * 0.85f),
                                radius = radius,
                                center = c,
                                style = Stroke(width = strokeW),
                            )
                        }

                        val particle = evaluateLikeBurstParticle(p)
                        if (particle.alpha > 0.001f && particle.radiusFraction > 0.01f) {
                            val pairCount = XLikeParticleColors.size
                            val stepRad = (2.0 * PI) / pairCount
                            val startAngle = -PI / 2.0
                            val primaryDist = lerp(10.dp.toPx(), 26.dp.toPx(), particle.distanceFraction) * burstScale
                            val secondaryDist = lerp(8.dp.toPx(), 22.dp.toPx(), particle.distanceFraction) * burstScale
                            val primaryR = 2.6.dp.toPx() * particle.radiusFraction * burstScale
                            val secondaryR = 1.7.dp.toPx() * particle.radiusFraction * burstScale
                            val secondaryOffsetRad = Math.toRadians(15.0)

                            for (i in 0 until pairCount) {
                                val baseColor = XLikeParticleColors[i].copy(alpha = particle.alpha)
                                val altColor = XLikeParticleColors[(i + 2) % pairCount].copy(alpha = particle.alpha * 0.9f)
                                val angle1 = startAngle + i * stepRad
                                val angle2 = angle1 + secondaryOffsetRad

                                drawCircle(
                                    color = baseColor,
                                    radius = primaryR,
                                    center = Offset(
                                        c.x + cos(angle1).toFloat() * primaryDist,
                                        c.y + sin(angle1).toFloat() * primaryDist,
                                    ),
                                )
                                drawCircle(
                                    color = altColor,
                                    radius = secondaryR,
                                    center = Offset(
                                        c.x + cos(angle2).toFloat() * secondaryDist,
                                        c.y + sin(angle2).toFloat() * secondaryDist,
                                    ),
                                )
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (liked) activeIcon else inactiveIcon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier
                    .size(iconSize)
                    .graphicsLayer {
                        val p = burstProgress.value
                        if (p > 0.001f && p < 1f) {
                            val tf = evaluateLikeThumbTransform(p)
                            scaleX = tf.scale
                            scaleY = tf.scale
                            rotationZ = tf.rotationDeg
                        } else {
                            scaleX = unlikeScale.value
                            scaleY = unlikeScale.value
                            rotationZ = 0f
                        }
                    },
            )
        }

        RollingActionCountText(
            count = count,
            fallbackLabel = fallbackLabel,
            itemKey = itemKey,
            color = tint,
            formatter = formatter,
            textStyle = textStyle,
        )
    }
}

/**
 * Direct-tap fast repost button with X emerald green (`#00BA7C`) ripple burst,
 * 360° smooth spin, elastic bounce, and soft green press halo.
 */
@Composable
fun XFastRepostActionCounter(
    reposted: Boolean,
    itemKey: Any,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = FolioDesign.tokens
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    var animEpoch by remember(itemKey) { mutableIntStateOf(0) }

    val tint by animateColorAsState(
        targetValue = if (reposted) XRepostGreen else tokens.inkSecondary,
        animationSpec = FolioMotion.colorSpec(),
        label = "xFastRepostTint",
    )
    val haloAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.14f else 0f,
        animationSpec = tween(110, easing = FolioEaseOut),
        label = "xFastRepostHaloAlpha",
    )

    val rippleProgress = remember(itemKey) { Animatable(0f) }
    LaunchedEffect(itemKey, animEpoch) {
        if (animEpoch > 0) {
            rippleProgress.snapTo(0f)
            rippleProgress.animateTo(1f, tween(durationMillis = 420, easing = LinearEasing))
            rippleProgress.snapTo(0f)
        }
    }

    Row(
        modifier = modifier
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    animEpoch += 1
                    onClick()
                },
            )
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .drawBehind {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    if (haloAlpha > 0.001f) {
                        drawCircle(
                            color = XRepostGreen.copy(alpha = haloAlpha),
                            radius = 15.dp.toPx(),
                            center = c,
                        )
                    }
                    val p = rippleProgress.value
                    if (p > 0.001f && p < 1f) {
                        val eased = easeOutCubic(p)
                        val alpha = (1f - eased).coerceIn(0f, 1f)
                        drawCircle(
                            color = XRepostGreen.copy(alpha = alpha * 0.22f),
                            radius = lerp(8.dp.toPx(), 18.dp.toPx(), eased),
                            center = c,
                        )
                        drawCircle(
                            color = XRepostGreen.copy(alpha = alpha * 0.72f),
                            radius = lerp(7.dp.toPx(), 19.dp.toPx(), eased),
                            center = c,
                            style = Stroke(width = lerp(2.6.dp.toPx(), 0.5f, eased)),
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Bolt,
                contentDescription = "快转",
                tint = tint,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer {
                        val p = rippleProgress.value
                        if (p > 0.001f && p < 1f) {
                            rotationZ = easeOutCubic(p) * 360f
                            val sc = evaluateRepostScale(p)
                            scaleX = sc
                            scaleY = sc
                        } else {
                            rotationZ = 0f
                            scaleX = 1f
                            scaleY = 1f
                        }
                    },
            )
        }

        Text(
            text = "快转",
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = tint,
            maxLines = 1,
        )
    }
}

/**
 * Repost counter button opening the repost screen directly on tap, while displaying
 * X emerald green (`#00BA7C`) highlight, 180° spin + expanding ripple ring on activation,
 * and a rolling count isolated per [itemKey].
 */
@Composable
fun XRepostActionCounter(
    reposted: Boolean,
    count: Int,
    itemKey: Any,
    onEditRepost: () -> Unit,
    formatter: (Int) -> String,
    modifier: Modifier = Modifier,
) {
    val tokens = FolioDesign.tokens
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val tint by animateColorAsState(
        targetValue = if (reposted) XRepostGreen else tokens.inkSecondary,
        animationSpec = FolioMotion.colorSpec(),
        label = "xRepostTint",
    )
    val haloAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.14f else 0f,
        animationSpec = tween(110, easing = FolioEaseOut),
        label = "xRepostHaloAlpha",
    )

    val repostProgress = remember(itemKey) { Animatable(0f) }
    var prevReposted by remember(itemKey) { mutableStateOf(reposted) }

    LaunchedEffect(itemKey, reposted) {
        val justReposted = reposted && !prevReposted
        prevReposted = reposted
        if (justReposted) {
            repostProgress.snapTo(0f)
            repostProgress.animateTo(1f, tween(durationMillis = 420, easing = LinearEasing))
            repostProgress.snapTo(0f)
        }
    }

    Row(
        modifier = modifier
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onEditRepost,
            )
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .drawBehind {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    if (haloAlpha > 0.001f) {
                        drawCircle(
                            color = XRepostGreen.copy(alpha = haloAlpha),
                            radius = 15.dp.toPx(),
                            center = c,
                        )
                    }
                    val p = repostProgress.value
                    if (p > 0.001f && p < 1f) {
                        val eased = easeOutCubic(p)
                        val alpha = (1f - eased).coerceIn(0f, 1f)
                        drawCircle(
                            color = XRepostGreen.copy(alpha = alpha * 0.22f),
                            radius = lerp(8.dp.toPx(), 18.dp.toPx(), eased),
                            center = c,
                        )
                        drawCircle(
                            color = XRepostGreen.copy(alpha = alpha * 0.72f),
                            radius = lerp(7.dp.toPx(), 19.dp.toPx(), eased),
                            center = c,
                            style = Stroke(width = lerp(2.6.dp.toPx(), 0.5f, eased)),
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Repeat,
                contentDescription = "转发",
                tint = tint,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer {
                        val p = repostProgress.value
                        if (p > 0.001f && p < 1f) {
                            rotationZ = evaluateRepostSpinDegrees(p)
                            val sc = evaluateRepostScale(p)
                            scaleX = sc
                            scaleY = sc
                        } else {
                            rotationZ = 0f
                            scaleX = 1f
                            scaleY = 1f
                        }
                    },
            )
        }

        RollingActionCountText(
            count = count,
            fallbackLabel = "转发",
            itemKey = itemKey,
            color = tint,
            formatter = formatter,
        )
    }
}
