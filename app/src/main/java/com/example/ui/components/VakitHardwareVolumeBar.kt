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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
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
import kotlin.math.roundToInt

/**
 * Horizontal phone Control-Center / Volume-HUD style capsule slider (exact horizontal twin of the
 * vertical frosted-glass iOS / HyperOS volume slider).
 *
 * Visual details:
 * - Full-pill frosted translucent outer capsule (54.dp tall, full semicircular ends)
 * - Luminous white inner full-pill fill whose leading edge is a clean semicircle and whose base
 *   gently softens behind the crisp dark speaker glyph embedded inside the left end
 * - Zero step numbers ("6/7"), zero tick lines, zero external flanking buttons
 * - Buttery 1:1 finger tracking while dragging, snapping accurately to Android hardware volume
 *   steps with per-step haptic detents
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
    @Suppress("UNUSED_PARAMETER")
    decreaseButtonTestTag: String = "hardware_volume_minus",
    @Suppress("UNUSED_PARAMETER")
    increaseButtonTestTag: String = "hardware_volume_plus",
    previewButtonTestTag: String = "ezan_volume_test_btn"
) {
    val safeMaxSteps = maxSteps.coerceAtLeast(1)
    val currentStep = EzanAudioFocusPlayer.percentToHardwareStep(volumePercent, safeMaxSteps)
    val normalizedStep = if (safeMaxSteps > 1) {
        ((currentStep - 1).toFloat() / (safeMaxSteps - 1).toFloat()).coerceIn(0f, 1f)
    } else {
        1f
    }

    val isDark = forceObsidianDark || LocalIsDarkTheme.current
    val animLevel = LocalAnimationLevel.current
    val haptic = LocalHapticFeedback.current

    val accentColor = if (isDark) VakitBrandColors.EmeraldStart else MaterialTheme.colorScheme.primary
    val textPrimary = if (forceObsidianDark) VakitBrandColors.TextPrimary else MaterialTheme.colorScheme.onSurface
    val textSecondary = if (forceObsidianDark) VakitBrandColors.TextSecondary else MaterialTheme.colorScheme.onSurfaceVariant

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
    var dragNormalized by remember { mutableFloatStateOf(normalizedStep) }
    var trackWidthPx by remember { mutableFloatStateOf(0f) }
    var trackHeightPx by remember { mutableFloatStateOf(0f) }
    var lastHapticStep by remember { mutableIntStateOf(currentStep) }

    val targetProgress = if (isDragging) dragNormalized else normalizedStep

    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = when {
            !animLevel.allowsMotion -> snap()
            isDragging -> tween(durationMillis = 32)
            animLevel.allowsRichMotion -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
            else -> tween(durationMillis = 90)
        },
        label = "hud_volume_progress"
    )

    val capsuleScale by animateFloatAsState(
        targetValue = if (isDragging && animLevel.allowsRichMotion) 1.015f else 1f,
        animationSpec = if (animLevel.allowsRichMotion) {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        } else {
            snap()
        },
        label = "hud_volume_scale"
    )

    val showHeader = title.isNotBlank() || onPreviewClick != null
    val capsuleHorizontalPadding = if (showHeader) 16.dp else 0.dp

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
            Spacer(modifier = Modifier.height(if (onPreviewClick != null) 4.dp else 10.dp))
        }

        // Pure horizontal Control-Center frosted volume capsule (speaker embedded inside left cap)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = capsuleHorizontalPadding)
                .height(54.dp)
                .graphicsLayer {
                    scaleX = capsuleScale
                    scaleY = capsuleScale
                }
                .onSizeChanged {
                    trackWidthPx = it.width.toFloat()
                    trackHeightPx = it.height.toFloat()
                }
                .semantics {
                    val labelPrefix = title.ifBlank { "Ses seviyesi" }
                    contentDescription = "$labelPrefix, $safeMaxSteps adımdan $currentStep. adım"
                    stateDescription = "$currentStep / $safeMaxSteps"
                    setProgress { targetFraction ->
                        val frac = targetFraction.coerceIn(0f, 1f)
                        val mapped = if (latestMaxSteps > 1) {
                            (1 + (frac * (latestMaxSteps - 1)).roundToInt()).coerceIn(1, latestMaxSteps)
                        } else {
                            1
                        }
                        selectStep(mapped)
                        true
                    }
                }
                .pointerInput(safeMaxSteps) {
                    fun xToNorm(x: Float): Float {
                        val cap = trackHeightPx.coerceAtMost(trackWidthPx)
                        val usable = (trackWidthPx - cap).coerceAtLeast(1f)
                        return ((x - cap * 0.5f) / usable).coerceIn(0f, 1f)
                    }
                    fun normToStep(norm: Float): Int {
                        return if (latestMaxSteps > 1) {
                            (1 + (norm * (latestMaxSteps - 1)).roundToInt()).coerceIn(1, latestMaxSteps)
                        } else {
                            1
                        }
                    }
                    detectTapGestures { offset ->
                        if (trackWidthPx > 0f) {
                            val norm = xToNorm(offset.x)
                            val mapped = normToStep(norm)
                            lastHapticStep = mapped
                            selectStep(mapped)
                        }
                    }
                }
                .pointerInput(safeMaxSteps) {
                    fun xToNorm(x: Float): Float {
                        val cap = trackHeightPx.coerceAtMost(trackWidthPx)
                        val usable = (trackWidthPx - cap).coerceAtLeast(1f)
                        return ((x - cap * 0.5f) / usable).coerceIn(0f, 1f)
                    }
                    fun normToStep(norm: Float): Int {
                        return if (latestMaxSteps > 1) {
                            (1 + (norm * (latestMaxSteps - 1)).roundToInt()).coerceIn(1, latestMaxSteps)
                        } else {
                            1
                        }
                    }
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            lastHapticStep = latestStep
                            if (trackWidthPx > 0f) {
                                val norm = xToNorm(offset.x)
                                dragNormalized = norm
                                val mapped = normToStep(norm)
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
                                val norm = xToNorm(change.position.x)
                                dragNormalized = norm
                                val mapped = normToStep(norm)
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
                    .height(54.dp)
            ) {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@Canvas

                val radius = h * 0.5f
                val corner = CornerRadius(radius, radius)
                val outerPath = Path().apply {
                    addRoundRect(
                        RoundRect(
                            rect = Rect(0f, 0f, w, h),
                            cornerRadius = corner
                        )
                    )
                }

                // 1. Frosted translucent outer capsule track
                val trackBrush = if (isDark) {
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.14f),
                            Color.White.copy(alpha = 0.10f)
                        ),
                        startX = 0f,
                        endX = w
                    )
                } else {
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.09f),
                            Color.Black.copy(alpha = 0.065f)
                        ),
                        startX = 0f,
                        endX = w
                    )
                }
                drawRoundRect(
                    brush = trackBrush,
                    topLeft = Offset.Zero,
                    size = Size(w, h),
                    cornerRadius = corner
                )

                // 2. Luminous white full-pill active fill (soft translucent fade at icon base -> pure white dome)
                val minCapW = h.coerceAtMost(w)
                val fillW = (minCapW + (w - minCapW) * animatedProgress).coerceIn(minCapW, w)

                clipPath(outerPath) {
                    // Subtle elevation shadow under the white fill in light mode
                    if (!isDark) {
                        drawRoundRect(
                            color = Color.Black.copy(alpha = 0.07f),
                            topLeft = Offset(0f, 1.dp.toPx()),
                            size = Size(fillW, h),
                            cornerRadius = corner
                        )
                    }

                    val fillBrush = if (isDark) {
                        Brush.horizontalGradient(
                            0.0f to Color.White.copy(alpha = if (isDragging) 0.80f else 0.72f),
                            0.38f to Color.White.copy(alpha = if (isDragging) 0.97f else 0.94f),
                            1.0f to Color.White.copy(alpha = 0.99f),
                            startX = 0f,
                            endX = fillW.coerceAtLeast(1f)
                        )
                    } else {
                        Brush.horizontalGradient(
                            0.0f to Color.White.copy(alpha = 0.86f),
                            0.42f to Color.White.copy(alpha = 0.98f),
                            1.0f to Color.White,
                            startX = 0f,
                            endX = fillW.coerceAtLeast(1f)
                        )
                    }
                    drawRoundRect(
                        brush = fillBrush,
                        topLeft = Offset.Zero,
                        size = Size(fillW, h),
                        cornerRadius = corner
                    )
                }

                // 3. Delicate glass rim hairline around the full capsule
                val strokePx = 0.75.dp.toPx()
                drawRoundRect(
                    color = if (isDark) {
                        Color.White.copy(alpha = 0.11f)
                    } else {
                        Color.Black.copy(alpha = 0.07f)
                    },
                    topLeft = Offset(strokePx * 0.5f, strokePx * 0.5f),
                    size = Size((w - strokePx).coerceAtLeast(0f), (h - strokePx).coerceAtLeast(0f)),
                    cornerRadius = corner,
                    style = Stroke(width = strokePx)
                )

                // 4. Crisp dark outline speaker glyph centered inside the left circular end (just like the reference HUD)
                val iconSize = (22.dp.toPx()).coerceAtMost(minCapW * 0.52f)
                if (iconSize >= 6f) {
                    val cx = minCapW * 0.5f
                    val cy = h * 0.5f
                    val left = cx - iconSize * 0.5f
                    val top = cy - iconSize * 0.5f
                    val glyphColor = Color(0xFF14171A)
                    val glyphStroke = 1.75.dp.toPx()

                    val speakerBody = Path().apply {
                        moveTo(left + iconSize * 0.10f, top + iconSize * 0.37f)
                        lineTo(left + iconSize * 0.28f, top + iconSize * 0.37f)
                        lineTo(left + iconSize * 0.50f, top + iconSize * 0.19f)
                        lineTo(left + iconSize * 0.50f, top + iconSize * 0.81f)
                        lineTo(left + iconSize * 0.28f, top + iconSize * 0.63f)
                        lineTo(left + iconSize * 0.10f, top + iconSize * 0.63f)
                        close()
                    }
                    drawPath(
                        path = speakerBody,
                        color = glyphColor,
                        style = Stroke(
                            width = glyphStroke,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    // Dynamic sound wave arcs reflecting current volume level
                    if (animatedProgress > 0.08f) {
                        drawArc(
                            color = glyphColor,
                            startAngle = -42f,
                            sweepAngle = 84f,
                            useCenter = false,
                            topLeft = Offset(left + iconSize * 0.44f, top + iconSize * 0.32f),
                            size = Size(iconSize * 0.24f, iconSize * 0.36f),
                            style = Stroke(width = glyphStroke, cap = StrokeCap.Round)
                        )
                    }
                    if (animatedProgress > 0.52f) {
                        drawArc(
                            color = glyphColor,
                            startAngle = -48f,
                            sweepAngle = 96f,
                            useCenter = false,
                            topLeft = Offset(left + iconSize * 0.54f, top + iconSize * 0.17f),
                            size = Size(iconSize * 0.36f, iconSize * 0.66f),
                            style = Stroke(width = glyphStroke, cap = StrokeCap.Round)
                        )
                    }
                }
            }
        }
    }
}
