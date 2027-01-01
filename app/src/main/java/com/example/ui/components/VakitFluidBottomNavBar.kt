package com.example.ui.components

import android.view.HapticFeedbackConstants
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.ui.theme.LocalAnimationLevel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

data class FluidNavItem(
    val route: String,
    val label: String,
    @DrawableRes val iconRes: Int
)

/**
 * 60fps floating fluid bottom navigation dock inspired by Claude iOS / 60fps.design
 * `claude-bottom-nav-title-long-press-drag-animation`:
 *
 * - **Quick Tap**: Spring-driven liquid capsule glides smoothly to the target tab with subtle
 *   velocity stretch, icon pop, and crisp haptic tick.
 * - **Long-Press & Drag Scrubbing (1:1 Direct Manipulation)**:
 *   - Holding any tab (~170ms) or dragging horizontally immediately activates scrub mode.
 *   - The liquid capsule inflates & tracks the finger 1:1 with gentle rubber-band boundary dampening.
 *   - A floating magnified **Title Pill** springs above the finger showing the currently hovered
 *     tab's icon and title, cross-sliding vertically with tactile ticks on each tab boundary.
 *   - Lifting the finger snaps the capsule home with spring physics and navigates seamlessly.
 */
@Composable
fun VakitFluidBottomNavBar(
    items: List<FluidNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    val safeSelectedIndex = selectedIndex.coerceIn(0, items.lastIndex)
    val animLevel = LocalAnimationLevel.current
    val isLightweight = com.example.ui.theme.LocalLightweightMode.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val currentSelectedIndex by rememberUpdatedState(safeSelectedIndex)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentItems by rememberUpdatedState(items)

    val navAccent = vakitSuccessGreen()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    // Single source of truth for indicator position (0f .. items.lastIndex.toFloat())
    val indicatorAnim = remember { Animatable(safeSelectedIndex.toFloat()) }
    val scrubFractionState = remember { mutableFloatStateOf(safeSelectedIndex.toFloat()) }
    var isScrubbing by remember { mutableStateOf(false) }
    var hoveredIndex by remember { mutableIntStateOf(safeSelectedIndex) }
    var lastHoverDirection by remember { mutableIntStateOf(1) }
    var barWidthPx by remember { mutableFloatStateOf(0f) }

    // Keep indicator synced with external navigation changes (e.g. Back button or Reset)
    LaunchedEffect(safeSelectedIndex, animLevel) {
        if (!isScrubbing) {
            hoveredIndex = safeSelectedIndex
            if (!animLevel.allowsMotion) {
                indicatorAnim.snapTo(safeSelectedIndex.toFloat())
            } else if (!animLevel.allowsRichMotion) {
                indicatorAnim.animateTo(
                    targetValue = safeSelectedIndex.toFloat(),
                    animationSpec = tween(durationMillis = 150)
                )
            } else {
                indicatorAnim.animateTo(
                    targetValue = safeSelectedIndex.toFloat(),
                    animationSpec = spring(
                        dampingRatio = 0.74f,
                        stiffness = 440f
                    )
                )
            }
        }
    }

    val dockScaleState = animateFloatAsState(
        targetValue = if (isScrubbing && animLevel.allowsRichMotion) 1.022f else 1f,
        animationSpec = spring(
            dampingRatio = 0.68f,
            stiffness = 500f
        ),
        label = "fluid_nav_dock_scale"
    )

    val lensScaleXState = animateFloatAsState(
        targetValue = if (isScrubbing && animLevel.allowsMotion) 1.06f else 1f,
        animationSpec = spring(dampingRatio = 0.66f, stiffness = 520f),
        label = "fluid_nav_lens_scale_x"
    )
    val lensScaleYState = animateFloatAsState(
        targetValue = if (isScrubbing && animLevel.allowsMotion) 1.12f else 1f,
        animationSpec = spring(dampingRatio = 0.66f, stiffness = 520f),
        label = "fluid_nav_lens_scale_y"
    )

    // Floating magnified title callout progress (0f = tucked inside bar, 1f = floating above finger)
    val titleCalloutProgressState = animateFloatAsState(
        targetValue = if (isScrubbing && animLevel.allowsMotion) 1f else 0f,
        animationSpec = if (animLevel.allowsRichMotion) {
            spring(
                dampingRatio = 0.68f,
                stiffness = 480f
            )
        } else {
            tween(durationMillis = animLevel.duration(140, 80))
        },
        label = "fluid_nav_title_callout"
    )
    val showFloatingCallout by remember {
        derivedStateOf { titleCalloutProgressState.value > 0.02f }
    }

    val dockSurfaceColor = if (isDark) {
        Color(0xFF141817).copy(alpha = 0.96f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.97f)
    }
    val dockBorderColor = if (isDark) {
        if (isScrubbing) navAccent.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.10f)
    } else {
        if (isScrubbing) navAccent.copy(alpha = 0.36f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    }
    val animatedDockBorder by animateColorAsState(
        targetValue = dockBorderColor,
        animationSpec = tween(180),
        label = "fluid_nav_border"
    )

    val horizontalInsetPx = with(density) { 5.dp.toPx() }
    val dragThresholdPx = with(density) { 10.dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp)
            .padding(top = 6.dp, bottom = 10.dp)
            .testTag("vakit_fluid_bottom_nav"),
        contentAlignment = Alignment.BottomCenter
    ) {
        // 1. Main Floating Capsule Navigation Dock
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = dockSurfaceColor,
            border = BorderStroke(1.dp, animatedDockBorder),
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .graphicsLayer {
                    val ds = dockScaleState.value
                    scaleX = ds
                    scaleY = ds
                }
                .shadow(
                    elevation = when {
                        isLightweight -> 2.dp
                        isScrubbing -> 18.dp
                        else -> 10.dp
                    },
                    shape = RoundedCornerShape(30.dp),
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.55f else 0.14f),
                    spotColor = if (isScrubbing && !isLightweight) navAccent.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.18f)
                )
                .onSizeChanged { barWidthPx = it.width.toFloat() }
                .pointerInput(items.size) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val count = currentItems.size
                        if (count <= 0 || size.width <= 0) return@awaitEachGesture

                        val innerWidth = (size.width - horizontalInsetPx * 2f).coerceAtLeast(1f)
                        val slotWidth = innerWidth / count.toFloat()

                        fun xToRawFraction(x: Float): Float {
                            val raw = ((x - horizontalInsetPx) / slotWidth) - 0.5f
                            val maxIdx = (count - 1).toFloat()
                            return when {
                                raw < 0f -> raw * 0.22f
                                raw > maxIdx -> maxIdx + (raw - maxIdx) * 0.22f
                                else -> raw
                            }
                        }

                        fun xToClampedIndex(x: Float): Int {
                            val raw = ((x - horizontalInsetPx) / slotWidth).toInt()
                            return raw.coerceIn(0, count - 1)
                        }

                        val downX = down.position.x
                        var activeIndex = xToClampedIndex(downX)
                        var engagedScrub = false

                        fun enterScrubMode(currentX: Float) {
                            if (engagedScrub) return
                            engagedScrub = true
                            scrubFractionState.floatValue = xToRawFraction(currentX)
                            isScrubbing = true
                            val idx = xToClampedIndex(currentX)
                            if (idx != hoveredIndex) {
                                lastHoverDirection = if (idx > hoveredIndex) 1 else -1
                                hoveredIndex = idx
                            }
                            activeIndex = idx
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        }

                        val longPressJob: Job = scope.launch {
                            delay(175L)
                            enterScrubMode(downX)
                        }

                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break

                                if (!change.pressed) {
                                    longPressJob.cancel()
                                    val finalIndex = xToClampedIndex(change.position.x)
                                    val target = if (engagedScrub) activeIndex else finalIndex
                                    val wasScrubbing = engagedScrub
                                    isScrubbing = false
                                    hoveredIndex = target

                                    if (wasScrubbing) {
                                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                    } else if (target != currentSelectedIndex) {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    }

                                    val releaseStart = if (wasScrubbing) scrubFractionState.floatValue else indicatorAnim.value
                                    scope.launch {
                                        if (wasScrubbing) {
                                            indicatorAnim.snapTo(releaseStart)
                                        }
                                        if (!animLevel.allowsMotion) {
                                            indicatorAnim.snapTo(target.toFloat())
                                        } else {
                                            indicatorAnim.animateTo(
                                                targetValue = target.toFloat(),
                                                animationSpec = spring(
                                                    dampingRatio = 0.72f,
                                                    stiffness = 460f
                                                )
                                            )
                                        }
                                    }
                                    currentOnSelect(target)
                                    change.consume()
                                    break
                                }

                                val currentX = change.position.x
                                if (!engagedScrub && abs(currentX - downX) > dragThresholdPx) {
                                    longPressJob.cancel()
                                    enterScrubMode(currentX)
                                }

                                if (engagedScrub) {
                                    change.consume()
                                    scrubFractionState.floatValue = xToRawFraction(currentX)

                                    val newIndex = xToClampedIndex(currentX)
                                    if (newIndex != activeIndex) {
                                        lastHoverDirection = if (newIndex > activeIndex) 1 else -1
                                        activeIndex = newIndex
                                        hoveredIndex = newIndex
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    }
                                }
                            }
                        } finally {
                            longPressJob.cancel()
                            if (isScrubbing) {
                                val cancelStart = scrubFractionState.floatValue
                                isScrubbing = false
                                val settleTarget = currentSelectedIndex
                                hoveredIndex = settleTarget
                                scope.launch {
                                    indicatorAnim.snapTo(cancelStart)
                                    indicatorAnim.animateTo(
                                        targetValue = settleTarget.toFloat(),
                                        animationSpec = spring(
                                            dampingRatio = 0.75f,
                                            stiffness = 440f
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(horizontal = 5.dp, vertical = 5.dp)
            ) {
                // Continuous Spring / 1:1 Tracked Liquid Pill Indicator (pure GPU translation — zero recomposition)
                if (barWidthPx > 0f) {
                    val innerWidthPx = (barWidthPx - horizontalInsetPx * 2f).coerceAtLeast(1f)
                    val slotWidthPx = innerWidthPx / items.size.toFloat()
                    val slotWidthDp = with(density) { slotWidthPx.toDp() }

                    val pillBrush = remember(isDark, isScrubbing, navAccent) {
                        Brush.verticalGradient(
                            colors = if (isDark) {
                                listOf(
                                    navAccent.copy(alpha = if (isScrubbing) 0.28f else 0.20f),
                                    navAccent.copy(alpha = if (isScrubbing) 0.16f else 0.11f)
                                )
                            } else {
                                listOf(
                                    navAccent.copy(alpha = if (isScrubbing) 0.22f else 0.15f),
                                    navAccent.copy(alpha = if (isScrubbing) 0.12f else 0.08f)
                                )
                            }
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(slotWidthDp)
                            .fillMaxHeight()
                            .graphicsLayer {
                                val pos = if (isScrubbing) scrubFractionState.floatValue else indicatorAnim.value
                                translationX = pos * slotWidthPx
                                scaleX = lensScaleXState.value
                                scaleY = lensScaleYState.value
                            }
                            .clip(RoundedCornerShape(25.dp))
                            .background(pillBrush)
                            .then(
                                if (isScrubbing) {
                                    Modifier.background(
                                        Color.White.copy(alpha = if (isDark) 0.05f else 0.18f)
                                    )
                                } else {
                                    Modifier
                                }
                            )
                    )
                }

                // Interactive Tab Slots
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val scrubLiftPx = with(density) { (-2.5).dp.toPx() }
                    val activeLiftPx = with(density) { (-0.5).dp.toPx() }

                    items.forEachIndexed { index, item ->
                        val isActive = if (isScrubbing) index == hoveredIndex else index == safeSelectedIndex

                        val itemScaleState = animateFloatAsState(
                            targetValue = when {
                                !animLevel.allowsMotion -> 1f
                                isScrubbing && isActive -> 1.12f
                                isScrubbing && !isActive -> 0.93f
                                isActive -> 1.03f
                                else -> 0.98f
                            },
                            animationSpec = spring(
                                dampingRatio = 0.68f,
                                stiffness = 500f
                            ),
                            label = "fluid_tab_scale_${item.route}"
                        )
                        val iconLiftPxState = animateFloatAsState(
                            targetValue = when {
                                !animLevel.allowsMotion -> 0f
                                isScrubbing && isActive -> scrubLiftPx
                                isActive -> activeLiftPx
                                else -> 0f
                            },
                            animationSpec = spring(dampingRatio = 0.7f, stiffness = 500f),
                            label = "fluid_tab_lift_${item.route}"
                        )
                        val contentAlphaState = animateFloatAsState(
                            targetValue = when {
                                isScrubbing && !isActive -> 0.54f
                                else -> 1f
                            },
                            animationSpec = tween(140),
                            label = "fluid_tab_alpha_${item.route}"
                        )

                        val iconTint by animateColorAsState(
                            targetValue = if (isActive) {
                                navAccent
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = tween(140),
                            label = "fluid_tab_icon_tint_${item.route}"
                        )
                        val labelColor by animateColorAsState(
                            targetValue = if (isActive) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = tween(140),
                            label = "fluid_tab_label_color_${item.route}"
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .heightIn(min = 48.dp)
                                .graphicsLayer {
                                    val s = itemScaleState.value
                                    scaleX = s
                                    scaleY = s
                                    alpha = contentAlphaState.value
                                }
                                .semantics(mergeDescendants = true) {
                                    role = Role.Tab
                                    selected = index == safeSelectedIndex
                                    contentDescription = item.label
                                    onClick(label = item.label) {
                                        currentOnSelect(index)
                                        true
                                    }
                                }
                                .testTag("nav_${item.route}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                painter = painterResource(item.iconRes),
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier
                                    .graphicsLayer { translationY = iconLiftPxState.value }
                                    .size(22.dp)
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            val inlineLabelAlphaState = animateFloatAsState(
                                targetValue = if (isScrubbing && isActive && animLevel.allowsMotion) 0.30f else 1f,
                                animationSpec = tween(130),
                                label = "fluid_tab_inline_label_alpha_${item.route}"
                            )
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    letterSpacing = if (isActive) 0.sp else 0.1.sp
                                ),
                                color = labelColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.graphicsLayer { alpha = inlineLabelAlphaState.value }
                            )
                        }
                    }
                }
            }
        }

        // 2. Floating Magnified Title Callout Pill (tracks dragged finger 1:1 on GPU without recomposing)
        if (showFloatingCallout && barWidthPx > 0f) {
            val activeHoverItem = items[hoveredIndex.coerceIn(0, items.lastIndex)]
            val innerWidth = (barWidthPx - horizontalInsetPx * 2f).coerceAtLeast(1f)
            val slotWidth = innerWidth / items.size.toFloat()
            val maxEdgeOffset = (barWidthPx * 0.33f).coerceAtLeast(0f)
            val liftY = with(density) { (-74).dp.toPx() }
            val tuckY = with(density) { (-48).dp.toPx() }

            Surface(
                shape = CircleShape,
                color = if (isDark) Color(0xFF1B2320) else MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, navAccent.copy(alpha = if (isDark) 0.45f else 0.38f)),
                shadowElevation = if (isLightweight) 2.dp else 12.dp,
                modifier = Modifier
                    .zIndex(2f)
                    .graphicsLayer {
                        val progress = titleCalloutProgressState.value
                        val activeFrac = if (isScrubbing) scrubFractionState.floatValue else indicatorAnim.value
                        val clampedFrac = activeFrac.coerceIn(-0.12f, items.lastIndex + 0.12f)
                        val centerXFromStart = horizontalInsetPx + (clampedFrac + 0.5f) * slotWidth
                        val rawOffsetX = centerXFromStart - (barWidthPx / 2f)
                        translationX = rawOffsetX.coerceIn(-maxEdgeOffset, maxEdgeOffset)
                        translationY = tuckY + (liftY - tuckY) * progress
                        val s = 0.76f + 0.24f * progress
                        scaleX = s
                        scaleY = s
                        alpha = progress.coerceIn(0f, 1f)
                    }
                    .testTag("fluid_nav_floating_title")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .background(navAccent.copy(alpha = 0.16f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(activeHoverItem.iconRes),
                            contentDescription = null,
                            tint = navAccent,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    AnimatedContent(
                        targetState = activeHoverItem.label,
                        transitionSpec = {
                            if (!animLevel.allowsMotion) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                                val dir = lastHoverDirection
                                (slideInVertically(tween(150)) { h -> if (dir >= 0) h / 2 else -h / 2 } +
                                    fadeIn(tween(120))) togetherWith
                                    (slideOutVertically(tween(120)) { h -> if (dir >= 0) -h / 2 else h / 2 } +
                                        fadeOut(tween(90)))
                            }
                        },
                        label = "fluid_nav_floating_title_text"
                    ) { title ->
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.1).sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
