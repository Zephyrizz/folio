package com.folio.feature.timeline.detail

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.folio.core.network.WeiboEmojiRegistry
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioEaseOut
import com.folio.core.ui.FolioFrostedCapsuleBackdrop
import com.folio.core.ui.FolioHairlineDivider
import com.folio.core.ui.FolioMotion
import com.folio.core.ui.FolioPagedEmojiPicker
import com.folio.core.ui.XLikeActionCounter
import com.folio.core.ui.folioFrostedSurfaceShadow
import com.folio.core.ui.rememberFolioHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Computes the exact bottom lift (in px) applied underneath the floating comment/repost capsule:
 * - When [imeAlreadyLiftedByHost] is `false` (normal fullscreen screen), tracks `WindowInsets.ime` 1:1
 *   and holds the recorded keyboard height seamlessly while switching between keyboard and emoji picker.
 * - When [imeAlreadyLiftedByHost] is `true` (inside a `ModalBottomSheet` whose Dialog window is already
 *   resized above the IME), subtracts `imeBottomPx` so the capsule is never double-lifted.
 */
internal fun computeCommentCapsuleBottomDockPx(
    expanded: Boolean,
    showEmojiPanel: Boolean,
    holdEmojiSlotUntilImeRises: Boolean,
    imeBottomPx: Int,
    navBarBottomPx: Int,
    lastKnownImeHeightPx: Int,
    minEmojiPanelHeightPx: Int,
    imeAlreadyLiftedByHost: Boolean = false,
): Int {
    if (imeAlreadyLiftedByHost) {
        if (expanded && (showEmojiPanel || holdEmojiSlotUntilImeRises)) {
            val targetSlot = maxOf(lastKnownImeHeightPx, minEmojiPanelHeightPx)
            return (targetSlot - imeBottomPx).coerceAtLeast(0)
        }
        return (navBarBottomPx - imeBottomPx).coerceAtLeast(0)
    }
    if (!expanded) return navBarBottomPx
    if (showEmojiPanel || holdEmojiSlotUntilImeRises) {
        return maxOf(imeBottomPx, maxOf(lastKnownImeHeightPx, minEmojiPanelHeightPx))
    }
    return maxOf(imeBottomPx, navBarBottomPx)
}

internal fun shouldHideKeyboardOnCapsuleCollapse(
    wasExpanded: Boolean,
    isExpanded: Boolean,
): Boolean = wasExpanded && !isExpanded

/**
 * Formats the single-line collapsed capsule text and whether it represents a preserved draft.
 */
internal fun formatCollapsedCapsulePreview(
    draftText: String,
    replyTargetName: String?,
    defaultPlaceholder: String,
): Pair<String, Boolean> {
    if (draftText.isNotBlank()) {
        val singleLine = draftText.replace('\n', ' ').trim()
        return "[草稿] $singleLine" to true
    }
    val cleanTarget = replyTargetName?.trim()?.takeIf { it.isNotEmpty() }
    if (cleanTarget != null) {
        return "回复 @$cleanTarget…" to false
    }
    return defaultPlaceholder to false
}

/**
 * Floating frosted-glass capsule supporting comment, reply, and repost modes.
 * Reads `WindowInsets.ime` exclusively in `snapshotFlow` and `Modifier.layout` so
 * 120Hz soft-keyboard animations run with zero recompositions of the capsule subtree.
 */
@Composable
fun FolioCommentCapsuleOverlay(
    expanded: Boolean,
    text: String,
    onTextChange: (String) -> Unit,
    alsoToggleLabel: String = "同时转发",
    alsoChecked: Boolean,
    onAlsoCheckedChange: (Boolean) -> Unit,
    quotePrefix: String? = null,
    quoteBody: String? = null,
    quoteIsRepost: Boolean = false,
    canClearQuote: Boolean = false,
    onClearQuote: () -> Unit = {},
    collapsedTextOverride: String? = null,
    collapsedIsDraftOverride: Boolean? = null,
    collapsedPlaceholder: String,
    expandedPlaceholder: String,
    currentAccountAvatarUrl: String?,
    currentAccountName: String?,
    allowEmptySubmit: Boolean = false,
    submitLabel: String,
    isSubmitting: Boolean,
    focusTriggerKey: Any? = null,
    backdropLayer: GraphicsLayer?,
    stageRootOffsetProvider: () -> Offset,
    showCollapsedActions: Boolean,
    isLiked: Boolean = false,
    likeBounceKey: Any? = Unit,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
    onOpenFullComposer: () -> Unit,
    onRepostClick: () -> Unit = {},
    onFastRepostClick: () -> Unit = {},
    onLikeClick: () -> Unit = {},
    onLikeLongClick: (() -> Unit)? = null,
    enableBackHandler: Boolean = true,
    imeAlreadyLiftedByHost: Boolean = false,
    fillParentHeight: Boolean = true,
    showScrim: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val density = LocalDensity.current
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val emojiEntries = remember { WeiboEmojiRegistry.flattenedEntries() }

    val imeInsets = WindowInsets.ime
    val navBarInsets = WindowInsets.navigationBars
    val minEmojiPanelHeightPx = remember(density) { with(density) { 260.dp.roundToPx() } }
    val imeDetectThresholdPx = remember(density) { with(density) { 100.dp.roundToPx() } }
    val imeOpenSeenThresholdPx = remember(density) { with(density) { 80.dp.roundToPx() } }
    val releaseSnapTolerancePx = remember(density) { with(density) { 20.dp.roundToPx() } }

    var lastKnownImeHeightPx by remember { mutableIntStateOf(minEmojiPanelHeightPx) }
    var showEmojiPanel by remember { mutableStateOf(false) }
    var holdEmojiSlotUntilImeRises by remember { mutableStateOf(false) }
    var capsuleRootOffset by remember { mutableStateOf(Offset.Zero) }

    val currentExpanded by rememberUpdatedState(expanded)
    val currentShowEmojiPanel by rememberUpdatedState(showEmojiPanel)
    val currentHoldEmojiSlot by rememberUpdatedState(holdEmojiSlotUntilImeRises)
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    // Observe IME changes off the composition path (no per-frame recomposition of capsule UI)
    LaunchedEffect(imeInsets, navBarInsets, density) {
        var prevImePx = imeInsets.getBottom(density)
        var peakImePx = prevImePx
        var hasSeenImeOpen = false
        snapshotFlow { imeInsets.getBottom(density) to navBarInsets.getBottom(density) }
            .distinctUntilChanged()
            .collect { (imePx, navPx) ->
                if (!currentExpanded) {
                    hasSeenImeOpen = false
                    peakImePx = 0
                }
                if (imePx > navPx + imeDetectThresholdPx && imePx >= prevImePx) {
                    lastKnownImeHeightPx = imePx
                }
                val emojiSlotPx = maxOf(lastKnownImeHeightPx, minEmojiPanelHeightPx)
                if (currentHoldEmojiSlot && imePx >= emojiSlotPx - releaseSnapTolerancePx) {
                    holdEmojiSlotUntilImeRises = false
                }
                if (currentExpanded && !currentShowEmojiPanel && !currentHoldEmojiSlot) {
                    if (imePx > navPx + imeOpenSeenThresholdPx) {
                        hasSeenImeOpen = true
                        if (imePx > peakImePx) peakImePx = imePx
                    }
                    if (
                        hasSeenImeOpen &&
                        imePx < prevImePx &&
                        (imePx <= navPx || (peakImePx > navPx + imeOpenSeenThresholdPx && imePx < (peakImePx * 0.78f).toInt()))
                    ) {
                        hasSeenImeOpen = false
                        peakImePx = 0
                        focusManager.clearFocus(force = true)
                        currentOnDismiss()
                    }
                } else {
                    hasSeenImeOpen = false
                    peakImePx = 0
                }
                prevImePx = imePx
            }
    }

    var wasExpanded by remember { mutableStateOf(expanded) }
    LaunchedEffect(expanded) {
        if (!expanded) {
            showEmojiPanel = false
            holdEmojiSlotUntilImeRises = false
            if (shouldHideKeyboardOnCapsuleCollapse(wasExpanded = wasExpanded, isExpanded = expanded)) {
                focusManager.clearFocus(force = true)
                keyboardController?.hide()
            }
        }
        wasExpanded = expanded
    }

    DisposableEffect(Unit) {
        onDispose {
            if (currentExpanded) {
                runCatching { focusManager.clearFocus(force = true) }
                keyboardController?.hide()
            }
        }
    }

    LaunchedEffect(holdEmojiSlotUntilImeRises) {
        if (holdEmojiSlotUntilImeRises) {
            delay(350L)
            holdEmojiSlotUntilImeRises = false
        }
    }

    val collapseAndClear: () -> Unit = {
        showEmojiPanel = false
        holdEmojiSlotUntilImeRises = false
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        currentOnDismiss()
    }

    LaunchedEffect(expanded, focusTriggerKey) {
        if (expanded && !showEmojiPanel) {
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    BackHandler(enabled = enableBackHandler && (expanded || showEmojiPanel)) {
        collapseAndClear()
    }

    val showEmojiSlotSurface = expanded && (showEmojiPanel || holdEmojiSlotUntilImeRises)

    // Asymmetric motion: smooth spring on expand, crisp fast 95-100ms collapse on dismiss
    val cornerRadius by animateDpAsState(
        targetValue = if (expanded) 22.dp else 27.dp,
        animationSpec = if (expanded) FolioMotion.pagerDpSpring() else tween(100, easing = FolioEaseOut),
        label = "commentCapsuleCorner",
    )
    val horizontalPadding by animateDpAsState(
        targetValue = if (expanded) 12.dp else 16.dp,
        animationSpec = if (expanded) FolioMotion.chromeSpring() else tween(100, easing = FolioEaseOut),
        label = "commentCapsuleHPadding",
    )
    val bottomGap by animateDpAsState(
        targetValue = if (expanded) 8.dp else 12.dp,
        animationSpec = if (expanded) FolioMotion.chromeSpring() else tween(100, easing = FolioEaseOut),
        label = "commentCapsuleBottomGap",
    )

    val (defaultCollapsedText, defaultIsDraft) = remember(text, collapsedPlaceholder) {
        formatCollapsedCapsulePreview(
            draftText = text,
            replyTargetName = null,
            defaultPlaceholder = collapsedPlaceholder,
        )
    }
    val collapsedText = collapsedTextOverride ?: defaultCollapsedText
    val isDraftPreview = collapsedIsDraftOverride ?: defaultIsDraft

    val hasQuote = !quotePrefix.isNullOrBlank() || !quoteBody.isNullOrBlank()
    val canSubmit = !isSubmitting && (allowEmptySubmit || text.isNotBlank())

    val switchToKeyboard: () -> Unit = {
        holdEmojiSlotUntilImeRises = true
        showEmojiPanel = false
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    val openExpandedWithKeyboard: () -> Unit = {
        haptics.tick()
        showEmojiPanel = false
        holdEmojiSlotUntilImeRises = false
        onExpand()
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    val openRepostWithKeyboard: () -> Unit = {
        haptics.tick()
        showEmojiPanel = false
        holdEmojiSlotUntilImeRises = false
        onRepostClick()
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    Box(
        modifier = modifier
            .then(if (fillParentHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth()),
    ) {
        // Semi-transparent scrim outside expanded capsule
        if (showScrim) {
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(FolioMotion.fadeFastSpec()),
                exit = fadeOut(tween(80, easing = FolioEaseOut)),
                modifier = Modifier.matchParentSize(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(tokens.scrim.copy(alpha = 0.35f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = collapseAndClear,
                        ),
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        ) {
            // Single persistent frosted capsule morphing smoothly between collapsed and expanded states
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding)
                    .padding(bottom = bottomGap)
                    .onGloballyPositioned { coords -> capsuleRootOffset = coords.positionInRoot() }
                    .folioFrostedSurfaceShadow(cornerRadius = cornerRadius)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            if (!expanded) {
                                openExpandedWithKeyboard()
                            }
                        },
                    ),
            ) {
                FolioFrostedCapsuleBackdrop(
                    backdropLayer = backdropLayer,
                    backdropOffsetProvider = { capsuleRootOffset - stageRootOffsetProvider() },
                    cornerRadius = cornerRadius,
                    modifier = Modifier.matchParentSize(),
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 12.dp,
                            end = if (expanded) 12.dp else if (showCollapsedActions) 6.dp else 12.dp,
                            top = if (expanded) 10.dp else 8.dp,
                            bottom = 8.dp,
                        ),
                ) {
                    // 1. Optional reply / repost quote inside the top of the expanded capsule
                    AnimatedVisibility(
                        visible = expanded && hasQuote,
                        enter = expandVertically(FolioMotion.chromeIntSizeSpring()) +
                            fadeIn(FolioMotion.fadeFastSpec()),
                        exit = shrinkVertically(tween(95, easing = FolioEaseOut)) +
                            fadeOut(tween(65, easing = FolioEaseOut)),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (quoteIsRepost) {
                                    Icon(
                                        imageVector = Icons.Outlined.Repeat,
                                        contentDescription = null,
                                        tint = tokens.searchBlue,
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(14.dp),
                                    )
                                }
                                Text(
                                    text = buildAnnotatedString {
                                        if (!quotePrefix.isNullOrBlank()) {
                                            pushStyle(
                                                SpanStyle(
                                                    color = tokens.searchBlue,
                                                    fontWeight = FontWeight.Medium,
                                                ),
                                            )
                                            append(quotePrefix)
                                            pop()
                                        }
                                        if (!quoteBody.isNullOrBlank()) {
                                            append(quoteBody)
                                        }
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.inkSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (canClearQuote) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                haptics.tick()
                                                onClearQuote()
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "取消引用对象",
                                            tint = tokens.inkSecondary,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                }
                            }
                            FolioHairlineDivider(modifier = Modifier.padding(bottom = 8.dp))
                        }
                    }

                    // 2. Persistent avatar + input row (BasicTextField stays attached at all times)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = if (expanded) Alignment.Top else Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = if (expanded) 1.dp else 0.dp)
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(tokens.surface)
                                .border(0.75.dp, tokens.hairline, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!currentAccountAvatarUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = currentAccountAvatarUrl,
                                    contentDescription = currentAccountName ?: "当前账号头像",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(
                                    text = currentAccountName?.take(1)?.ifBlank { "我" } ?: "我",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.inkPrimary,
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = if (expanded) 4.dp else 0.dp),
                            contentAlignment = if (expanded) Alignment.TopStart else Alignment.CenterStart,
                        ) {
                            if (expanded && text.isEmpty()) {
                                Text(
                                    text = expandedPlaceholder,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 15.sp,
                                        lineHeight = 22.sp,
                                    ),
                                    color = tokens.inkSecondary.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            BasicTextField(
                                value = text,
                                onValueChange = onTextChange,
                                singleLine = !expanded,
                                minLines = if (expanded) 2 else 1,
                                maxLines = if (expanded) 6 else 1,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 15.sp,
                                    lineHeight = 22.sp,
                                    color = tokens.inkPrimary,
                                ),
                                cursorBrush = SolidColor(tokens.accent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .alpha(if (expanded) 1f else 0f)
                                    .focusRequester(focusRequester)
                                    .onFocusChanged { focusState ->
                                        if (focusState.isFocused && expanded && showEmojiPanel) {
                                            holdEmojiSlotUntilImeRises = true
                                            showEmojiPanel = false
                                            keyboardController?.show()
                                        }
                                    }
                                    .then(
                                        if (expanded && showEmojiPanel) {
                                            Modifier.pointerInput(Unit) {
                                                awaitEachGesture {
                                                    awaitFirstDown(requireUnconsumed = false)
                                                    switchToKeyboard()
                                                }
                                            }
                                        } else {
                                            Modifier
                                        },
                                    ),
                            )

                            if (!expanded) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = openExpandedWithKeyboard,
                                        ),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    Text(
                                        text = collapsedText,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                        color = if (isDraftPreview) tokens.inkPrimary else tokens.inkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        if (showCollapsedActions) {
                            AnimatedVisibility(
                                visible = !expanded,
                                enter = fadeIn(FolioMotion.fadeFastSpec()),
                                exit = fadeOut(tween(65, easing = FolioEaseOut)),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .combinedClickable(
                                                onClick = openRepostWithKeyboard,
                                                onLongClick = {
                                                    haptics.confirm()
                                                    onFastRepostClick()
                                                },
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Repeat,
                                            contentDescription = "转发（长按快转）",
                                            tint = tokens.inkSecondary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }

                                    // Intentionally unclipped so X-style burst confetti particles render outside the button.
                                    Box(
                                        modifier = Modifier.size(38.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        XLikeActionCounter(
                                            liked = isLiked,
                                            count = 0,
                                            itemKey = likeBounceKey ?: "capsule_like",
                                            formatter = { "" },
                                            onClick = onLikeClick,
                                            onLongClick = onLikeLongClick,
                                            iconSize = 19.dp,
                                            burstScale = 0.92f,
                                            fallbackLabel = null,
                                            contentDescription = "点赞",
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 3. Expanded bottom toolbar: Emoji, Image, @, Also-toggle + Submit pill
                    AnimatedVisibility(
                        visible = expanded,
                        enter = expandVertically(FolioMotion.chromeIntSizeSpring()) +
                            fadeIn(FolioMotion.fadeFastSpec()),
                        exit = shrinkVertically(tween(95, easing = FolioEaseOut)) +
                            fadeOut(tween(65, easing = FolioEaseOut)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                IconButton(
                                    onClick = {
                                        haptics.tick()
                                        if (!showEmojiPanel) {
                                            showEmojiPanel = true
                                            holdEmojiSlotUntilImeRises = false
                                            keyboardController?.hide()
                                        } else {
                                            switchToKeyboard()
                                        }
                                    },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        imageVector = if (showEmojiPanel) {
                                            Icons.Rounded.Keyboard
                                        } else {
                                            Icons.Rounded.EmojiEmotions
                                        },
                                        contentDescription = if (showEmojiPanel) "切换键盘" else "表情",
                                        tint = if (showEmojiPanel) tokens.accent else tokens.inkPrimary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        haptics.tick()
                                        collapseAndClear()
                                        onOpenFullComposer()
                                    },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoLibrary,
                                        contentDescription = "带图 / 高级编辑",
                                        tint = tokens.inkPrimary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        haptics.tick()
                                        onTextChange("$text@")
                                        switchToKeyboard()
                                    },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AlternateEmail,
                                        contentDescription = "提及用户",
                                        tint = tokens.inkPrimary,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .height(28.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (tokens.isDark) Color(0x20FFFFFF) else tokens.surface.copy(alpha = 0.72f),
                                        )
                                        .border(
                                            width = 0.75.dp,
                                            color = if (alsoChecked) tokens.accent.copy(alpha = 0.45f) else tokens.hairline,
                                            shape = CircleShape,
                                        )
                                        .clickable {
                                            haptics.tick()
                                            onAlsoCheckedChange(!alsoChecked)
                                        }
                                        .padding(horizontal = 10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(if (alsoChecked) tokens.accent else Color.Transparent)
                                            .border(
                                                width = 1.4.dp,
                                                color = if (alsoChecked) tokens.accent else tokens.hairlineStrong,
                                                shape = CircleShape,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (alsoChecked) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(10.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = alsoToggleLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (alsoChecked) tokens.inkPrimary else tokens.inkSecondary,
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .height(32.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            canSubmit -> tokens.accent
                                            tokens.isDark -> Color(0x20FFFFFF)
                                            else -> tokens.surface.copy(alpha = 0.72f)
                                        },
                                    )
                                    .clickable(enabled = canSubmit) {
                                        haptics.confirm()
                                        onSubmit()
                                    }
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = submitLabel,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (canSubmit) Color.White else tokens.inkSecondary.copy(alpha = 0.55f),
                                )
                            }
                        }
                    }
                }
            }

            // Layout-phase IME lift spacer (0 recompositions per IME frame) / seamless emoji picker dock
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val imePx = imeInsets.getBottom(this)
                        val navPx = navBarInsets.getBottom(this)
                        val dockPx = computeCommentCapsuleBottomDockPx(
                            expanded = expanded,
                            showEmojiPanel = showEmojiPanel,
                            holdEmojiSlotUntilImeRises = holdEmojiSlotUntilImeRises,
                            imeBottomPx = imePx,
                            navBarBottomPx = navPx,
                            lastKnownImeHeightPx = lastKnownImeHeightPx,
                            minEmojiPanelHeightPx = minEmojiPanelHeightPx,
                            imeAlreadyLiftedByHost = imeAlreadyLiftedByHost,
                        ).coerceIn(0, constraints.maxHeight)
                        val placeable = measurable.measure(
                            constraints.copy(minHeight = dockPx, maxHeight = dockPx),
                        )
                        layout(constraints.maxWidth, dockPx) {
                            placeable.placeRelative(0, 0)
                        }
                    }
                    .then(
                        if (showEmojiSlotSurface) {
                            Modifier
                                .background(tokens.canvas)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {},
                                )
                        } else {
                            Modifier
                        },
                    ),
            ) {
                if (showEmojiSlotSurface) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding(),
                    ) {
                        FolioHairlineDivider()
                        FolioPagedEmojiPicker(
                            entries = emojiEntries,
                            onEmojiClick = { phrase -> onTextChange(text + phrase) },
                        )
                    }
                }
            }
        }
    }
}
