package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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
    onOpenQuickControls: () -> Unit = {},
    staggerRevealNonce: Int = 0,
    liveTickerFlow: StateFlow<LiveTickerState>? = null,
    modifier: Modifier = Modifier
) {
    val elderlyMode = LocalElderlyReadingMode.current
    val animLevel = LocalAnimationLevel.current
    val isFridayToday = remember(state.todayIso) {
        DiyanetPrayerCalculator.nowInTurkey().get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
    }

    val showDaySwitcher = state.preferences.showHomeDaySwitcher
    val effectiveDayOffset = if (showDaySwitcher) state.selectedHomeDayOffset else 0

    val pagerState = rememberPagerState(
        initialPage = (effectiveDayOffset + 1).coerceIn(0, 2),
        pageCount = { 3 }
    )

    // Sync external offset changes (e.g. tapping Dün / Bugün / Yarın pill) -> HorizontalPager
    LaunchedEffect(effectiveDayOffset, showDaySwitcher) {
        val targetPage = (effectiveDayOffset + 1).coerceIn(0, 2)
        if (pagerState.currentPage != targetPage) {
            if (animLevel.allowsMotion && showDaySwitcher) {
                pagerState.animateScrollToPage(targetPage)
            } else {
                pagerState.scrollToPage(targetPage)
            }
        }
    }

    // Sync physical swipe gestures -> ViewModel offset (only when day switcher is enabled)
    LaunchedEffect(pagerState.settledPage, showDaySwitcher) {
        if (!showDaySwitcher) return@LaunchedEffect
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

    fun Modifier.staggeredLift(progressProvider: () -> Float): Modifier = graphicsLayer {
        val p = progressProvider().coerceIn(0f, 1f)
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
            Column(modifier = Modifier.fillMaxSize()) {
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
                com.example.ui.components.HomePullUpQuickTriggerBar(
                    hasActiveMute = state.hasAnyTemporaryMute,
                    activeMuteLabel = state.activeMuteBadgeLabel,
                    onOpenQuickDrawer = onOpenQuickControls,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )
            }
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
                        .staggeredLift { heroReveal.value }
                )

                if (showDaySwitcher) {
                    HorizontalPager(
                        state = pagerState,
                        pageSpacing = 12.dp,
                        modifier = Modifier
                            .weight(0.53f)
                            .fillMaxHeight()
                            .staggeredLift { listReveal.value }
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
                } else {
                    IosGroupedPrayerCard(
                        dayTimes = state.todayTimes,
                        state = state,
                        isTodayPage = true,
                        isFridayBadgeDay = isFridayToday,
                        compact = rowCompact,
                        fillHeight = true,
                        onRowSingleTap = { emphasizeLongPressHint = true },
                        onRowLongPress = onConfigurePrayer,
                        modifier = Modifier
                            .weight(0.53f)
                            .fillMaxHeight()
                            .staggeredLift { listReveal.value }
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
                        modifier = Modifier.staggeredLift { heroReveal.value }
                    )

                    if (showDaySwitcher) {
                        HorizontalPager(
                            state = pagerState,
                            pageSpacing = 12.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .staggeredLift { listReveal.value }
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
                    } else {
                        IosGroupedPrayerCard(
                            dayTimes = state.todayTimes,
                            state = state,
                            isTodayPage = true,
                            isFridayBadgeDay = isFridayToday,
                            compact = rowCompact,
                            fillHeight = true,
                            onRowSingleTap = { emphasizeLongPressHint = true },
                            onRowLongPress = onConfigurePrayer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .staggeredLift { listReveal.value }
                        )
                    }

                    AnimatedContent(
                        targetState = emphasizeLongPressHint,
                        transitionSpec = {
                            if (!animLevel.allowsMotion) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                                fadeIn(tween(150)) togetherWith fadeOut(tween(110))
                            }
                        },
                        label = "home_footer_hint_swap"
                    ) { showHint ->
                        if (showHint) {
                            Text(
                                text = "Vakit ayarları için vakte basılı tutun",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = vakitSuccessGreen(),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_gesture_hint")
                            )
                        } else {
                            com.example.ui.components.HomePullUpQuickTriggerBar(
                                hasActiveMute = state.hasAnyTemporaryMute,
                                activeMuteLabel = state.activeMuteBadgeLabel,
                                onOpenQuickDrawer = onOpenQuickControls
                            )
                        }
                    }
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
    // Delegate liveTickerFlow straight into VakitHeroCard's isolated HeroLiveCountdownSlot
    // so the 664-line HeroCard container never recomposes every 1,000 ms.
    VakitHeroCard(
        city = state.selectedCity,
        todayTimes = state.todayTimes,
        displayedTimes = state.displayedHomeTimes,
        selectedDayOffset = state.selectedHomeDayOffset,
        showDaySwitcher = state.preferences.showHomeDaySwitcher,
        onSelectDayOffset = onSelectDayOffset,
        countdown = state.countdown,
        cachedOfflineDaysCount = state.cachedOfflineDaysCount,
        isSyncing = state.isSyncing,
        onSelectCityClick = onSelectCityClick,
        onSyncClick = onSyncClick,
        isMutedToday = state.isGloballyMuted,
        activeMuteBadgeLabel = state.activeMuteBadgeLabel,
        onToggleMuteToday = onToggleMuteToday,
        isRamadanToday = state.isRamadanToday,
        isFastingViewActive = state.isFastingViewActive,
        fastingCountdown = state.fastingCountdown,
        liveTickerFlow = liveTickerFlow,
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
    val animLevel = LocalAnimationLevel.current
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
                val isJustCalled = isTodayPage && state.countdown.recentlyCalledPrayer == type

                val animatedWeight by animateFloatAsState(
                    targetValue = if (isJustCalled) 1.42f else 1f,
                    animationSpec = if (animLevel.allowsRichMotion) {
                        spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                    } else if (animLevel.allowsMotion) {
                        tween(180)
                    } else {
                        snap()
                    },
                    label = "ios_row_weight_${type.key}"
                )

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
                    isJustCalled = isJustCalled,
                    compact = compact,
                    onSingleTap = { onRowSingleTap(type) },
                    onLongPress = { onRowLongPress(type) },
                    modifier = if (fillHeight) {
                        Modifier
                            .fillMaxWidth()
                            .weight(animatedWeight)
                    } else {
                        Modifier.fillMaxWidth()
                    }
                )

                if (index < entries.lastIndex) {
                    val nextEntryJustCalled = isTodayPage &&
                        state.countdown.recentlyCalledPrayer == entries[index + 1].first
                    HorizontalDivider(
                        modifier = Modifier.padding(
                            start = if (isJustCalled || nextEntryJustCalled) 16.dp else 52.dp,
                            end = 16.dp
                        ),
                        thickness = 0.5.dp,
                        color = if (isJustCalled || nextEntryJustCalled) {
                            (if (isDark) Color(0xFFF6C453) else Color(0xFFC27803)).copy(alpha = 0.28f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f)
                        }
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
    isJustCalled: Boolean,
    compact: Boolean,
    onSingleTap: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val animLevel = LocalAnimationLevel.current
    val isLightweight = com.example.ui.theme.LocalLightweightMode.current
    val isDark = LocalIsDarkTheme.current
    val green = vakitSuccessGreen()
    val suppressed = isGloballyMuted || isSkippedToday

    // Distinct warm luminous amber-gold accent exclusively for the 5-minute active prayer window
    val activeGold = if (isDark) Color(0xFFF6C453) else Color(0xFFB86E00)
    val activeGoldBadgeBg = if (isDark) Color(0xFFF6C453) else Color(0xFFC27803)
    val activeGoldBadgeFg = if (isDark) Color(0xFF1A1305) else Color.White
    val activeGoldWashBase = if (isDark) Color(0xFFF6C453) else Color(0xFFF5A623)

    // Minimalist breathing glow + subtle shimmer + live pulsing dot (read ONLY in drawBehind — zero recompositions)
    val breathPhaseState: State<Float>?
    val shimmerPhaseState: State<Float>?
    val dotPulsePhaseState: State<Float>?
    if (isJustCalled && animLevel.allowsRichMotion && !isLightweight) {
        val infinite = rememberInfiniteTransition(label = "just_called_${prayerType.key}")
        breathPhaseState = infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "just_called_breath"
        )
        shimmerPhaseState = infinite.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "just_called_shimmer"
        )
        dotPulsePhaseState = infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "just_called_dot_pulse"
        )
    } else {
        breathPhaseState = null
        shimmerPhaseState = null
        dotPulsePhaseState = null
    }

    val minRowHeight by animateDpAsState(
        targetValue = if (isJustCalled) (if (compact) 64.dp else 70.dp) else 48.dp,
        animationSpec = if (animLevel.allowsRichMotion) {
            spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
        } else if (animLevel.allowsMotion) {
            tween(180)
        } else {
            snap()
        },
        label = "ios_row_min_h_${prayerType.key}"
    )

    val verticalPad by animateDpAsState(
        targetValue = if (isJustCalled) (if (compact) 9.dp else 11.dp) else 4.dp,
        animationSpec = if (animLevel.allowsRichMotion) {
            spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
        } else {
            snap()
        },
        label = "ios_row_vpad_${prayerType.key}"
    )

    val rowBg by animateColorAsState(
        targetValue = when {
            isJustCalled -> activeGoldWashBase.copy(alpha = if (isDark) 0.14f else 0.13f)
            isNext -> green.copy(alpha = 0.09f)
            else -> Color.Transparent
        },
        animationSpec = tween(animLevel.duration(260, 100)),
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
        isJustCalled && config.alertMode == AlertMode.SOUND -> activeGold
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
            .heightIn(min = minRowHeight)
            .background(rowBg)
            .drawWithCache {
                val w = size.width
                val h = size.height
                if (!isJustCalled || w <= 1f || h <= 1f) {
                    onDrawBehind {}
                } else {
                    val baseGlowBrush = Brush.horizontalGradient(
                        colors = listOf(
                            activeGoldWashBase.copy(alpha = (if (isDark) 0.112f else 0.098f)),
                            activeGoldWashBase.copy(alpha = (if (isDark) 0.044f else 0.038f)),
                            Color.Transparent
                        ),
                        startX = 0f,
                        endX = w
                    )
                    val bandWidth = (w * 0.48f).coerceAtLeast(1f)
                    val shimmerBrush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            activeGoldWashBase.copy(alpha = if (isDark) 0.11f else 0.09f),
                            Color.Transparent
                        ),
                        startX = 0f,
                        endX = bandWidth
                    )
                    val barW = 3.5.dp.toPx()
                    val barInsetV = 7.dp.toPx()
                    val barHeight = (h - barInsetV * 2f).coerceAtLeast(8.dp.toPx())
                    val barCorner = CornerRadius(barW, barW)

                    onDrawBehind {
                        val breathVal = breathPhaseState?.value ?: 0.5f
                        val shimmerVal = shimmerPhaseState?.value ?: -1f

                        // Subtle breathing warm-gold ambient glow (zero per-frame Brush allocation)
                        drawRect(brush = baseGlowBrush, alpha = breathVal.coerceIn(0f, 1f))

                        // Soft traveling golden sheen translated on GPU
                        if (shimmerVal >= -0.35f) {
                            val leftOffset = w * shimmerVal - bandWidth * 0.5f
                            translate(left = leftOffset) {
                                drawRect(brush = shimmerBrush, size = Size(bandWidth, h))
                            }
                        }

                        // Crisp glowing leading vertical accent bar
                        drawRoundRect(
                            color = activeGold.copy(alpha = 0.78f + 0.22f * breathVal),
                            topLeft = Offset(0f, barInsetV),
                            size = Size(barW, barHeight),
                            cornerRadius = barCorner
                        )
                    }
                }
            }
            .combinedClickable(
                onClick = onSingleTap,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                },
                onLongClickLabel = "${prayerType.turkishName} seçeneklerini aç"
            )
            .padding(start = 16.dp, end = 16.dp, top = verticalPad, bottom = verticalPad)
            .testTag("prayer_row_${prayerType.key}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isJustCalled) {
            Box(
                modifier = Modifier
                    .size(if (compact) 30.dp else 32.dp)
                    .drawBehind {
                        val b = breathPhaseState?.value ?: 0.5f
                        drawCircle(
                            color = activeGoldWashBase.copy(alpha = (if (isDark) 0.18f else 0.16f) + 0.08f * b)
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(prayerIconRes(prayerType)),
                    contentDescription = null,
                    tint = activeGold,
                    modifier = Modifier.size(if (compact) 19.dp else 21.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
        } else {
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
        }

        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = when {
                        isJustCalled && compact -> 17.5.sp
                        isJustCalled -> 18.5.sp
                        compact -> 15.5.sp
                        else -> 16.5.sp
                    },
                    fontWeight = when {
                        isJustCalled -> FontWeight.Bold
                        isNext -> FontWeight.SemiBold
                        else -> FontWeight.Medium
                    },
                    letterSpacing = (-0.15).sp
                ),
                color = when {
                    isJustCalled -> MaterialTheme.colorScheme.onSurface
                    suppressed -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.56f)
                    else -> MaterialTheme.colorScheme.onSurface
                },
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
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .drawBehind {
                                    val pulse = dotPulsePhaseState?.value ?: 0f
                                    if (dotPulsePhaseState != null) {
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
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.1.sp
                            ),
                            color = activeGoldBadgeFg,
                            maxLines = 1
                        )
                    }
                }
            } else if (isSkippedToday) {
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
                fontSize = when {
                    isJustCalled && compact -> 21.5.sp
                    isJustCalled -> 23.sp
                    compact -> 18.5.sp
                    else -> 20.sp
                },
                fontWeight = when {
                    isJustCalled -> FontWeight.ExtraBold
                    isNext -> FontWeight.Bold
                    else -> FontWeight.SemiBold
                }
            ),
            color = when {
                isJustCalled -> activeGold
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
            modifier = Modifier.size(if (isJustCalled) 17.dp else 16.dp)
        )
    }
}
