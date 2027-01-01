package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ThemeMode
import com.example.ui.VakitUiState
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.LocalLightweightMode
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Telegram-style elastic pull-up gesture bar at the bottom of the Home screen.
 * Pulling upward past the threshold reveals a live circular progress pill with haptic snap
 * and opens the minimalist Quick Controls drawer on release (or on simple tap for accessibility).
 */
@Composable
fun HomePullUpQuickTriggerBar(
    hasActiveMute: Boolean,
    activeMuteLabel: String?,
    onOpenQuickDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val animLevel = LocalAnimationLevel.current
    val isLightweight = LocalLightweightMode.current
    val green = vakitSuccessGreen()
    val scope = rememberCoroutineScope()

    val thresholdPx = with(density) { 68.dp.toPx() }
    val maxLiftPx = with(density) { 40.dp.toPx() }
    val pullAnim = remember { Animatable(0f) }
    var rawPullPx by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var thresholdCrossed by remember { mutableStateOf(false) }

    // Derived boolean flips ONLY ONCE when crossing the threshold — zero recompositions per drag pixel!
    val isArmed by remember(thresholdPx) {
        androidx.compose.runtime.derivedStateOf {
            pullAnim.value >= thresholdPx
        }
    }

    LaunchedEffect(isArmed, isDragging) {
        if (isDragging && isArmed && !thresholdCrossed) {
            thresholdCrossed = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        } else if (!isArmed) {
            thresholdCrossed = false
        }
    }

    val pillColor by animateColorAsState(
        targetValue = when {
            isArmed -> green.copy(alpha = 0.18f)
            hasActiveMute -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f)
            else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
        },
        animationSpec = if (animLevel.allowsMotion) tween(140) else snap(),
        label = "quick_pull_pill_bg"
    )
    val accentTint by animateColorAsState(
        targetValue = when {
            isArmed -> green
            hasActiveMute -> MaterialTheme.colorScheme.tertiary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = if (animLevel.allowsMotion) tween(140) else snap(),
        label = "quick_pull_accent"
    )
    val pillScaleState = animateFloatAsState(
        targetValue = if (isArmed && animLevel.allowsRichMotion && !isLightweight) 1.05f else 1f,
        animationSpec = spring(dampingRatio = 0.64f, stiffness = 520f),
        label = "quick_pull_scale"
    )
    val triggerInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .pointerInput(thresholdPx) {
                detectVerticalDragGestures(
                    onDragStart = {
                        isDragging = true
                        rawPullPx = 0f
                        thresholdCrossed = false
                    },
                    onVerticalDrag = { change, dragAmount ->
                        if (dragAmount < 0f || rawPullPx > 0f) {
                            change.consume()
                            rawPullPx = (rawPullPx - dragAmount).coerceAtLeast(0f)
                            // Rubber-band elastic curve like Telegram's archive/quick pull
                            val damped = if (rawPullPx <= thresholdPx) {
                                rawPullPx
                            } else {
                                thresholdPx + sqrt((rawPullPx - thresholdPx) * 14f)
                            }
                            scope.launch { pullAnim.snapTo(damped) }
                        }
                    },
                    onDragEnd = {
                        val shouldOpen = pullAnim.value >= thresholdPx
                        isDragging = false
                        rawPullPx = 0f
                        thresholdCrossed = false
                        scope.launch {
                            if (animLevel.allowsMotion && !isLightweight) {
                                pullAnim.animateTo(
                                    0f,
                                    spring(dampingRatio = 0.70f, stiffness = 480f)
                                )
                            } else {
                                pullAnim.snapTo(0f)
                            }
                        }
                        if (shouldOpen) {
                            onOpenQuickDrawer()
                        }
                    },
                    onDragCancel = {
                        isDragging = false
                        rawPullPx = 0f
                        thresholdCrossed = false
                        scope.launch { pullAnim.snapTo(0f) }
                    }
                )
            }
            .clickable(
                interactionSource = triggerInteraction,
                indication = null,
                onClick = onOpenQuickDrawer
            )
            .testTag("home_quick_pull_handle"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = pillColor,
            border = BorderStroke(
                width = if (isArmed || hasActiveMute) 1.dp else 0.7.dp,
                color = accentTint.copy(alpha = if (isArmed) 0.55f else 0.25f)
            ),
            modifier = Modifier
                .vakitPressScale(triggerInteraction, pressedScale = 0.96f)
                .graphicsLayer {
                    val liftPx = (pullAnim.value * 0.42f).coerceAtMost(maxLiftPx)
                    translationY = -liftPx
                    val s = pillScaleState.value
                    scaleX = s
                    scaleY = s
                }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Live Telegram-style elastic progress ring rendered strictly in DrawScope
                Box(
                    modifier = Modifier.size(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(18.dp)) {
                        val stroke = 2.dp.toPx()
                        val clampedProgress = (pullAnim.value / thresholdPx).coerceIn(0f, 1f)
                        drawArc(
                            color = accentTint.copy(alpha = 0.20f),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                        if (clampedProgress > 0.02f) {
                            drawArc(
                                color = accentTint,
                                startAngle = -90f,
                                sweepAngle = 360f * clampedProgress,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                    }
                    Icon(
                        painter = painterResource(
                            if (isArmed) R.drawable.ic_vakit_check else R.drawable.ic_vakit_chevron_down
                        ),
                        contentDescription = null,
                        tint = accentTint,
                        modifier = Modifier
                            .size(10.dp)
                            .graphicsLayer {
                                val clamped = (pullAnim.value / thresholdPx).coerceIn(0f, 1f)
                                rotationZ = if (isArmed) 0f else 180f * (1f - clamped * 0.25f)
                            }
                    )
                }

                Text(
                    text = when {
                        isArmed -> "Bırakın · Hızlı Ayarlar"
                        isDragging -> "Hızlı ayarlar için yukarı çekin"
                        hasActiveMute && !activeMuteLabel.isNullOrBlank() -> "Hızlı Ayarlar · $activeMuteLabel"
                        else -> "Hızlı Ayarlar için yukarı çekin"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.sp,
                        fontWeight = if (isArmed || hasActiveMute) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = accentTint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Clean, minimalist Telegram/iOS-inspired Quick Controls bottom drawer pulled up from the Home screen.
 * Focused strictly on high-frequency controls: Silence options (today, 2h, skip next prayer),
 * Live Notification toggle, Large Text toggle, Theme quick cycle, and 1-tap Sync.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeQuickControlsSheet(
    state: VakitUiState,
    onDismiss: () -> Unit,
    onToggleMuteToday: () -> Unit,
    onToggleMuteTwoHours: (Boolean) -> Unit,
    onToggleSkipNextPrayer: (Boolean) -> Unit,
    onUnmuteAllTemporary: () -> Unit,
    onToggleLiveCountdownNotification: (Boolean) -> Unit,
    onToggleElderlyReadingMode: (Boolean) -> Unit,
    onCycleThemeMode: () -> Unit,
    onSyncNow: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val green = vakitSuccessGreen()
    val amber = MaterialTheme.colorScheme.tertiary
    val animLevel = LocalAnimationLevel.current

    val prefs = state.preferences
    val todayIso = state.todayIso
    val mutedToday = state.isMutedToday
    val timedMuteActive = prefs.isTimedMuteActive()
    val nextPrayer = state.countdown.nextPrayer
    val nextPrayerSkipped = prefs.isPrayerSkippedToday(nextPrayer, todayIso)
    val anyMuteActive = state.hasAnyTemporaryMute
    val muteBadge = state.activeMuteBadgeLabel

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.testTag("home_quick_controls_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Hızlı Ayarlar",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = CircleShape,
                    color = if (anyMuteActive) amber.copy(alpha = 0.16f) else green.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = if (anyMuteActive && !muteBadge.isNullOrBlank()) muteBadge else "Ezan Sesi Açık",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (anyMuteActive) amber else green,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("quick_drawer_status_pill")
                    )
                }
            }

            // Section 1: Silence Controls (Mandatory Core Focus)
            Text(
                text = "SUSTURMA",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickControlTile(
                    iconRes = R.drawable.ic_vakit_bell_off,
                    title = "Bugün",
                    subtitle = if (mutedToday) "Sessizde" else "Sustur",
                    active = mutedToday,
                    activeTint = amber,
                    onClick = onToggleMuteToday,
                    testTag = "quick_mute_today_btn",
                    modifier = Modifier.weight(1f)
                )
                QuickControlTile(
                    iconRes = R.drawable.ic_vakit_clock,
                    title = "2 Saat",
                    subtitle = if (timedMuteActive) "Aktif" else "Sustur",
                    active = timedMuteActive,
                    activeTint = amber,
                    onClick = { onToggleMuteTwoHours(!timedMuteActive) },
                    testTag = "quick_mute_2h_btn",
                    modifier = Modifier.weight(1f)
                )
                QuickControlTile(
                    iconRes = R.drawable.ic_vakit_alarm,
                    title = nextPrayer.turkishName,
                    subtitle = if (nextPrayerSkipped) "Atlandı" else "Atla",
                    active = nextPrayerSkipped,
                    activeTint = amber,
                    onClick = { onToggleSkipNextPrayer(!nextPrayerSkipped) },
                    testTag = "quick_skip_next_btn",
                    modifier = Modifier.weight(1f)
                )
            }

            AnimatedVisibility(
                visible = anyMuteActive,
                enter = if (animLevel.allowsMotion) expandVertically(tween(180)) + fadeIn(tween(140)) else fadeIn(snap()),
                exit = if (animLevel.allowsMotion) shrinkVertically(tween(150)) + fadeOut(tween(120)) else fadeOut(snap())
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = green.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, green.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onUnmuteAllTemporary)
                        .testTag("quick_unmute_all_btn")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_vakit_volume),
                            contentDescription = null,
                            tint = green,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Tüm Susturmaları Kaldır",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = green
                        )
                    }
                }
            }

            // Section 2: Compact Everyday Toggles (4 clean essentials)
            Text(
                text = "HIZLI KONTROLLER",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickCompactToggleCard(
                    iconRes = R.drawable.ic_vakit_sparkle,
                    title = "Canlı Bildirim",
                    valueLabel = if (prefs.liveCountdownNotificationEnabled) "Açık" else "Kapalı",
                    active = prefs.liveCountdownNotificationEnabled,
                    onClick = { onToggleLiveCountdownNotification(!prefs.liveCountdownNotificationEnabled) },
                    testTag = "quick_toggle_live_notif",
                    modifier = Modifier.weight(1f)
                )
                QuickCompactToggleCard(
                    iconRes = R.drawable.ic_vakit_text_size,
                    title = "Büyük Yazı",
                    valueLabel = if (prefs.elderlyReadingMode) "Açık" else "Standart",
                    active = prefs.elderlyReadingMode,
                    onClick = { onToggleElderlyReadingMode(!prefs.elderlyReadingMode) },
                    testTag = "quick_toggle_elderly",
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val themeLabel = when (prefs.themeMode) {
                    ThemeMode.DYNAMIC -> "Otomatik"
                    ThemeMode.LIGHT -> "Açık"
                    ThemeMode.DARK -> "Koyu"
                }
                QuickCompactToggleCard(
                    iconRes = R.drawable.ic_vakit_auto_theme,
                    title = "Tema",
                    valueLabel = themeLabel,
                    active = prefs.themeMode != ThemeMode.DYNAMIC,
                    onClick = onCycleThemeMode,
                    testTag = "quick_cycle_theme",
                    modifier = Modifier.weight(1f)
                )
                QuickCompactToggleCard(
                    iconRes = R.drawable.ic_vakit_reset,
                    title = "Vakitleri Yenile",
                    valueLabel = if (state.isSyncing) "Güncelleniyor..." else "Diyanet",
                    active = state.isSyncing,
                    onClick = {
                        onSyncNow()
                        onDismiss()
                    },
                    testTag = "quick_sync_now",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun QuickControlTile(
    iconRes: Int,
    title: String,
    subtitle: String,
    active: Boolean,
    activeTint: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val animLevel = LocalAnimationLevel.current
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (active) activeTint.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = if (animLevel.allowsMotion) tween(140) else snap(),
        label = "quick_tile_bg_$testTag"
    )
    val border by animateColorAsState(
        targetValue = if (active) activeTint.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
        animationSpec = if (animLevel.allowsMotion) tween(140) else snap(),
        label = "quick_tile_border_$testTag"
    )
    val iconTint by animateColorAsState(
        targetValue = if (active) activeTint else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = if (animLevel.allowsMotion) tween(140) else snap(),
        label = "quick_tile_tint_$testTag"
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bg,
        border = BorderStroke(if (active) 1.2.dp else 0.75.dp, border),
        modifier = modifier
            .heightIn(min = 80.dp)
            .vakitPressScale(interaction, pressedScale = 0.95f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = iconTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickCompactToggleCard(
    iconRes: Int,
    title: String,
    valueLabel: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (active) green.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = if (animLevel.allowsMotion) tween(140) else snap(),
        label = "quick_compact_bg_$testTag"
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) green.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
        animationSpec = if (animLevel.allowsMotion) tween(140) else snap(),
        label = "quick_compact_border_$testTag"
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(
            width = if (active) 1.dp else 0.75.dp,
            color = borderColor
        ),
        modifier = modifier
            .heightIn(min = 58.dp)
            .vakitPressScale(interaction, pressedScale = 0.96f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(
                        if (active) green.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainer,
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = if (active) green else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = valueLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                    color = if (active) green else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
