package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.example.ui.branding.logo_morph.PathMorphEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AlertMode
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.ui.VakitUiState
import com.example.ui.components.HeroDensity
import com.example.ui.components.VakitHeroCard
import com.example.ui.components.prayerIconRes
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.LocalElderlyReadingMode
import com.example.ui.theme.TabularTimeStyle

@Composable
fun VakitlerScreen(
    state: VakitUiState,
    onOpenCityPicker: () -> Unit,
    onSyncNow: () -> Unit,
    onToggleMuteToday: () -> Unit,
    onToggleFastingQuickView: () -> Unit,
    onCycleAlertMode: (PrayerType) -> Unit,
    onConfigurePrayer: (PrayerType) -> Unit,
    staggerRevealNonce: Int = 0,
    modifier: Modifier = Modifier
) {
    val entries = state.todayTimes.orderedEntries()
    val preReminderEnabled = state.preferences.preReminderEnabled
    val elderlyMode = LocalElderlyReadingMode.current
    val animLevel = LocalAnimationLevel.current
    val isFridayToday = com.example.domain.DiyanetPrayerCalculator.nowInTurkey()
        .get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.FRIDAY

    // Phase 4C Staggered Lift after Grand Finale curtain reveal (Section 5.2):
    // 220ms Hero Card, 360ms + index*30ms for 6 prayer rows (+20dp -> 0, alpha 0 -> 1)
    val heroReveal = remember { Animatable(if (staggerRevealNonce > 0 && animLevel.allowsRichMotion) 0f else 1f) }
    val rowReveals = remember {
        List(PrayerType.entries.size) {
            Animatable(if (staggerRevealNonce > 0 && animLevel.allowsRichMotion) 0f else 1f)
        }
    }

    LaunchedEffect(staggerRevealNonce, animLevel) {
        if (staggerRevealNonce <= 0 || !animLevel.allowsRichMotion) {
            heroReveal.snapTo(1f)
            rowReveals.forEach { it.snapTo(1f) }
            return@LaunchedEffect
        }
        heroReveal.snapTo(0f)
        rowReveals.forEach { it.snapTo(0f) }

        launch {
            delay(220L)
            heroReveal.animateTo(1f, tween(durationMillis = 300, easing = PathMorphEngine.FinalSealEasing))
        }
        rowReveals.forEachIndexed { idx, anim ->
            launch {
                delay(360L + idx * 30L)
                anim.animateTo(1f, tween(durationMillis = 260, easing = PathMorphEngine.FinalSealEasing))
            }
        }
    }

    fun Modifier.staggeredLift(progress: Float): Modifier = graphicsLayer {
        val p = progress.coerceIn(0f, 1f)
        alpha = p
        translationY = 20.dp.toPx() * (1f - p)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("vakitler_list")
    ) {
        val availWidth = maxWidth
        val availHeight = maxHeight

        // Wide / Landscape / Foldable / Tablet -> Side-by-side zero-scroll two-pane layout
        val isTwoPaneLandscape = (availWidth >= 600.dp && availWidth > availHeight) ||
            (availWidth >= 540.dp && availHeight < 500.dp)

        if (elderlyMode) {
            ElderlyVakitlerView(
                state = state,
                entries = entries,
                isFridayToday = isFridayToday,
                onOpenCityPicker = onOpenCityPicker,
                onToggleMuteToday = onToggleMuteToday,
                onCycleAlertMode = onCycleAlertMode,
                onConfigurePrayer = onConfigurePrayer,
                modifier = Modifier.fillMaxSize()
            )
        } else if (isTwoPaneLandscape) {
            val heroDensity = if (availHeight < 420.dp) HeroDensity.COMPACT else HeroDensity.STANDARD
            val rowCompact = availHeight < 440.dp
            val rowGap = if (rowCompact) 5.dp else 7.dp

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VakitHeroCard(
                    city = state.selectedCity,
                    todayTimes = state.todayTimes,
                    countdown = state.countdown,
                    cachedOfflineDaysCount = state.cachedOfflineDaysCount,
                    isSyncing = state.isSyncing,
                    onSelectCityClick = onOpenCityPicker,
                    onSyncClick = onSyncNow,
                    isMutedToday = state.isMutedToday,
                    onToggleMuteToday = onToggleMuteToday,
                    isRamadanToday = state.isRamadanToday,
                    isFastingViewActive = state.isFastingViewActive,
                    fastingCountdown = state.fastingCountdown,
                    onToggleFastingQuickView = onToggleFastingQuickView,
                    density = heroDensity,
                    fillHeight = true,
                    modifier = Modifier
                        .weight(0.47f)
                        .fillMaxHeight()
                        .staggeredLift(heroReveal.value)
                )

                Column(
                    modifier = Modifier
                        .weight(0.53f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(rowGap)
                ) {
                    entries.forEachIndexed { index, (type, timeStr) ->
                        val config = state.preferences.alertConfigs[type] ?: PrayerAlertConfig(type)
                        val rowProg = rowReveals.getOrNull(index)?.value ?: 1f
                        PrayerTimeRowCard(
                            prayerType = type,
                            timeDisplay = timeStr,
                            config = config,
                            preReminderEnabled = preReminderEnabled,
                            isMutedToday = state.isMutedToday,
                            isFastingViewActive = state.isFastingViewActive,
                            isFridayBadge = isFridayToday && type == PrayerType.OGLE,
                            isNext = state.countdown.nextPrayer == type,
                            isCurrent = state.countdown.currentPeriod == type,
                            compact = rowCompact,
                            onClick = { onConfigurePrayer(type) },
                            onQuickToggleAlert = { onCycleAlertMode(type) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .staggeredLift(rowProg)
                        )
                    }
                }
            }
        } else {
            val heroDensity = when {
                elderlyMode && availHeight < 760.dp -> HeroDensity.COMPACT
                availHeight < 630.dp -> HeroDensity.COMPACT
                availHeight < 790.dp -> HeroDensity.STANDARD
                else -> HeroDensity.SPACIOUS
            }
            val rowCompact = availHeight < 670.dp
            val outerVerticalPad = if (availHeight < 630.dp) 8.dp else 12.dp
            val outerHorizontalPad = if (availWidth < 360.dp) 12.dp else 16.dp
            val rowGap = when {
                availHeight < 610.dp -> 5.dp
                availHeight < 730.dp -> 6.dp
                else -> 7.dp
            }
            val requiresTinyWindowFallback = availHeight < 500.dp

            if (requiresTinyWindowFallback) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = outerHorizontalPad, vertical = outerVerticalPad),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VakitHeroCard(
                        city = state.selectedCity,
                        todayTimes = state.todayTimes,
                        countdown = state.countdown,
                        cachedOfflineDaysCount = state.cachedOfflineDaysCount,
                        isSyncing = state.isSyncing,
                        onSelectCityClick = onOpenCityPicker,
                        onSyncClick = onSyncNow,
                        isMutedToday = state.isMutedToday,
                        onToggleMuteToday = onToggleMuteToday,
                        isRamadanToday = state.isRamadanToday,
                        isFastingViewActive = state.isFastingViewActive,
                        fastingCountdown = state.fastingCountdown,
                        onToggleFastingQuickView = onToggleFastingQuickView,
                        density = HeroDensity.COMPACT
                    )
                    entries.forEach { (type, timeStr) ->
                        val config = state.preferences.alertConfigs[type] ?: PrayerAlertConfig(type)
                        PrayerTimeRowCard(
                            prayerType = type,
                            timeDisplay = timeStr,
                            config = config,
                            preReminderEnabled = preReminderEnabled,
                            isMutedToday = state.isMutedToday,
                            isFastingViewActive = state.isFastingViewActive,
                            isFridayBadge = isFridayToday && type == PrayerType.OGLE,
                            isNext = state.countdown.nextPrayer == type,
                            isCurrent = state.countdown.currentPeriod == type,
                            compact = true,
                            onClick = { onConfigurePrayer(type) },
                            onQuickToggleAlert = { onCycleAlertMode(type) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = outerHorizontalPad, vertical = outerVerticalPad),
                    verticalArrangement = Arrangement.spacedBy(if (rowCompact) 8.dp else 10.dp)
                ) {
                    VakitHeroCard(
                        city = state.selectedCity,
                        todayTimes = state.todayTimes,
                        countdown = state.countdown,
                        cachedOfflineDaysCount = state.cachedOfflineDaysCount,
                        isSyncing = state.isSyncing,
                        onSelectCityClick = onOpenCityPicker,
                        onSyncClick = onSyncNow,
                        isMutedToday = state.isMutedToday,
                        onToggleMuteToday = onToggleMuteToday,
                        isRamadanToday = state.isRamadanToday,
                        isFastingViewActive = state.isFastingViewActive,
                        fastingCountdown = state.fastingCountdown,
                        onToggleFastingQuickView = onToggleFastingQuickView,
                        density = heroDensity,
                        modifier = Modifier.staggeredLift(heroReveal.value)
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(rowGap)
                    ) {
                        entries.forEachIndexed { index, (type, timeStr) ->
                            val config = state.preferences.alertConfigs[type] ?: PrayerAlertConfig(type)
                            val rowProg = rowReveals.getOrNull(index)?.value ?: 1f
                            PrayerTimeRowCard(
                                prayerType = type,
                                timeDisplay = timeStr,
                                config = config,
                                preReminderEnabled = preReminderEnabled,
                                isMutedToday = state.isMutedToday,
                                isFastingViewActive = state.isFastingViewActive,
                                isFridayBadge = isFridayToday && type == PrayerType.OGLE,
                                isNext = state.countdown.nextPrayer == type,
                                isCurrent = state.countdown.currentPeriod == type,
                                compact = rowCompact,
                                onClick = { onConfigurePrayer(type) },
                                onQuickToggleAlert = { onCycleAlertMode(type) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .staggeredLift(rowProg)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrayerTimeRowCard(
    prayerType: PrayerType,
    timeDisplay: String,
    config: PrayerAlertConfig,
    preReminderEnabled: Boolean,
    isMutedToday: Boolean,
    isFastingViewActive: Boolean,
    isFridayBadge: Boolean,
    isNext: Boolean,
    isCurrent: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    onQuickToggleAlert: () -> Unit,
    modifier: Modifier = Modifier
) {
    val elderlyMode = LocalElderlyReadingMode.current
    val animLevel = LocalAnimationLevel.current
    val green = vakitSuccessGreen()

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && animLevel.allowsRichMotion) 0.985f else 1f,
        animationSpec = if (animLevel.allowsRichMotion) {
            spring(stiffness = Spring.StiffnessMedium)
        } else {
            tween(0)
        },
        label = "prayer_row_press"
    )

    val containerColor by animateColorAsState(
        targetValue = when {
            isNext -> green.copy(alpha = if (elderlyMode) 0.16f else 0.11f)
            isCurrent -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = tween(animLevel.duration(260)),
        label = "prayer_row_bg"
    )

    val borderStroke = when {
        isNext -> BorderStroke(if (elderlyMode) 1.8.dp else 1.25.dp, green.copy(alpha = 0.72f))
        isCurrent -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        else -> BorderStroke(
            if (elderlyMode) 1.1.dp else 0.85.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (elderlyMode) 0.9f else 0.65f)
        )
    }

    val preActiveOnly = config.alertMode == AlertMode.SILENT &&
        preReminderEnabled &&
        config.preReminderMinutes > 0
    val alertIconRes = when {
        isMutedToday -> R.drawable.ic_vakit_bell_off
        config.alertMode == AlertMode.SOUND -> R.drawable.ic_vakit_bell
        config.alertMode == AlertMode.VIBRATE -> R.drawable.ic_vakit_vibrate
        preActiveOnly -> R.drawable.ic_vakit_clock
        else -> R.drawable.ic_vakit_bell_off
    }
    val alertTint by animateColorAsState(
        targetValue = when {
            isMutedToday -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            config.alertMode == AlertMode.SOUND -> green
            config.alertMode == AlertMode.VIBRATE || preActiveOnly -> MaterialTheme.colorScheme.secondary
            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (elderlyMode) 0.7f else 0.45f)
        },
        animationSpec = tween(animLevel.duration(200)),
        label = "prayer_alert_tint"
    )

    val cornerRadius = if (compact) 15.dp else 18.dp
    val iconBoxSize = if (compact) 34.dp else 38.dp
    val iconSize = if (compact) 18.dp else 19.dp
    val timeFontSize = when {
        elderlyMode && compact -> 22.sp
        elderlyMode -> 25.sp
        compact -> 18.sp
        else -> 20.sp
    }

    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = borderStroke,
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(RoundedCornerShape(cornerRadius))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .testTag("prayer_row_${prayerType.key}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(iconBoxSize)
                    .background(
                        color = if (isNext) {
                            green.copy(alpha = 0.18f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        shape = RoundedCornerShape(if (compact) 10.dp else 11.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(prayerIconRes(prayerType)),
                    contentDescription = null,
                    tint = if (isNext) green else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                    modifier = Modifier.size(iconSize)
                )
            }

            Spacer(modifier = Modifier.width(11.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val displayTitle = when {
                        isFastingViewActive && prayerType == PrayerType.IMSAK -> "${prayerType.turkishName} · Sahur"
                        isFastingViewActive && prayerType == PrayerType.AKSAM -> "${prayerType.turkishName} · İftar"
                        isFridayBadge -> "${prayerType.turkishName} · Cuma"
                        else -> prayerType.turkishName
                    }
                    Text(
                        text = displayTitle,
                        style = when {
                            elderlyMode && compact -> MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            elderlyMode -> MaterialTheme.typography.titleLarge.copy(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                            compact -> MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp)
                            else -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium)
                        },
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    if (isNext) {
                        Spacer(modifier = Modifier.width(7.dp))
                        Surface(
                            shape = CircleShape,
                            color = green
                        ) {
                            Text(
                                text = "Sıradaki",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = if (elderlyMode) 11.sp else 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = androidx.compose.ui.graphics.Color.White,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                            )
                        }
                    } else if (isCurrent) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(MaterialTheme.colorScheme.secondary, CircleShape)
                        )
                    }
                }
                Text(
                    text = if (isMutedToday && config.hasAnyAlert(preReminderEnabled)) {
                        "Bugünlük sessizde"
                    } else {
                        config.summaryLabel(preReminderEnabled)
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = when {
                            elderlyMode && compact -> 12.sp
                            elderlyMode -> 13.sp
                            compact -> 11.sp
                            else -> 12.sp
                        },
                        lineHeight = when {
                            elderlyMode && compact -> 14.sp
                            elderlyMode -> 16.sp
                            compact -> 13.sp
                            else -> 15.sp
                        },
                        fontWeight = if (elderlyMode) FontWeight.Medium else FontWeight.Normal
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Text(
                text = timeDisplay,
                style = TabularTimeStyle.copy(
                    fontSize = timeFontSize,
                    fontWeight = if (elderlyMode || isNext) FontWeight.Bold else FontWeight.SemiBold
                ),
                color = if (isNext) green else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )

            IconButton(
                onClick = onQuickToggleAlert,
                modifier = Modifier.testTag("toggle_alert_${prayerType.key}")
            ) {
                Icon(
                    painter = painterResource(alertIconRes),
                    contentDescription = "${prayerType.turkishName} ${stringResource(R.string.toggle_alert_cd)}",
                    tint = alertTint,
                    modifier = Modifier.size(if (compact) 19.dp else 20.dp)
                )
            }
        }
    }
}
