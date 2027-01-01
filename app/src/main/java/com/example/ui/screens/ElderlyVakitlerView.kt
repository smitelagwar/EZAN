package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.AlertMode
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.ui.LiveTickerState
import com.example.ui.VakitUiState
import com.example.ui.components.VakitBrandColors
import com.example.ui.components.prayerIconRes
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.TabularTimeStyle
import kotlinx.coroutines.flow.StateFlow

/**
 * Purpose-built simplified Home experience for Büyük Yazı (Kolay Okuma) mode.
 * Strips away dense micro-badges and secondary clutter in favor of giant tabular numerals,
 * high-contrast borders, unmistakable Turkish quick actions, Dün / Bugün / Yarın switching,
 * and spacious scrollable rows that never clip even at large Android system font scales.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ElderlyVakitlerView(
    state: VakitUiState,
    entries: List<Pair<PrayerType, String>>,
    isFridayToday: Boolean,
    onOpenCityPicker: () -> Unit,
    onToggleMuteToday: () -> Unit,
    onOpenMuteMenu: () -> Unit = onToggleMuteToday,
    onSelectHomeDayOffset: (Int) -> Unit = {},
    onCycleAlertMode: (PrayerType) -> Unit,
    onConfigurePrayer: (PrayerType) -> Unit,
    liveTickerFlow: StateFlow<LiveTickerState>? = null,
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    val haptic = LocalHapticFeedback.current
    val preReminderEnabled = state.preferences.preReminderEnabled
    val showDaySwitcher = state.preferences.showHomeDaySwitcher
    val isTodaySelected = !showDaySwitcher || state.selectedHomeDayOffset == 0

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("elderly_vakitler_view"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Giant Ultra-Clean Hero Card
        item(key = "elderly_hero") {
            ElderlyHeroCard(
                state = state,
                liveTickerFlow = liveTickerFlow,
                green = green,
                onOpenCityPicker = onOpenCityPicker
            )
        }

        // 2. High-Contrast Quick Action: Change City (Silencing lives exclusively in Susturma Seçenekleri)
        item(key = "elderly_quick_actions") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.6.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(role = Role.Button, onClick = onOpenCityPicker)
                    .testTag("elderly_change_city_btn")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_vakit_pin),
                        contentDescription = null,
                        tint = green,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Şehir Değiştir",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 3. Optional Giant High-Contrast Dün / Bugün / Yarın Switcher
        if (showDaySwitcher) {
            item(key = "elderly_day_switcher") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val options = listOf(
                        Triple(-1, "Dün", "day_switch_yesterday"),
                        Triple(0, "Bugün", "day_switch_today"),
                        Triple(1, "Yarın", "day_switch_tomorrow")
                    )
                    options.forEach { (offsetVal, label, tag) ->
                        val selected = state.selectedHomeDayOffset == offsetVal
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) green else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                width = 1.6.dp,
                                color = if (selected) green else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 54.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(role = Role.Button) { onSelectHomeDayOffset(offsetVal) }
                                .testTag(tag)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Clear Section Title
        item(key = "elderly_list_header") {
            val sectionTitle = when (state.selectedHomeDayOffset) {
                -1 -> "Dünün Vakitleri · ${state.displayedHomeTimes.gregorianDisplay}"
                1 -> "Yarının Vakitleri · ${state.displayedHomeTimes.gregorianDisplay}"
                else -> "Bugünün Vakitleri"
            }
            Text(
                text = sectionTitle,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp)
            )
        }

        // 5. Spacious, Decluttered Prayer Rows (never squished or truncated)
        items(
            items = entries,
            key = { (type, _) -> "elderly_row_${type.key}" }
        ) { (type, timeStr) ->
            val config = state.preferences.alertConfigs[type] ?: PrayerAlertConfig(type)
            val isSkippedToday = isTodaySelected && state.preferences.isPrayerSkippedToday(type, state.todayIso)
            ElderlyPrayerRowCard(
                prayerType = type,
                timeDisplay = timeStr,
                config = config,
                preReminderEnabled = preReminderEnabled,
                isMutedToday = isTodaySelected && state.isGloballyMuted,
                isSkippedToday = isSkippedToday,
                isFastingViewActive = state.isFastingViewActive,
                isFridayBadge = isFridayToday && type == PrayerType.OGLE,
                isNext = isTodaySelected && state.countdown.nextPrayer == type,
                isJustCalled = isTodaySelected && state.countdown.recentlyCalledPrayer == type,
                green = green,
                onClick = { onConfigurePrayer(type) },
                onQuickToggleAlert = { onCycleAlertMode(type) }
            )
        }

        item(key = "elderly_bottom_spacer") {
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun ElderlyHeroCard(
    state: VakitUiState,
    liveTickerFlow: StateFlow<LiveTickerState>?,
    green: Color,
    onOpenCityPicker: () -> Unit
) {
    val ticker = if (liveTickerFlow != null) {
        liveTickerFlow.collectAsStateWithLifecycle().value
    } else {
        null
    }
    val countdown = ticker?.countdown ?: state.countdown
    val fasting = if (ticker != null) ticker.fastingCountdown else state.fastingCountdown
    val showFasting = state.isFastingViewActive && fasting != null

    val targetCaption = if (showFasting && fasting != null) {
        if (fasting.isIftarTarget) "İFTARA KALAN SÜRE" else "SAHURA KALAN SÜRE"
    } else {
        "SIRADAKİ VAKİT"
    }
    val targetTitleAndTime = if (showFasting && fasting != null) {
        "${fasting.targetTitle} · ${fasting.targetTime}"
    } else {
        "${countdown.nextPrayer.turkishName} · ${countdown.nextPrayerTime}"
    }
    val countdownText = if (showFasting && fasting != null) {
        fasting.formattedCountdown
    } else {
        countdown.formattedCountdown
    }
    val progress = if (showFasting && fasting != null) {
        fasting.periodProgress.coerceIn(0f, 1f)
    } else {
        countdown.periodProgress.coerceIn(0f, 1f)
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.8.dp, green.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("elderly_hero_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Location + Date (clean, unmistakable, zero micro-chips)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClick = onOpenCityPicker)
                    .padding(vertical = 2.dp)
                    .testTag("elderly_city_header"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_vakit_pin),
                    contentDescription = null,
                    tint = green,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.selectedCity.displayName,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = state.displayedHomeTimes.gregorianDisplay,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Giant High-Contrast Next Prayer + Countdown Block
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(green.copy(alpha = 0.13f))
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = targetCaption,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    ),
                    color = green
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = targetTitleAndTime,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = countdownText,
                    style = TabularTimeStyle.copy(
                        fontSize = 44.sp,
                        lineHeight = 50.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = green,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.coerceAtLeast(0.03f))
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(green)
                    )
                }
            }

            // Honest banner when any global temporary mute is active
            if (state.isGloballyMuted) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("elderly_muted_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_vakit_bell_off),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (state.isMutedToday) {
                                "Bugün tüm sesler kapalı · Yarın otomatik açılır"
                            } else {
                                "${state.activeMuteBadgeLabel ?: "Geçici sessiz"} · Süre dolunca otomatik açılır"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ElderlyPrayerRowCard(
    prayerType: PrayerType,
    timeDisplay: String,
    config: PrayerAlertConfig,
    preReminderEnabled: Boolean,
    isMutedToday: Boolean,
    isSkippedToday: Boolean,
    isFastingViewActive: Boolean,
    isFridayBadge: Boolean,
    isNext: Boolean,
    isJustCalled: Boolean,
    green: Color,
    onClick: () -> Unit,
    onQuickToggleAlert: () -> Unit
) {
    val animLevel = LocalAnimationLevel.current
    val isLightweight = com.example.ui.theme.LocalLightweightMode.current
    val isDark = LocalIsDarkTheme.current
    val haptic = LocalHapticFeedback.current
    val suppressed = isMutedToday || isSkippedToday

    val activeGold = if (isDark) Color(0xFFF6C453) else Color(0xFFB86E00)
    val activeGoldBadgeBg = if (isDark) Color(0xFFF6C453) else Color(0xFFC27803)
    val activeGoldBadgeFg = if (isDark) Color(0xFF1A1305) else Color.White
    val activeGoldWashBase = if (isDark) Color(0xFFF6C453) else Color(0xFFF5A623)

    // Read animation floats strictly in drawBehind -> zero 60Hz recompositions for ElderlyPrayerRowCard
    val breathState: androidx.compose.runtime.State<Float>?
    val dotPulseState: androidx.compose.runtime.State<Float>?
    if (isJustCalled && animLevel.allowsRichMotion && !isLightweight) {
        val infinite = rememberInfiniteTransition(label = "elderly_just_called_${prayerType.key}")
        breathState = infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "elderly_breath"
        )
        dotPulseState = infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "elderly_dot_pulse"
        )
    } else {
        breathState = null
        dotPulseState = null
    }

    val minCardHeight by animateDpAsState(
        targetValue = if (isJustCalled) 102.dp else 82.dp,
        animationSpec = if (animLevel.allowsRichMotion) {
            spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
        } else if (animLevel.allowsMotion) {
            tween(180)
        } else {
            snap()
        },
        label = "elderly_card_height"
    )

    val containerColor by animateColorAsState(
        targetValue = when {
            isJustCalled -> activeGoldWashBase.copy(alpha = if (isDark) 0.17f else 0.16f)
            isNext -> green.copy(alpha = 0.16f)
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = tween(animLevel.duration(220, 90)),
        label = "elderly_row_bg"
    )
    val borderStroke = when {
        isJustCalled -> BorderStroke(2.6.dp, activeGold.copy(alpha = 0.88f))
        isNext -> BorderStroke(2.2.dp, green)
        else -> BorderStroke(1.2.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    val preActiveOnly = config.alertMode == AlertMode.SILENT &&
        preReminderEnabled &&
        config.preReminderMinutes > 0

    val alertLabel = when {
        isSkippedToday -> "Atlandı"
        isMutedToday -> "Sessiz"
        config.alertMode == AlertMode.SOUND -> "Sesli"
        config.alertMode == AlertMode.VIBRATE -> "Titreşim"
        preActiveOnly -> "Ön Uyarı"
        else -> "Kapalı"
    }
    val alertIconRes = when {
        suppressed -> R.drawable.ic_vakit_bell_off
        config.alertMode == AlertMode.SOUND -> R.drawable.ic_vakit_bell
        config.alertMode == AlertMode.VIBRATE -> R.drawable.ic_vakit_vibrate
        preActiveOnly -> R.drawable.ic_vakit_clock
        else -> R.drawable.ic_vakit_bell_off
    }
    val alertBg = when {
        isSkippedToday -> VakitBrandColors.CoralStart.copy(alpha = 0.16f)
        isMutedToday -> MaterialTheme.colorScheme.surfaceContainerHigh
        isJustCalled && config.alertMode == AlertMode.SOUND -> activeGoldWashBase.copy(alpha = 0.22f)
        config.alertMode == AlertMode.SOUND -> green.copy(alpha = 0.18f)
        config.alertMode == AlertMode.VIBRATE || preActiveOnly -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val alertFg = when {
        isSkippedToday -> VakitBrandColors.CoralEnd
        isMutedToday -> MaterialTheme.colorScheme.onSurfaceVariant
        isJustCalled && config.alertMode == AlertMode.SOUND -> activeGold
        config.alertMode == AlertMode.SOUND -> green
        config.alertMode == AlertMode.VIBRATE || preActiveOnly -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val displayTitle = when {
        isFastingViewActive && prayerType == PrayerType.IMSAK -> "${prayerType.turkishName} · Sahur"
        isFastingViewActive && prayerType == PrayerType.AKSAM -> "${prayerType.turkishName} · İftar"
        isFridayBadge -> "${prayerType.turkishName} · Cuma"
        else -> prayerType.turkishName
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = borderStroke,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minCardHeight)
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                }
            )
            .testTag("prayer_row_${prayerType.key}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val b = breathState?.value ?: return@drawBehind
                    drawRect(color = activeGoldWashBase.copy(alpha = 0.06f * b))
                }
                .padding(horizontal = 14.dp, vertical = if (isJustCalled) 16.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(if (isJustCalled) 50.dp else 44.dp)
                    .background(
                        color = when {
                            isJustCalled -> activeGoldWashBase.copy(alpha = 0.26f)
                            isNext -> green.copy(alpha = 0.22f)
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        shape = RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(prayerIconRes(prayerType)),
                    contentDescription = null,
                    tint = when {
                        isJustCalled -> activeGold
                        isNext -> green
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.size(if (isJustCalled) 27.dp else 24.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = if (isJustCalled) 23.sp else 21.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isJustCalled) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = activeGoldBadgeBg,
                            modifier = Modifier.testTag("prayer_row_just_called_badge_${prayerType.key}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .drawBehind {
                                            val pulse = dotPulseState?.value
                                            if (pulse != null && animLevel.allowsRichMotion) {
                                                val ringR = size.minDimension * (0.5f + 0.9f * pulse)
                                                drawCircle(
                                                    color = activeGoldBadgeFg.copy(alpha = (1f - pulse) * 0.55f),
                                                    radius = ringR
                                                )
                                            }
                                            drawCircle(
                                                color = activeGoldBadgeFg,
                                                radius = size.minDimension * 0.42f
                                            )
                                        }
                                )
                                Text(
                                    text = stringResource(R.string.prayer_just_called_badge),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = activeGoldBadgeFg
                                )
                            }
                        }
                    } else if (isNext) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = green
                        ) {
                            Text(
                                text = "Sıradaki",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = timeDisplay,
                    style = TabularTimeStyle.copy(
                        fontSize = if (isJustCalled) 34.sp else 30.sp,
                        lineHeight = if (isJustCalled) 38.sp else 34.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = when {
                        isJustCalled -> activeGold
                        isNext -> green
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = alertBg,
                border = BorderStroke(1.2.dp, alertFg.copy(alpha = 0.4f)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "${prayerType.turkishName} ${stringResource(R.string.toggle_alert_cd)}",
                        onClick = onQuickToggleAlert
                    )
                    .testTag("toggle_alert_${prayerType.key}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(alertIconRes),
                        contentDescription = "${prayerType.turkishName} ${stringResource(R.string.toggle_alert_cd)}",
                        tint = alertFg,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = alertLabel,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = alertFg,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
