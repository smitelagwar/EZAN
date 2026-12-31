package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.TabularTimeStyle
import kotlin.math.roundToInt

/**
 * Minimal iPhone-style horizontal slider for discrete minute durations (e.g. 3, 5, 10, 15, 20, 30 dk).
 * Features a sleek fluid rail that gently thickens during drag, emerald active fill, delicate
 * detent dots, a crisp white circular iOS thumb with soft elevation shadow, haptic step ticks,
 * and quiet borderless scale numbers underneath.
 */
@Composable
fun VakitIosMinuteSlider(
    options: List<Int>,
    selectedMinutes: Int,
    onSelectMinutes: (Int) -> Unit,
    modifier: Modifier = Modifier,
    title: String? = "Süre",
    valueFormatter: (Int) -> String = { "$it dk" },
    trackTestTag: String? = null,
    optionTestTags: List<String>? = null
) {
    if (options.isEmpty()) return

    val isDark = LocalIsDarkTheme.current
    val animLevel = LocalAnimationLevel.current
    val haptic = LocalHapticFeedback.current

    val accentStart = if (isDark) VakitBrandColors.EmeraldStart else MaterialTheme.colorScheme.primary
    val accentEnd = if (isDark) VakitBrandColors.EmeraldEnd else Color(0xFF2CB589)
    val trackUnfilled = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDark) 0.14f else 0.11f)
    val subtleLabelColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f)

    val safeIndex = remember(options, selectedMinutes) {
        val exact = options.indexOf(selectedMinutes)
        if (exact >= 0) {
            exact
        } else {
            options.indices.minByOrNull { kotlin.math.abs(options[it] - selectedMinutes) } ?: 0
        }
    }
    val maxIdx = (options.size - 1).coerceAtLeast(1)
    val targetFraction = (safeIndex.toFloat() / maxIdx.toFloat()).coerceIn(0f, 1f)

    val latestIndex by rememberUpdatedState(safeIndex)
    val latestOptions by rememberUpdatedState(options)
    val latestOnSelect by rememberUpdatedState(onSelectMinutes)

    fun selectIndex(index: Int) {
        val clamped = index.coerceIn(0, latestOptions.lastIndex)
        if (clamped != latestIndex) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            latestOnSelect(latestOptions[clamped])
        }
    }

    var isDragging by remember { mutableStateOf(false) }
    var trackWidthPx by remember { mutableFloatStateOf(0f) }
    var lastHapticIndex by remember { mutableIntStateOf(safeIndex) }

    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = when {
            !animLevel.allowsMotion -> snap()
            isDragging -> tween(durationMillis = 50)
            animLevel.allowsRichMotion -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
            else -> tween(durationMillis = 90)
        },
        label = "ios_minute_slider_fraction"
    )

    val railHeight by animateDpAsState(
        targetValue = if (isDragging) 9.5.dp else 6.5.dp,
        animationSpec = if (animLevel.allowsMotion) tween(130) else snap(),
        label = "ios_minute_rail_height"
    )

    val thumbRadius by animateDpAsState(
        targetValue = if (isDragging) 13.5.dp else 12.dp,
        animationSpec = if (animLevel.allowsRichMotion) {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        } else {
            snap()
        },
        label = "ios_minute_thumb_radius"
    )

    val displayMinutes = options[safeIndex]
    val valueText = valueFormatter(displayMinutes)

    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = valueText,
                    style = TabularTimeStyle.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = accentStart
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
        }

        // Sleek iPhone-style horizontal slider track (48.dp touch target)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat() }
                .semantics {
                    contentDescription = "${title ?: "Süre"}: $valueText"
                    stateDescription = valueText
                    setProgress { frac ->
                        val idx = (frac.coerceIn(0f, 1f) * (latestOptions.size - 1)).roundToInt()
                        selectIndex(idx)
                        true
                    }
                }
                .pointerInput(options) {
                    val thumbInsetPx = 14.dp.toPx()
                    fun xToIndex(x: Float): Int {
                        val usable = (trackWidthPx - thumbInsetPx * 2f).coerceAtLeast(1f)
                        val frac = ((x - thumbInsetPx) / usable).coerceIn(0f, 1f)
                        return (frac * (latestOptions.size - 1)).roundToInt()
                    }
                    detectTapGestures { offset ->
                        if (trackWidthPx > 0f) {
                            val idx = xToIndex(offset.x)
                            lastHapticIndex = idx
                            selectIndex(idx)
                        }
                    }
                }
                .pointerInput(options) {
                    val thumbInsetPx = 14.dp.toPx()
                    fun xToIndex(x: Float): Int {
                        val usable = (trackWidthPx - thumbInsetPx * 2f).coerceAtLeast(1f)
                        val frac = ((x - thumbInsetPx) / usable).coerceIn(0f, 1f)
                        return (frac * (latestOptions.size - 1)).roundToInt()
                    }
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            lastHapticIndex = latestIndex
                            if (trackWidthPx > 0f) {
                                val idx = xToIndex(offset.x)
                                if (idx != lastHapticIndex) {
                                    lastHapticIndex = idx
                                    selectIndex(idx)
                                }
                            }
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            if (trackWidthPx > 0f) {
                                val idx = xToIndex(change.position.x)
                                if (idx != lastHapticIndex) {
                                    lastHapticIndex = idx
                                    selectIndex(idx)
                                }
                            }
                        }
                    )
                }
                .then(if (trackTestTag != null) Modifier.testTag(trackTestTag) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@Canvas

                val padX = 14.dp.toPx().coerceAtMost(w * 0.25f)
                val usableW = (w - padX * 2f).coerceAtLeast(1f)
                val centerY = h * 0.5f
                val railH = railHeight.toPx()
                val railTop = centerY - railH * 0.5f
                val railCorner = railH * 0.5f

                // Recessed inactive rail
                drawRoundRect(
                    color = trackUnfilled,
                    topLeft = Offset(padX, railTop),
                    size = Size(usableW, railH),
                    cornerRadius = CornerRadius(railCorner, railCorner)
                )

                val thumbX = padX + usableW * animatedFraction
                val activeW = (thumbX - padX).coerceAtLeast(0f)

                // Active emerald gradient fill
                if (activeW > 0.5f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(accentStart, accentEnd),
                            startX = padX,
                            endX = padX + usableW
                        ),
                        topLeft = Offset(padX, railTop),
                        size = Size(activeW, railH),
                        cornerRadius = CornerRadius(railCorner, railCorner)
                    )
                }

                // Subtle detent dots along the rail
                val dotRadius = 1.6.dp.toPx()
                for (i in options.indices) {
                    val stopFrac = i.toFloat() / maxIdx.toFloat()
                    val stopX = padX + usableW * stopFrac
                    if (kotlin.math.abs(stopX - thumbX) < thumbRadius.toPx() + 2.dp.toPx()) continue
                    val insideActive = stopX < thumbX
                    drawCircle(
                        color = if (insideActive) {
                            Color.White.copy(alpha = 0.45f)
                        } else {
                            subtleLabelColor.copy(alpha = 0.42f)
                        },
                        radius = dotRadius,
                        center = Offset(stopX, centerY)
                    )
                }

                // Soft iOS thumb drop shadow
                val tRadius = thumbRadius.toPx()
                drawCircle(
                    color = Color.Black.copy(alpha = if (isDark) 0.34f else 0.14f),
                    radius = tRadius + 2.5.dp.toPx(),
                    center = Offset(thumbX, centerY + 1.8.dp.toPx())
                )
                drawCircle(
                    color = Color.Black.copy(alpha = if (isDark) 0.22f else 0.08f),
                    radius = tRadius + 4.5.dp.toPx(),
                    center = Offset(thumbX, centerY + 2.5.dp.toPx())
                )

                // Pure white circular iOS thumb
                drawCircle(
                    color = Color.White,
                    radius = tRadius,
                    center = Offset(thumbX, centerY)
                )

                // Crisp hairline ring on thumb
                drawCircle(
                    color = if (isDark) Color.White.copy(alpha = 0.30f) else Color.Black.copy(alpha = 0.08f),
                    radius = tRadius,
                    center = Offset(thumbX, centerY),
                    style = Stroke(width = 0.75.dp.toPx())
                )
            }
        }

        // Minimal borderless scale stops directly aligned under track stops
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEachIndexed { idx, mins ->
                val isSelected = idx == safeIndex
                val tag = optionTestTags?.getOrNull(idx)
                val interaction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .padding(vertical = 2.dp)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.RadioButton,
                            onClick = { selectIndex(idx) }
                        )
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                        .then(if (tag != null) Modifier.testTag(tag) else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$mins",
                        style = TabularTimeStyle.copy(
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) accentStart else subtleLabelColor,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
