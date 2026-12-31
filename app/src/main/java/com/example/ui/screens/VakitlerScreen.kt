package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.AlertMode
import com.example.model.DailyPrayerTimes
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.ui.LiveTickerState
import com.example.ui.VakitUiState
import com.example.ui.branding.logo_morph.PathMorphEngine
import com.example.ui.components.HeroDensity
import com.example.ui.components.VakitBrandColors
import com.example.ui.components.VakitHeroCard
import com.example.ui.components.prayerIconRes
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.LocalElderlyReadingMode
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.TabularTimeStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Calendar

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VakitlerScreen(
    state: VakitUiState,
    onOpenCityPicker: () -> Unit,
    onSyncNow: () -> Unit,
    onToggleMuteToday: () -> Unit,
    onOpenMuteMenu: () -> Unit = onToggleMuteToday,
    onSelectHomeDayOffset: (Int) -> Unit = {},
    onToggleFastingQuickView: () -> Unit,
    onCycleAlertMode: (PrayerType) -> Unit,
    onConfigurePrayer: (PrayerType) -> Unit,
    staggerRevealNonce: Int = 0,
    liveTickerFlow: StateFlow<LiveTickerState>? = null,
    modifier: Modifier = Modifier
) {
    val elderlyMode = LocalElderlyReadingMode.current
    val animLevel = LocalAnimationLevel.current
    val isFridayToday = remember(state.todayIso) {
        DiyanetPrayerCalculator.nowInTurkey().get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
    }

    val pagerState = rememberPagerState(
        initialPage = (state.selectedHomeDayOffset + 1).coerceIn(0, 2),
        pageCount = { 3 }
    )

    // Sync external offset changes (e.g. tapping Dün / Bugün / Yarın pill) -> HorizontalPager
    LaunchedEffect(state.selectedHomeDayOffset) {
        val targetPage = (state.selectedHomeDayOffset + 1).coerceIn(0, 2)
        if (pagerState.currentPage != targetPage) {
            if (animLevel.allowsMotion) {
                pagerState.animateScrollToPage(targetPage)
            } else {
                pagerState.scrollToPage(targetPage)
            }
        }
    }

    // Sync physical swipe gestures -> ViewModel offset
    LaunchedEffect(pagerState.settledPage) {
        val newOffset = pagerState.settledPage - 1
        if (newOffset != state.selectedHomeDayOffset) {
            onSelectHomeDayOffset(newOffset)
        }
    }

    // Subtle whisper highlight when user casually single-taps a row
    var emphasizeLongPressHint by remember { mutableStateOf(false) }
    LaunchedEffect(emphasizeLongPressHint) {
        if (emphasizeLongPressHint) {
            delay(1800L)
            emphasizeLongPressHint = false
        }
    }

    // Staggered reveal after onboarding curtain
    val heroReveal = remember { Animatable(if (staggerRevealNonce > 0 && animLevel.allowsRichMotion) 0f else 1f) }
    val listReveal = remember { Animatable(if (staggerRevealNonce > 0 && animLevel.allowsRichMotion) 0f else 1f) }

    LaunchedEffect(staggerRevealNonce, animLevel) {
        if (staggerRevealNonce <= 0 || !animLevel.allowsRichMotion) {
            heroReveal.snapTo(1f)
            listReveal.snapTo(1f)
            return@LaunchedEffect
        }
        heroReveal.snapTo(0f)
        listReveal.snapTo(0f)
        launch {
            delay(180L)
            heroReveal.animateTo(1f, tween(durationMillis = 280, easing = PathMorphEngine.FinalSealEasing))
        }
        launch {
            delay(300L)
            listReveal.animateTo(1f, tween(durationMillis = 280, easing = PathMorphEngine.FinalSealEasing))
        }
    }

    fun Modifier.staggeredLift(progress: Float): Modifier = graphicsLayer {
        val p = progress.coerceIn(0f, 1f)
        alpha = p
        translationY = 18.dp.toPx() * (1f - p)
    }

    fun dayTimesForPage(page: Int): DailyPrayerTimes = when (page) {
        0 -> state.yesterdayTimes
        2 -> state.tomorrowTimes
        else -> state.todayTimes
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("vakitler_list")
    ) {
        val availWidth = maxWidth
        val availHeight = maxHeight

        val isTwoPaneLandscape = (availWidth >= 600.dp && availWidth > availHeight) ||
            (availWidth >= 540.dp && availHeight < 500.dp)

        if (elderlyMode) {
            ElderlyVakitlerView(
                state = state,
                entries = state.displayedHomeTimes.orderedEntries(),
                isFridayToday = isFridayToday && state.selectedHomeDayOffset == 0,
                onOpenCityPicker = onOpenCityPicker,
                onToggleMuteToday = onToggleMuteToday,
                onOpenMuteMenu = onOpenMuteMenu,
                onSelectHomeDayOffset = onSelectHomeDayOffset,
                onCycleAlertMode = onCycleAlertMode,
                onConfigurePrayer = onConfigurePrayer,
                liveTickerFlow = liveTickerFlow,
                modifier = Modifier.fillMaxSize()
            )
        } else if (isTwoPaneLandscape) {
            val heroDensity = if (availHeight < 420.dp) HeroDensity.COMPACT else HeroDensity.STANDARD
            val rowCompact = availHeight < 440.dp

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiveVakitHeroCard(
                    state = state,
                    liveTickerFlow = liveTickerFlow,
                    onSelectCityClick = onOpenCityPicker,
                    onSyncClick = onSyncNow,
                    onToggleMuteToday = onOpenMuteMenu,
                    onSelectDayOffset = onSelectHomeDayOffset,
                    onToggleFastingQuickView = onToggleFastingQuickView,
                    density = heroDensity,
                    fillHeight = true,
                    modifier = Modifier
                        .weight(0.47f)
                        .fillMaxHeight()
                        .staggeredLift(heroReveal.value)
                )

                HorizontalPager(
                    state = pagerState,
                    pageSpacing = 12.dp,
                    modifier = Modifier
                        .weight(0.53f)
                        .fillMaxHeight()
                        .staggeredLift(listReveal.value)
                        .testTag("home_day_pager")
                ) { page ->
                    val isTodayPage = page == 1
                    IosGroupedPrayerCard(
                        dayTimes = dayTimesForPage(page),
                        state = state,
                        isTodayPage = isTodayPage,
                        isFridayBadgeDay = isTodayPage && isFridayToday,
                        compact = rowCompact,
                        fillHeight = true,
                        onRowSingleTap = { emphasizeLongPressHint = true },
                        onRowLongPress = onConfigurePrayer,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        } else {
            val heroDensity = when {
                availHeight < 630.dp -> HeroDensity.COMPACT
                availHeight < 790.dp -> HeroDensity.STANDARD
                else -> HeroDensity.SPACIOUS
            }
            val rowCompact = availHeight < 670.dp
            val outerVerticalPad = if (availHeight < 630.dp) 8.dp else 12.dp
            val outerHorizontalPad = if (availWidth < 360.dp) 12.dp else 16.dp
            val requiresTinyWindowFallback = availHeight < 500.dp

            if (requiresTinyWindowFallback) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = outerHorizontalPad, vertical = outerVerticalPad),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiveVakitHeroCard(
                        state = state,
                        liveTickerFlow = liveTickerFlow,
                        onSelectCityClick = onOpenCityPicker,
                        onSyncClick = onSyncNow,
                        onToggleMuteToday = onOpenMuteMenu,
                        onSelectDayOffset = onSelectHomeDayOffset,
                        onToggleFastingQuickView = onToggleFastingQuickView,
                        density = HeroDensity.COMPACT
                    )
                    IosGroupedPrayerCard(
                        dayTimes = state.displayedHomeTimes,
                        state = state,
                        isTodayPage = state.selectedHomeDayOffset == 0,
                        isFridayBadgeDay = state.selectedHomeDayOffset == 0 && isFridayToday,
                        compact = true,
                        fillHeight = false,
                        onRowSingleTap = { emphasizeLongPressHint = true },
                        onRowLongPress = onConfigurePrayer,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = outerHorizontalPad, vertical = outerVerticalPad),
                    verticalArrangement = Arrangement.spacedBy(if (rowCompact) 10.dp else 12.dp)
                ) {
                    LiveVakitHeroCard(
                        state = state,
                        liveTickerFlow = liveTickerFlow,
                        onSelectCityClick = onOpenCityPicker,
                        onSyncClick = onSyncNow,
                        onToggleMuteToday = onOpenMuteMenu,
                        onSelectDayOffset = onSelectHomeDayOffset,
                        onToggleFastingQuickView = onToggleFastingQuickView,
                        density = heroDensity,
                        modifier = Modifier.staggeredLift(heroReveal.value)
                    )

                    HorizontalPager(
                        state = pagerState,
                        pageSpacing = 12.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .staggeredLift(listReveal.value)
                            .testTag("home_day_pager")
                    ) { page ->
                        val isTodayPage = page == 1
                        IosGroupedPrayerCard(
                            dayTimes = dayTimesForPage(page),
                            state = state,
                            isTodayPage = isTodayPage,
                            isFridayBadgeDay = isTodayPage && isFridayToday,
                            compact = rowCompact,
                            fillHeight = true,
                            onRowSingleTap = { emphasizeLongPressHint = true },
                            onRowLongPress = onConfigurePrayer,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    val hintColor by animateColorAsState(
                        targetValue = if (emphasizeLongPressHint) {
                            vakitSuccessGreen()
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f)
                        },
                        animationSpec = tween(animLevel.duration(220, 100)),
                        label = "long_press_hint_color"
                    )
                    Text(
                        text = if (emphasizeLongPressHint) {
                            "Ayarlar ve bugünlük atlama için vakte basılı tutun"
                        } else {
                            "Vakit ayarları için basılı tutun · Dün ve yarın için kaydırın"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = if (emphasizeLongPressHint) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = hintColor,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 2.dp)
                            .testTag("home_gesture_hint")
                    )
                }
            }
        }
    }
}

/**
 * Isolated recomposition scope for the 1-second live countdown ticker so only the Hero Card
 * redraws on every second tick while the prayer rows and navigation shell remain completely idle.
 */
@Composable
private fun LiveVakitHeroCard(
    state: VakitUiState,
    liveTickerFlow: StateFlow<LiveTickerState>?,
    onSelectCityClick: () -> Unit,
    onSyncClick: () -> Unit,
    onToggleMuteToday: () -> Unit,
    onSelectDayOffset: (Int) -> Unit,
    onToggleFastingQuickView: () -> Unit,
    density: HeroDensity,
    fillHeight: Boolean = false,
    modifier: Modifier = Modifier
) {
    val ticker = if (liveTickerFlow != null) {
        liveTickerFlow.collectAsStateWithLifecycle().value
    } else {
        null
    }
    val countdown = ticker?.countdown ?: state.countdown
    val fastingCountdown = if (ticker != null) ticker.fastingCountdown else state.fastingCountdown

    VakitHeroCard(
        city = state.selectedCity,
        todayTimes = state.todayTimes,
        displayedTimes = state.displayedHomeTimes,
        selectedDayOffset = state.selectedHomeDayOffset,
        onSelectDayOffset = onSelectDayOffset,
        countdown = countdown,
        cachedOfflineDaysCount = state.cachedOfflineDaysCount,
        isSyncing = state.isSyncing,
        onSelectCityClick = onSelectCityClick,
        onSyncClick = onSyncClick,
        isMutedToday = state.isGloballyMuted,
        activeMuteBadgeLabel = state.activeMuteBadgeLabel,
        onToggleMuteToday = onToggleMuteToday,
        isRamadanToday = state.isRamadanToday,
        isFastingViewActive = state.isFastingViewActive,
        fastingCountdown = fastingCountdown,
        onToggleFastingQuickView = onToggleFastingQuickView,
        density = density,
        fillHeight = fillHeight,
        modifier = modifier
    )
}

/**
 * Single Apple iOS-style grouped rounded container for all 6 prayer times with hairline inset dividers.
 * Eliminates visual noise (no stacked borders, no bulky icon boxes, no 6 separate bell buttons).
 * Long-pressing any row opens the unified PrayerAlertSheet containing ALL quick & sound options together.
 */
@Composable
private fun IosGroupedPrayerCard(
    dayTimes: DailyPrayerTimes,
    state: VakitUiState,
    isTodayPage: Boolean,
    isFridayBadgeDay: Boolean,
    compact: Boolean,
    fillHeight: Boolean,
    onRowSingleTap: (PrayerType) -> Unit,
    onRowLongPress: (PrayerType) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val entries = dayTimes.orderedEntries()
    val preReminderEnabled = state.preferences.preReminderEnabled
    val radius = if (compact) 20.dp else 22.dp

    Surface(
        shape = RoundedCornerShape(radius),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = if (isDark) null else BorderStroke(
            0.5.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
        ),
        modifier = modifier.clip(RoundedCornerShape(radius))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            entries.forEachIndexed { index, (type, timeStr) ->
                val config = state.preferences.alertConfigs[type] ?: PrayerAlertConfig(type)
                val isSkippedToday = isTodayPage && state.preferences.isPrayerSkippedToday(type, state.todayIso)
                val isGloballyMutedToday = isTodayPage && state.isGloballyMuted
                val isNext = isTodayPage && state.countdown.nextPrayer == type
                val isCurrent = isTodayPage && state.countdown.currentPeriod == type

                IosPrayerRow(
                    prayerType = type,
                    timeDisplay = timeStr,
                    config = config,
                    preReminderEnabled = preReminderEnabled,
                    isGloballyMuted = isGloballyMutedToday,
                    isSkippedToday = isSkippedToday,
                    isFastingViewActive = state.isFastingViewActive,
                    isFridayBadge = isFridayBadgeDay && type == PrayerType.OGLE,
                    isNext = isNext,
                    isCurrent = isCurrent,
                    compact = compact,
                    onSingleTap = { onRowSingleTap(type) },
                    onLongPress = { onRowLongPress(type) },
                    modifier = if (fillHeight) {
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    } else {
                        Modifier.fillMaxWidth()
                    }
                )

                if (index < entries.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 52.dp, end = 16.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IosPrayerRow(
    prayerType: PrayerType,
    timeDisplay: String,
    config: PrayerAlertConfig,
    preReminderEnabled: Boolean,
    isGloballyMuted: Boolean,
    isSkippedToday: Boolean,
    isFastingViewActive: Boolean,
    isFridayBadge: Boolean,
    isNext: Boolean,
    isCurrent: Boolean,
    compact: Boolean,
    onSingleTap: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val animLevel = LocalAnimationLevel.current
    val green = vakitSuccessGreen()
    val suppressed = isGloballyMuted || isSkippedToday

    val rowBg by animateColorAsState(
        targetValue = if (isNext) {
            green.copy(alpha = 0.09f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(animLevel.duration(220, 100)),
        label = "ios_row_bg_${prayerType.key}"
    )

    val preActiveOnly = config.alertMode == AlertMode.SILENT &&
        config.isPreReminderActive(preReminderEnabled)
    val statusIconRes = when {
        suppressed -> R.drawable.ic_vakit_bell_off
        config.alertMode == AlertMode.SOUND -> R.drawable.ic_vakit_bell
        config.alertMode == AlertMode.VIBRATE -> R.drawable.ic_vakit_vibrate
        preActiveOnly -> R.drawable.ic_vakit_clock
        else -> R.drawable.ic_vakit_bell_off
    }
    val statusTint = when {
        isSkippedToday -> VakitBrandColors.CoralEnd
        isGloballyMuted -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        config.alertMode == AlertMode.SOUND -> green.copy(alpha = if (isNext) 1f else 0.80f)
        config.alertMode == AlertMode.VIBRATE || preActiveOnly -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    }

    val displayTitle = when {
        isFastingViewActive && prayerType == PrayerType.IMSAK -> "${prayerType.turkishName} · Sahur"
        isFastingViewActive && prayerType == PrayerType.AKSAM -> "${prayerType.turkishName} · İftar"
        isFridayBadge -> "${prayerType.turkishName} · Cuma"
        else -> prayerType.turkishName
    }

    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .background(rowBg)
            .combinedClickable(
                onClick = onSingleTap,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                },
                onLongClickLabel = "${prayerType.turkishName} seçeneklerini aç"
            )
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 4.dp)
            .testTag("prayer_row_${prayerType.key}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(prayerIconRes(prayerType)),
            contentDescription = null,
            tint = when {
                isNext -> green
                suppressed -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
            },
            modifier = Modifier.size(if (compact) 18.dp else 19.dp)
        )

        Spacer(modifier = Modifier.width(16.dp))

        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = if (compact) 15.5.sp else 16.5.sp,
                    fontWeight = if (isNext) FontWeight.SemiBold else FontWeight.Medium,
                    letterSpacing = (-0.1).sp
                ),
                color = if (suppressed) {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.56f)
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (isSkippedToday) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = VakitBrandColors.CoralStart.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "Atlandı",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = VakitBrandColors.CoralEnd,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                    )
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
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                    )
                }
            } else if (isCurrent) {
                Spacer(modifier = Modifier.width(7.dp))
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.8f), CircleShape)
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Text(
            text = timeDisplay,
            style = TabularTimeStyle.copy(
                fontSize = if (compact) 18.5.sp else 20.sp,
                fontWeight = if (isNext) FontWeight.Bold else FontWeight.SemiBold
            ),
            color = when {
                isNext -> green
                suppressed -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.50f)
                else -> MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1
        )

        Spacer(modifier = Modifier.width(12.dp))

        Icon(
            painter = painterResource(statusIconRes),
            contentDescription = null,
            tint = statusTint,
            modifier = Modifier.size(16.dp)
        )
    }
}
