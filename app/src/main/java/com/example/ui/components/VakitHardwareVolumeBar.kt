package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.EzanAudioFocusPlayer
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.TabularTimeStyle
import kotlin.math.ceil

/**
 * Flagship, border-free, hardware-accurate volume control matching the device's exact Android
 * hardware volume steps (e.g., 3, 7, 10, 15 steps — never artificial 5% jumps).
 *
 * Spatial & visual precision:
 * - Zero double borders: recessed tonal capsule track aligned cleanly to the 16.dp card grid
 * - Uncluttered header: Title on the left, crisp borderless tabular `current / max` readout
 *   (+ optional subtle text-icon Preview toggle) on the right
 * - Flanking borderless low-speaker (-1 step) and high-speaker (+1 step) 48.dp touch buttons
 * - Spring-animated emerald gradient fill, glass rim sheen, delicate step dividers, inner grip pill,
 *   and per-step haptic detents
 */
@Composable
fun VakitHardwareVolumeBar(
    title: String,
    volumePercent: Int,
    maxSteps: Int,
    onChangeVolumePercent: (Int) -> Unit,
    modifier: Modifier = Modifier,
    isPlayingPreview: Boolean = false,
    onPreviewClick: (() -> Unit)? = null,
    forceObsidianDark: Boolean = false,
    trackTestTag: String = "hardware_volume_bar",
    stepLabelTestTag: String = "hardware_volume_step_label",
    decreaseButtonTestTag: String = "hardware_volume_minus",
    increaseButtonTestTag: String = "hardware_volume_plus",
    previewButtonTestTag: String = "ezan_volume_test_btn"
) {
    val safeMaxSteps = maxSteps.coerceAtLeast(1)
    val currentStep = EzanAudioFocusPlayer.percentToHardwareStep(volumePercent, safeMaxSteps)
    val stepFraction = (currentStep.toFloat() / safeMaxSteps.toFloat()).coerceIn(0f, 1f)

    val isDark = forceObsidianDark || LocalIsDarkTheme.current
    val animLevel = LocalAnimationLevel.current
    val haptic = LocalHapticFeedback.current

    val accentStart = if (isDark) VakitBrandColors.EmeraldStart else MaterialTheme.colorScheme.primary
    val accentEnd = if (isDark) VakitBrandColors.EmeraldEnd else Color(0xFF2CB589)
    val textPrimary = if (forceObsidianDark) VakitBrandColors.TextPrimary else MaterialTheme.colorScheme.onSurface
    val textSecondary = if (forceObsidianDark) VakitBrandColors.TextSecondary else MaterialTheme.colorScheme.onSurfaceVariant
    val trackBg = if (forceObsidianDark) {
        VakitBrandColors.ObsidianSurface
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }

    val latestStep by rememberUpdatedState(currentStep)
    val latestMaxSteps by rememberUpdatedState(safeMaxSteps)
    val latestOnChange by rememberUpdatedState(onChangeVolumePercent)

    fun selectStep(targetStep: Int) {
        val clamped = targetStep.coerceIn(1, latestMaxSteps)
        if (clamped != latestStep) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            latestOnChange(EzanAudioFocusPlayer.hardwareStepToPercent(clamped, latestMaxSteps))
        }
    }

    var isDragging by remember { mutableStateOf(false) }
    var trackWidthPx by remember { mutableFloatStateOf(0f) }
    var lastHapticStep by remember { mutableIntStateOf(currentStep) }

    val animatedFillFraction by animateFloatAsState(
        targetValue = stepFraction,
        animationSpec = when {
            !animLevel.allowsMotion -> snap()
            isDragging -> tween(durationMillis = 55)
            animLevel.allowsRichMotion -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
            else -> tween(durationMillis = 100)
        },
        label = "hardware_volume_fill"
    )

    val gripScale by animateFloatAsState(
        targetValue = if (isDragging && animLevel.allowsRichMotion) 1.16f else 1f,
        animationSpec = if (animLevel.allowsRichMotion) {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        } else {
            snap()
        },
        label = "hardware_volume_grip_scale"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        // 1. Clean, Uncluttered Header Row (strictly aligned with card's 16.dp inner margin)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Text(
                text = "$currentStep / $safeMaxSteps",
                style = TabularTimeStyle.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = accentStart,
                modifier = Modifier.testTag(stepLabelTestTag)
            )

            if (onPreviewClick != null) {
                Spacer(modifier = Modifier.width(12.dp))
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onPreviewClick)
                        .padding(horizontal = 6.dp)
                        .testTag(previewButtonTestTag),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(
                            if (isPlayingPreview) R.drawable.ic_vakit_stop else R.drawable.ic_vakit_play
                        ),
                        contentDescription = null,
                        tint = if (isPlayingPreview) accentStart else textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isPlayingPreview) "Durdur" else "Dene",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (isPlayingPreview) accentStart else textSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(if (onPreviewClick != null) 2.dp else 10.dp))

        // 2. Edge-Aligned Interactive Control Row: [ Low Speaker ] [ Tactile Capsule ] [ High Speaker ]
        // Uses 4.dp outer horizontal padding so the 48.dp speaker touch targets align their visible
        // 20.dp speaker glyphs directly on the 16.dp grid edge!
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VolumeEdgeStepButton(
                isHigh = false,
                enabled = currentStep > 1,
                tint = textSecondary,
                activeTint = textPrimary,
                contentDesc = "Sesi bir adım kıs",
                onClick = { selectStep(currentStep - 1) },
                testTag = decreaseButtonTestTag
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .onSizeChanged { trackWidthPx = it.width.toFloat() }
                    .semantics {
                        contentDescription = "$title, $safeMaxSteps adımdan $currentStep. adım"
                        stateDescription = "$currentStep / $safeMaxSteps"
                        setProgress { targetFraction ->
                            val mapped = ceil(targetFraction.coerceIn(0f, 1f) * latestMaxSteps)
                                .toInt()
                                .coerceIn(1, latestMaxSteps)
                            selectStep(mapped)
                            true
                        }
                    }
                    .pointerInput(safeMaxSteps) {
                        detectTapGestures { offset ->
                            if (trackWidthPx > 0f) {
                                val raw = (offset.x / trackWidthPx).coerceIn(0.001f, 1f)
                                val mapped = ceil(raw * latestMaxSteps).toInt().coerceIn(1, latestMaxSteps)
                                lastHapticStep = mapped
                                selectStep(mapped)
                            }
                        }
                    }
                    .pointerInput(safeMaxSteps) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isDragging = true
                                lastHapticStep = latestStep
                                if (trackWidthPx > 0f) {
                                    val raw = (offset.x / trackWidthPx).coerceIn(0.001f, 1f)
                                    val mapped = ceil(raw * latestMaxSteps).toInt().coerceIn(1, latestMaxSteps)
                                    if (mapped != lastHapticStep) {
                                        lastHapticStep = mapped
                                        selectStep(mapped)
                                    }
                                }
                            },
                            onDragEnd = { isDragging = false },
                            onDragCancel = { isDragging = false },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                if (trackWidthPx > 0f) {
                                    val raw = (change.position.x / trackWidthPx).coerceIn(0.001f, 1f)
                                    val mapped = ceil(raw * latestMaxSteps).toInt().coerceIn(1, latestMaxSteps)
                                    if (mapped != lastHapticStep) {
                                        lastHapticStep = mapped
                                        selectStep(mapped)
                                    }
                                }
                            }
                        )
                    }
                    .testTag(trackTestTag),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = trackBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxWidth().height(38.dp)) {
                        val w = size.width
                        val h = size.height
                        if (w <= 0f || h <= 0f) return@Canvas

                        val cornerPx = 14.dp.toPx()
                        val minVisualFill = (h * 0.64f).coerceAtMost(w)
                        val fillWidth = (w * animatedFillFraction).coerceIn(minVisualFill, w)

                        // Luminous gradient active fill
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(accentStart, accentEnd),
                                startX = 0f,
                                endX = w
                            ),
                            topLeft = Offset.Zero,
                            size = Size(fillWidth, h),
                            cornerRadius = CornerRadius(cornerPx, cornerPx)
                        )

                        // Subtle glass rim sheen on top edge of fill
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (isDark) 0.18f else 0.22f),
                                    Color.Transparent
                                ),
                                startY = 0f,
                                endY = h * 0.45f
                            ),
                            topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                            size = Size((fillWidth - 2.dp.toPx()).coerceAtLeast(0f), h * 0.44f),
                            cornerRadius = CornerRadius(cornerPx, cornerPx)
                        )

                        // Crisp hardware step boundary hairlines
                        if (safeMaxSteps in 2..18) {
                            val tickHeight = if (safeMaxSteps <= 8) h * 0.34f else h * 0.26f
                            val tickTop = (h - tickHeight) * 0.5f
                            val tickStroke = if (safeMaxSteps <= 8) 1.25.dp.toPx() else 1.0.dp.toPx()

                            for (stepBoundary in 1 until safeMaxSteps) {
                                val x = w * (stepBoundary.toFloat() / safeMaxSteps.toFloat())
                                if (kotlin.math.abs(x - (fillWidth - 9.dp.toPx())) < 5.dp.toPx()) continue
                                val insideFill = x < fillWidth - 4.dp.toPx()
                                val tickColor = if (insideFill) {
                                    Color.Black.copy(alpha = if (isDark) 0.18f else 0.14f)
                                } else {
                                    textSecondary.copy(alpha = if (isDark) 0.24f else 0.22f)
                                }
                                drawLine(
                                    color = tickColor,
                                    start = Offset(x, tickTop),
                                    end = Offset(x, tickTop + tickHeight),
                                    strokeWidth = tickStroke,
                                    cap = StrokeCap.Round
                                )
                            }
                        } else if (safeMaxSteps > 18) {
                            val tickHeight = h * 0.26f
                            val tickTop = (h - tickHeight) * 0.5f
                            for (q in 1..3) {
                                val x = w * (q / 4f)
                                if (kotlin.math.abs(x - (fillWidth - 9.dp.toPx())) < 6.dp.toPx()) continue
                                val insideFill = x < fillWidth - 4.dp.toPx()
                                drawLine(
                                    color = if (insideFill) {
                                        Color.Black.copy(alpha = 0.16f)
                                    } else {
                                        textSecondary.copy(alpha = 0.22f)
                                    },
                                    start = Offset(x, tickTop),
                                    end = Offset(x, tickTop + tickHeight),
                                    strokeWidth = 1.0.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            }
                        }

                        // Internal sleek leading-edge grip handle
                        if (w > 1f && h > 1f) {
                            val gripW = 3.2.dp.toPx() * (if (isDragging) 1.12f else 1f)
                            val gripH = (16.dp.toPx() * gripScale).coerceAtMost(h)
                            val minGripX = 8.dp.toPx().coerceAtMost(w * 0.5f)
                            val maxGripX = (w - 9.5.dp.toPx()).coerceAtLeast(minGripX)
                            val gripX = (fillWidth - 9.5.dp.toPx()).coerceIn(minGripX, maxGripX)
                            val gripY = (h - gripH) * 0.5f
                            drawRoundRect(
                                color = Color.White.copy(alpha = if (isDragging) 0.98f else 0.88f),
                                topLeft = Offset(gripX - gripW * 0.5f, gripY),
                                size = Size(gripW, gripH),
                                cornerRadius = CornerRadius(gripW * 0.5f, gripW * 0.5f)
                            )
                        }
                    }
                }
            }

            VolumeEdgeStepButton(
                isHigh = true,
                enabled = currentStep < safeMaxSteps,
                tint = textSecondary,
                activeTint = textPrimary,
                contentDesc = "Sesi bir adım aç",
                onClick = { selectStep(currentStep + 1) },
                testTag = increaseButtonTestTag
            )
        }
    }
}

/**
 * Quiet, borderless 48.dp speaker step button flanking the volume capsule (iOS / Pixel style).
 * Tapping steps down (-1) or up (+1) by exactly one real hardware step.
 */
@Composable
private fun VolumeEdgeStepButton(
    isHigh: Boolean,
    enabled: Boolean,
    tint: Color,
    activeTint: Color,
    contentDesc: String,
    onClick: () -> Unit,
    testTag: String
) {
    val animLevel = LocalAnimationLevel.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && animLevel.allowsRichMotion) 0.88f else 1f,
        animationSpec = if (animLevel.allowsRichMotion) {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        } else {
            snap()
        },
        label = "volume_edge_btn_scale"
    )

    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .semantics { contentDescription = contentDesc }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = false, radius = 22.dp),
                role = Role.Button,
                onClick = onClick
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        val glyphColor = if (enabled) {
            if (pressed) activeTint else tint.copy(alpha = 0.88f)
        } else {
            tint.copy(alpha = 0.28f)
        }
        Canvas(
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
        ) {
            val w = size.width
            val h = size.height
            val strokeW = 1.6.dp.toPx()

            // Minimal speaker body
            val body = Path().apply {
                moveTo(w * 0.12f, h * 0.39f)
                lineTo(w * 0.30f, h * 0.39f)
                lineTo(w * 0.50f, h * 0.22f)
                lineTo(w * 0.50f, h * 0.78f)
                lineTo(w * 0.30f, h * 0.61f)
                lineTo(w * 0.12f, h * 0.61f)
                close()
            }
            drawPath(
                path = body,
                color = glyphColor,
                style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Low speaker: single quiet wave; High speaker: full twin waves
            drawArc(
                color = glyphColor,
                startAngle = -42f,
                sweepAngle = 84f,
                useCenter = false,
                topLeft = Offset(w * 0.44f, h * 0.33f),
                size = Size(w * 0.23f, h * 0.34f),
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
            if (isHigh) {
                drawArc(
                    color = glyphColor,
                    startAngle = -48f,
                    sweepAngle = 96f,
                    useCenter = false,
                    topLeft = Offset(w * 0.54f, h * 0.18f),
                    size = Size(w * 0.34f, h * 0.64f),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
            }
        }
    }
}
