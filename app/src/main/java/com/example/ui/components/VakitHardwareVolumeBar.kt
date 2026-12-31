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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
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
import kotlin.math.ceil

/**
 * Minimalist iOS-style horizontal volume bar (horizontal counterpart to the iPhone volume HUD).
 *
 * Visual & tactile details:
 * - Zero step counters (no "6 / 7") and zero tick dividers — pure continuous capsule
 * - Smooth pill track that gently expands vertically under touch/drag like iOS 17/18 volume bars
 * - Silky 1:1 visual tracking while dragging, snapping accurately to Android hardware steps
 *   with subtle per-step haptic detents
 * - Minimalist flanking SF-style low/high speaker buttons with 48.dp touch targets
 */
@Composable
fun VakitHardwareVolumeBar(
    title: String = "",
    volumePercent: Int,
    maxSteps: Int,
    onChangeVolumePercent: (Int) -> Unit,
    modifier: Modifier = Modifier,
    isPlayingPreview: Boolean = false,
    onPreviewClick: (() -> Unit)? = null,
    forceObsidianDark: Boolean = false,
    trackTestTag: String = "hardware_volume_bar",
    @Suppress("UNUSED_PARAMETER")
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

    val accentColor = if (isDark) VakitBrandColors.EmeraldStart else MaterialTheme.colorScheme.primary
    val textPrimary = if (forceObsidianDark) VakitBrandColors.TextPrimary else MaterialTheme.colorScheme.onSurface
    val textSecondary = if (forceObsidianDark) VakitBrandColors.TextSecondary else MaterialTheme.colorScheme.onSurfaceVariant

    val trackColor = if (isDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.Black.copy(alpha = 0.10f)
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
    var dragFraction by remember { mutableFloatStateOf(stepFraction) }
    var trackWidthPx by remember { mutableFloatStateOf(0f) }
    var lastHapticStep by remember { mutableIntStateOf(currentStep) }

    val targetVisualFraction = if (isDragging) {
        dragFraction.coerceIn(0.06f, 1f)
    } else {
        stepFraction
    }

    val animatedFillFraction by animateFloatAsState(
        targetValue = targetVisualFraction,
        animationSpec = when {
            !animLevel.allowsMotion -> snap()
            isDragging -> tween(durationMillis = 36)
            animLevel.allowsRichMotion -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
            else -> tween(durationMillis = 90)
        },
        label = "ios_volume_fill"
    )

    val capsuleHeight by animateDpAsState(
        targetValue = if (isDragging) 16.dp else 10.dp,
        animationSpec = if (animLevel.allowsRichMotion) {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        } else if (animLevel.allowsMotion) {
            tween(durationMillis = 120)
        } else {
            snap()
        },
        label = "ios_volume_capsule_height"
    )

    val fillColor = if (isDark) {
        Color.White.copy(alpha = if (isDragging) 0.96f else 0.88f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDragging) 0.90f else 0.78f)
    }

    val showHeader = title.isNotBlank() || onPreviewClick != null

    Column(modifier = modifier.fillMaxWidth()) {
        if (showHeader) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (title.isNotBlank()) {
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
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                if (onPreviewClick != null) {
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
                            tint = if (isPlayingPreview) accentColor else textSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isPlayingPreview) "Durdur" else "Dene",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = if (isPlayingPreview) accentColor else textSecondary
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(if (onPreviewClick != null) 0.dp else 4.dp))
        }

        // Minimalist iOS Horizontal Volume Row: [ Low Speaker ] [ Smooth Continuous Capsule ] [ High Speaker ]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VolumeEdgeStepButton(
                isHigh = false,
                enabled = currentStep > 1,
                emphasized = isDragging && animatedFillFraction < 0.25f,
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
                        val labelPrefix = title.ifBlank { "Ses seviyesi" }
                        contentDescription = "$labelPrefix, $safeMaxSteps adımdan $currentStep. adım"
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
                                    dragFraction = raw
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
                                    dragFraction = raw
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
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    if (w <= 0f || h <= 0f) return@Canvas

                    val barH = capsuleHeight.toPx().coerceAtMost(h)
                    val topY = (h - barH) * 0.5f
                    val radius = barH * 0.5f
                    val corner = CornerRadius(radius, radius)

                    // Recessed translucent iOS pill track
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(0f, topY),
                        size = Size(w, barH),
                        cornerRadius = corner
                    )

                    // Pure smooth continuous fill clipped inside the capsule (exact iOS HUD feel)
                    val minFill = (barH * 0.55f).coerceAtMost(w)
                    val fillW = (w * animatedFillFraction).coerceIn(minFill, w)
                    val pillPath = Path().apply {
                        addRoundRect(
                            RoundRect(
                                rect = Rect(0f, topY, w, topY + barH),
                                cornerRadius = corner
                            )
                        )
                    }
                    clipPath(pillPath) {
                        drawRect(
                            color = fillColor,
                            topLeft = Offset(0f, topY),
                            size = Size(fillW, barH)
                        )
                    }
                }
            }

            VolumeEdgeStepButton(
                isHigh = true,
                enabled = currentStep < safeMaxSteps,
                emphasized = isDragging && animatedFillFraction > 0.85f,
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
 * Minimalist SF-style solid speaker button flanking the horizontal iOS volume capsule.
 * Reserves a full 48.dp touch target and steps down/up by 1 real hardware volume step.
 */
@Composable
private fun VolumeEdgeStepButton(
    isHigh: Boolean,
    enabled: Boolean,
    emphasized: Boolean,
    tint: Color,
    activeTint: Color,
    contentDesc: String,
    onClick: () -> Unit,
    testTag: String
) {
    val animLevel = LocalAnimationLevel.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val targetScale = when {
        pressed && enabled -> 0.86f
        emphasized -> 1.10f
        else -> 1f
    }
    val scale by animateFloatAsState(
        targetValue = if (animLevel.allowsRichMotion) targetScale else 1f,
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
                indication = androidx.compose.material3.ripple(bounded = false, radius = 20.dp),
                role = Role.Button,
                onClick = onClick
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        val glyphColor = when {
            emphasized -> activeTint.copy(alpha = 0.92f)
            enabled && pressed -> activeTint
            enabled -> tint.copy(alpha = 0.78f)
            else -> tint.copy(alpha = 0.28f)
        }
        Canvas(
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
        ) {
            val w = size.width
            val h = size.height
            val strokeW = 1.55.dp.toPx()

            // Solid Apple SF-style minimalist speaker cone
            val body = Path().apply {
                moveTo(w * 0.14f, h * 0.39f)
                lineTo(w * 0.31f, h * 0.39f)
                lineTo(w * 0.51f, h * 0.21f)
                lineTo(w * 0.51f, h * 0.79f)
                lineTo(w * 0.31f, h * 0.61f)
                lineTo(w * 0.14f, h * 0.61f)
                close()
            }
            drawPath(path = body, color = glyphColor)

            // Low speaker: single quiet arc; High speaker: twin crisp arcs
            drawArc(
                color = glyphColor,
                startAngle = -42f,
                sweepAngle = 84f,
                useCenter = false,
                topLeft = Offset(w * 0.44f, h * 0.33f),
                size = Size(w * 0.24f, h * 0.34f),
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
            if (isHigh) {
                drawArc(
                    color = glyphColor,
                    startAngle = -48f,
                    sweepAngle = 96f,
                    useCenter = false,
                    topLeft = Offset(w * 0.53f, h * 0.18f),
                    size = Size(w * 0.35f, h * 0.64f),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
            }
        }
    }
}
