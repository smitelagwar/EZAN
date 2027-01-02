package com.example.ui.screens.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.alarm.LiveCapsulePlatformHelper
import com.example.alarm.LiveCapsuleVendor
import com.example.alarm.LiveCountdownNotificationHelper
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.LiveNotificationStyle
import com.example.model.PrayerType
import com.example.ui.VakitUiState
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.TabularTimeStyle
import java.util.Calendar
import java.util.Locale

/**
 * Bildirim Paneli customization page with a persistently pinned live preview dock so users
 * see every toggle and layout change in real time while scrolling through controls.
 */
@Composable
internal fun SettingsLiveNotificationPage(
    state: VakitUiState,
    onToggleLiveCountdownNotification: (Boolean) -> Unit,
    onSelectLiveNotificationStyle: (LiveNotificationStyle) -> Unit,
    onToggleLiveNotificationPromoted: (Boolean) -> Unit,
    onToggleLiveNotificationPinToTop: (Boolean) -> Unit = {},
    onToggleLiveNotificationShowCity: (Boolean) -> Unit,
    onToggleLiveNotificationShowNextTime: (Boolean) -> Unit,
    onToggleLiveNotificationShowQuickActions: (Boolean) -> Unit,
    onToggleLiveNotificationShowOnLockScreen: (Boolean) -> Unit,
    onOpenLiveUpdateSettings: () -> Unit,
    onPinMuteShortcut: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp

        if (isWideScreen) {
            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .weight(0.44f)
                        .fillMaxHeight()
                        .padding(start = SettingsGrid.ScreenHorizontal, top = 12.dp, end = 8.dp, bottom = 12.dp)
                ) {
                    SettingsSectionHeader("Önizleme")
                    LiveNotificationPreviewCard(
                        state = state,
                        modifier = Modifier.testTag("live_notif_preview_card")
                    )
                }

                LiveNotificationControlsList(
                    state = state,
                    onToggleLiveCountdownNotification = onToggleLiveCountdownNotification,
                    onSelectLiveNotificationStyle = onSelectLiveNotificationStyle,
                    onToggleLiveNotificationPromoted = onToggleLiveNotificationPromoted,
                    onToggleLiveNotificationPinToTop = onToggleLiveNotificationPinToTop,
                    onToggleLiveNotificationShowCity = onToggleLiveNotificationShowCity,
                    onToggleLiveNotificationShowNextTime = onToggleLiveNotificationShowNextTime,
                    onToggleLiveNotificationShowQuickActions = onToggleLiveNotificationShowQuickActions,
                    onToggleLiveNotificationShowOnLockScreen = onToggleLiveNotificationShowOnLockScreen,
                    onOpenLiveUpdateSettings = onOpenLiveUpdateSettings,
                    onPinMuteShortcut = onPinMuteShortcut,
                    modifier = Modifier
                        .weight(0.56f)
                        .fillMaxHeight()
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                // Pinned Live Preview Dock — stays fixed at top while controls below scroll
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        LiveNotificationPreviewCard(
                            state = state,
                            modifier = Modifier
                                .padding(
                                    start = SettingsGrid.ScreenHorizontal,
                                    end = SettingsGrid.ScreenHorizontal,
                                    top = 4.dp,
                                    bottom = 12.dp
                                )
                                .testTag("live_notif_preview_card")
                        )
                        HorizontalDivider(
                            thickness = 0.75.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        )
                    }
                }

                LiveNotificationControlsList(
                    state = state,
                    onToggleLiveCountdownNotification = onToggleLiveCountdownNotification,
                    onSelectLiveNotificationStyle = onSelectLiveNotificationStyle,
                    onToggleLiveNotificationPromoted = onToggleLiveNotificationPromoted,
                    onToggleLiveNotificationPinToTop = onToggleLiveNotificationPinToTop,
                    onToggleLiveNotificationShowCity = onToggleLiveNotificationShowCity,
                    onToggleLiveNotificationShowNextTime = onToggleLiveNotificationShowNextTime,
                    onToggleLiveNotificationShowQuickActions = onToggleLiveNotificationShowQuickActions,
                    onToggleLiveNotificationShowOnLockScreen = onToggleLiveNotificationShowOnLockScreen,
                    onOpenLiveUpdateSettings = onOpenLiveUpdateSettings,
                    onPinMuteShortcut = onPinMuteShortcut,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun LiveNotificationControlsList(
    state: VakitUiState,
    onToggleLiveCountdownNotification: (Boolean) -> Unit,
    onSelectLiveNotificationStyle: (LiveNotificationStyle) -> Unit,
    onToggleLiveNotificationPromoted: (Boolean) -> Unit,
    onToggleLiveNotificationPinToTop: (Boolean) -> Unit,
    onToggleLiveNotificationShowCity: (Boolean) -> Unit,
    onToggleLiveNotificationShowNextTime: (Boolean) -> Unit,
    onToggleLiveNotificationShowQuickActions: (Boolean) -> Unit,
    onToggleLiveNotificationShowOnLockScreen: (Boolean) -> Unit,
    onOpenLiveUpdateSettings: () -> Unit,
    onPinMuteShortcut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs = state.preferences
    val context = LocalContext.current
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val supportsAndroid16 = LiveCountdownNotificationHelper.supportsAndroid16LiveUpdates()
    val capsuleProfile = state.liveCapsuleProfile
    val isXiaomiDevice = state.isXiaomiHyperOsDevice ||
        capsuleProfile.vendor == LiveCapsuleVendor.XIAOMI_HYPEROS

    LazyColumn(
        modifier = modifier.testTag("settings_live_notification_page"),
        contentPadding = PaddingValues(
            horizontal = SettingsGrid.ScreenHorizontal,
            vertical = 14.dp
        ),
        verticalArrangement = Arrangement.spacedBy(SettingsGrid.GroupSpacing)
    ) {
        // 1. MASTER SWITCH + STYLE SELECTOR
        item(key = "live_notif_style_group") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Genel")
                SettingsGroupCard {
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_clock,
                        title = "Canlı Bildirim",
                        subtitle = "Bildirim panelinde kalan süreyi göster",
                        checked = prefs.liveCountdownNotificationEnabled,
                        onCheckedChange = onToggleLiveCountdownNotification,
                        switchTag = "live_notif_master_switch"
                    )

                    SettingsDivider(insetToText = true)

                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_pin,
                        title = "En Üstte Tut",
                        subtitle = if (prefs.liveNotificationPinToTop) {
                            "Bildirim listesinde ve kilit ekranında en üstte sabit kalır"
                        } else {
                            "Diğer bildirimlerle birlikte normal sırada görünür"
                        },
                        subtitleAccent = prefs.liveNotificationPinToTop,
                        checked = prefs.liveNotificationPinToTop,
                        onCheckedChange = onToggleLiveNotificationPinToTop,
                        switchTag = "live_pin_to_top_switch"
                    )

                    SettingsDivider(insetToText = false)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Görünüm",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        SettingsSegmentedControl(
                            labels = listOf("İlerleme", "Sade", "6 Vakit"),
                            selectedIndex = when (prefs.liveNotificationStyle) {
                                LiveNotificationStyle.PROGRESS -> 0
                                LiveNotificationStyle.COMPACT -> 1
                                LiveNotificationStyle.DAILY_SCHEDULE -> 2
                            },
                            onSelect = { idx ->
                                val next = when (idx) {
                                    1 -> LiveNotificationStyle.COMPACT
                                    2 -> LiveNotificationStyle.DAILY_SCHEDULE
                                    else -> LiveNotificationStyle.PROGRESS
                                }
                                onSelectLiveNotificationStyle(next)
                            },
                            testTags = listOf(
                                "live_style_progress",
                                "live_style_compact",
                                "live_style_daily_schedule"
                            )
                        )
                        AnimatedContent(
                            targetState = prefs.liveNotificationStyle,
                            transitionSpec = {
                                if (animLevel.allowsMotion) {
                                    fadeIn(tween(animLevel.duration(160))) togetherWith
                                        fadeOut(tween(animLevel.duration(120)))
                                } else {
                                    fadeIn(snap()) togetherWith fadeOut(snap())
                                }
                            },
                            label = "live_style_desc"
                        ) { style ->
                            Text(
                                text = style.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 2. CONTENT & LOCK SCREEN OPTIONS
        item(key = "live_notif_content_group") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("İçerik")
                SettingsGroupCard {
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_clock,
                        title = "Vakit Saati",
                        subtitle = "Sıradaki vaktin saatini ekler (örn. ${state.countdown.nextPrayerTime})",
                        checked = prefs.liveNotificationShowNextTime,
                        onCheckedChange = onToggleLiveNotificationShowNextTime,
                        switchTag = "live_show_next_time_switch"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_pin,
                        title = "Konum Adı",
                        subtitle = "Seçili şehir veya ilçeyi gösterir",
                        checked = prefs.liveNotificationShowCity,
                        onCheckedChange = onToggleLiveNotificationShowCity,
                        switchTag = "live_show_city_switch"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_bell_off,
                        title = "Hızlı Tuşlar",
                        subtitle = "Bildirime Sustur ve Kapat tuşlarını ekler",
                        checked = prefs.liveNotificationShowQuickActions,
                        onCheckedChange = onToggleLiveNotificationShowQuickActions,
                        switchTag = "live_show_quick_actions_switch"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_phone,
                        title = "Kilit Ekranı",
                        subtitle = "Telefon kilitliyken ekranda gösterir",
                        checked = prefs.liveNotificationShowOnLockScreen,
                        onCheckedChange = onToggleLiveNotificationShowOnLockScreen,
                        switchTag = "live_show_lockscreen_switch"
                    )
                }
            }
        }

        // 3. UNIVERSAL STATUS BAR LIVE CHIP & OEM CAPSULES (ANDROID 16 / NOW BAR / HYPER ISLAND / LIVE ALERTS / FLUID CLOUD / ORIGIN ISLAND / MAGIC CAPSULE)
        item(key = "live_notif_android16_group") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader(capsuleProfile.sectionHeader)
                SettingsGroupCard {
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_sparkle,
                        title = capsuleProfile.toggleTitle,
                        subtitle = if (prefs.liveNotificationStyle != LiveNotificationStyle.PROGRESS) {
                            "${capsuleProfile.featureName} kapsülünde kalan süreyi gösterir · Açıldığında İlerleme görünümüne geçer"
                        } else {
                            capsuleProfile.toggleActiveSubtitle
                        },
                        checked = prefs.liveNotificationPromotedEnabled,
                        onCheckedChange = onToggleLiveNotificationPromoted,
                        switchTag = "live_promoted_switch"
                    )

                    if (supportsAndroid16 && !state.canPostPromotedLiveUpdates) {
                        SettingsDivider(insetToText = true)
                        SettingsActionRow(
                            iconRes = R.drawable.ic_vakit_bell,
                            title = "Canlı Güncellemeler İzni",
                            subtitle = "${capsuleProfile.featureName} kapsülünün görünmesi için sistem ayarından Canlı Güncellemeler iznini açın",
                            onClick = onOpenLiveUpdateSettings,
                            testTag = "open_promoted_settings_button"
                        )
                    } else if (supportsAndroid16 && state.canPostPromotedLiveUpdates) {
                        SettingsDivider(insetToText = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_vakit_check),
                                contentDescription = null,
                                tint = green,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Android 16 Canlı Güncellemeler izni açık",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = green
                            )
                        }
                    }

                    if (isXiaomiDevice && state.canShowHyperOsFocus) {
                        SettingsDivider(insetToText = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_vakit_check),
                                contentDescription = null,
                                tint = green,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Hyper Island / Odak Bildirimleri açık",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = green
                            )
                        }
                    }

                    if (capsuleProfile.hasNativeOemCapsuleName) {
                        SettingsDivider(insetToText = true)
                        SettingsActionRow(
                            iconRes = R.drawable.ic_vakit_phone,
                            title = capsuleProfile.settingsButtonTitle,
                            subtitle = capsuleProfile.oemGuidanceNote,
                            onClick = {
                                if (isXiaomiDevice) {
                                    LiveCountdownNotificationHelper.openAppNotificationSettings(context)
                                } else {
                                    LiveCapsulePlatformHelper.openPromotedChannelSettings(context)
                                }
                            },
                            testTag = "open_oem_capsule_settings_button"
                        )
                    } else if (!supportsAndroid16) {
                        SettingsDivider(insetToText = true)
                        Text(
                            text = capsuleProfile.oemGuidanceNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(
                                horizontal = SettingsGrid.CardHorizontal,
                                vertical = 12.dp
                            )
                        )
                    }
                }
            }
        }

        item(key = "live_notif_footer") { SettingsFooterSpacer() }
    }
}

@Composable
private fun LiveNotificationPreviewCard(
    state: VakitUiState,
    modifier: Modifier = Modifier
) {
    val prefs = state.preferences
    val green = vakitSuccessGreen()
    val gold = MaterialTheme.colorScheme.secondary
    val animLevel = LocalAnimationLevel.current

    val targetLabel = LiveCountdownNotificationHelper.formatLiveTargetLabel(
        countdown = state.countdown,
        fastingCountdown = state.fastingCountdown,
        isFastingModeActive = state.isFastingViewActive
    )
    val nextClock = if (state.isFastingViewActive && state.fastingCountdown != null) {
        state.fastingCountdown.targetTime
    } else {
        state.countdown.nextPrayerTime
    }
    val chipText = LiveCountdownNotificationHelper.formatShortCriticalChipText(
        countdown = state.countdown,
        fastingCountdown = state.fastingCountdown,
        isFastingModeActive = state.isFastingViewActive,
        isMutedNow = state.isMutedToday
    )
    val countdownClock = String.format(
        Locale.US,
        "%02d:%02d",
        state.countdown.remainingHours,
        state.countdown.remainingMinutes
    )
    val nowClock = DiyanetPrayerCalculator.nowInTurkey().let { cal ->
        String.format(Locale.US, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
    }
    val progress = state.countdown.periodProgress.coerceIn(0.08f, 0.94f)
    val dimmedAlpha by animateFloatAsState(
        targetValue = if (prefs.liveCountdownNotificationEnabled) 1f else 0.50f,
        animationSpec = if (animLevel.allowsMotion) tween(animLevel.duration(180)) else snap(),
        label = "preview_card_alpha"
    )

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = modifier
            .fillMaxWidth()
            .alpha(dimmedAlpha)
            .animateContentSize(
                animationSpec = if (animLevel.allowsMotion) tween(animLevel.duration(200)) else snap()
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Compact Simulated Status Bar + Lock Screen Status Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = nowClock,
                        style = TabularTimeStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (prefs.liveNotificationStyle == LiveNotificationStyle.PROGRESS &&
                        prefs.liveNotificationPromotedEnabled
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = green,
                            modifier = Modifier.testTag("live_preview_status_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_vakit_nav_prayers),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(10.dp)
                                )
                                Text(
                                    text = chipText,
                                    style = TabularTimeStyle.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                }

                val badgeLabel = when {
                    !prefs.liveCountdownNotificationEnabled -> "Kapalı"
                    prefs.liveNotificationShowOnLockScreen -> "Kilit Ekranında Açık"
                    else -> "Kilit Ekranında Gizli"
                }
                val badgeActive = prefs.liveCountdownNotificationEnabled && prefs.liveNotificationShowOnLockScreen
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (badgeActive) {
                        green.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier.testTag("live_preview_lockscreen_badge")
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = if (badgeActive) green else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp)
                    )
                }
            }

            // Simulated Notification Card Body
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    // Header line: App icon + name + optional City
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_vakit_nav_prayers),
                            contentDescription = null,
                            tint = green,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = buildString {
                                append("ezan vakti")
                                if (prefs.liveNotificationShowCity) {
                                    append(" · ")
                                    append(state.selectedCity.displayName)
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Main Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (prefs.liveNotificationShowNextTime &&
                                    prefs.liveNotificationStyle == LiveNotificationStyle.PROGRESS
                                ) {
                                    "$targetLabel · $nextClock"
                                } else {
                                    targetLabel
                                },
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = if (prefs.liveNotificationStyle == LiveNotificationStyle.COMPACT) 17.sp else 15.5.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            val sub = LiveCountdownNotificationHelper.formatLiveSubtitle(
                                cityDisplayName = state.selectedCity.displayName,
                                isMutedToday = state.isMutedToday,
                                nextPrayerClockTime = nextClock,
                                showNextTime = prefs.liveNotificationShowNextTime &&
                                    prefs.liveNotificationStyle != LiveNotificationStyle.PROGRESS,
                                showCity = false
                            )
                            if (sub.isNotBlank()) {
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = countdownClock,
                            style = TabularTimeStyle.copy(
                                fontSize = if (prefs.liveNotificationStyle == LiveNotificationStyle.COMPACT) 21.sp else 18.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = green
                        )
                    }

                    // Style-specific visual bar
                    when (prefs.liveNotificationStyle) {
                        LiveNotificationStyle.PROGRESS -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(green)
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(progress)
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(green)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(gold)
                                )
                            }
                        }

                        LiveNotificationStyle.COMPACT -> Unit

                        LiveNotificationStyle.DAILY_SCHEDULE -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val abbrs = listOf(
                                    PrayerType.IMSAK to "İms",
                                    PrayerType.GUNES to "Gün",
                                    PrayerType.OGLE to "Öğl",
                                    PrayerType.IKINDI to "İkn",
                                    PrayerType.AKSAM to "Akş",
                                    PrayerType.YATSI to "Yat"
                                )
                                abbrs.forEach { (type, short) ->
                                    val isNext = type == state.countdown.nextPrayer
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = short,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = if (isNext) green else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = state.todayTimes.timeFor(type),
                                            style = TabularTimeStyle.copy(
                                                fontSize = 11.sp,
                                                fontWeight = if (isNext) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (isNext) green else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Optional Quick Action buttons preview
                    if (prefs.liveNotificationShowQuickActions) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.padding(top = 1.dp)
                        ) {
                            Text(
                                text = if (state.isMutedToday) "Sesleri Aç" else "Bugünlük Sustur",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = green
                            )
                            Text(
                                text = "Kapat",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
