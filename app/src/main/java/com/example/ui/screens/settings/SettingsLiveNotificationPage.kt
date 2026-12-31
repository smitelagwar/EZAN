package com.example.ui.screens.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.alarm.LiveCountdownNotificationHelper
import com.example.model.LiveNotificationStyle
import com.example.model.PrayerType
import com.example.ui.VakitUiState
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.TabularTimeStyle

/**
 * Dedicated Android 16 Live Updates & Live Countdown Notification Customization page,
 * plus 1-tap Home-Screen "Bugünlük Sustur" App Shortcut pinning.
 */
@Composable
internal fun SettingsLiveNotificationPage(
    state: VakitUiState,
    onToggleLiveCountdownNotification: (Boolean) -> Unit,
    onSelectLiveNotificationStyle: (LiveNotificationStyle) -> Unit,
    onToggleLiveNotificationPromoted: (Boolean) -> Unit,
    onToggleLiveNotificationShowCity: (Boolean) -> Unit,
    onToggleLiveNotificationShowNextTime: (Boolean) -> Unit,
    onToggleLiveNotificationShowQuickActions: (Boolean) -> Unit,
    onToggleLiveNotificationShowOnLockScreen: (Boolean) -> Unit,
    onOpenLiveUpdateSettings: () -> Unit,
    onPinMuteShortcut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs = state.preferences
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val supportsAndroid16 = LiveCountdownNotificationHelper.supportsAndroid16LiveUpdates()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_live_notification_page"),
        contentPadding = PaddingValues(
            horizontal = SettingsGrid.ScreenHorizontal,
            vertical = 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(SettingsGrid.GroupSpacing)
    ) {
        // 1. LIVE INTERACTIVE NOTIFICATION & STATUS CHIP PREVIEW
        item(key = "live_notif_preview") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Canlı Önizleme")
                LiveNotificationPreviewCard(
                    state = state,
                    modifier = Modifier.testTag("live_notif_preview_card")
                )
            }
        }

        // 2. MASTER SWITCH + STYLE SELECTOR
        item(key = "live_notif_style_group") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Görünüm & Stil")
                SettingsGroupCard {
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_clock,
                        title = "Canlı Geri Sayım Bildirimi",
                        subtitle = if (prefs.liveCountdownNotificationEnabled) {
                            "Durum çubuğu ve bildirim alanında sessizce aktif"
                        } else {
                            "Bildirim çubuğunda sürekli geri sayım göster"
                        },
                        subtitleAccent = prefs.liveCountdownNotificationEnabled,
                        checked = prefs.liveCountdownNotificationEnabled,
                        onCheckedChange = onToggleLiveCountdownNotification,
                        switchTag = "live_notif_master_switch"
                    )

                    SettingsDivider(insetToText = false)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Bildirim Düzeni",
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

        // 3. ANDROID 16 LIVE UPDATES (PROMOTED ONGOING + STATUS CHIP)
        item(key = "live_notif_android16_group") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Android 16 Canlı Güncelleme")
                SettingsGroupCard {
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_sparkle,
                        title = "Durum Çubuğu Canlı Çipi",
                        subtitle = if (prefs.liveNotificationStyle != LiveNotificationStyle.PROGRESS) {
                            "Canlı çip için yukarıdan \"İlerleme\" düzenini seçin"
                        } else if (prefs.liveNotificationPromotedEnabled) {
                            "Android 16+ cihazlarda durum çubuğu çipi ve kilit ekranında en üstte gösterilir"
                        } else {
                            "Standart bildirim sırasında sessizce gösterilir"
                        },
                        subtitleAccent = prefs.liveNotificationPromotedEnabled &&
                            prefs.liveNotificationStyle == LiveNotificationStyle.PROGRESS,
                        checked = prefs.liveNotificationPromotedEnabled,
                        onCheckedChange = onToggleLiveNotificationPromoted,
                        switchTag = "live_promoted_switch"
                    )

                    if (supportsAndroid16 && !state.canPostPromotedLiveUpdates) {
                        SettingsDivider(insetToText = true)
                        SettingsActionRow(
                            iconRes = R.drawable.ic_vakit_bell,
                            title = "Canlı Güncelleme İznini Aç",
                            subtitle = "Sistem ayarından öne çıkarılmış canlı bildirimlere izin ver",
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
                                text = "Android 16 Canlı Güncelleme izni etkin",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = green
                            )
                        }
                    }
                }
            }
        }

        // 4. CONTENT & PRIVACY CUSTOMIZATION
        item(key = "live_notif_content_group") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Bildirim İçeriği")
                SettingsGroupCard {
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_clock,
                        title = "Vakit Saatini Göster",
                        subtitle = "Geri sayımın yanında hedef saat (ör. ${state.countdown.nextPrayerTime})",
                        checked = prefs.liveNotificationShowNextTime,
                        onCheckedChange = onToggleLiveNotificationShowNextTime,
                        switchTag = "live_show_next_time_switch"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_pin,
                        title = "Konum Adını Göster",
                        subtitle = if (prefs.liveNotificationShowCity) {
                            state.selectedCity.displayName
                        } else {
                            "Sade görünüm için gizli"
                        },
                        checked = prefs.liveNotificationShowCity,
                        onCheckedChange = onToggleLiveNotificationShowCity,
                        switchTag = "live_show_city_switch"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_bell_off,
                        title = "Hızlı Sustur & Kapat Tuşları",
                        subtitle = "Uygulamayı açmadan bildirimden bugünlük sustur veya kapat",
                        checked = prefs.liveNotificationShowQuickActions,
                        onCheckedChange = onToggleLiveNotificationShowQuickActions,
                        switchTag = "live_show_quick_actions_switch"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_phone,
                        title = "Kilit Ekranında Göster",
                        subtitle = if (prefs.liveNotificationShowOnLockScreen) {
                            "Kilit ekranında kalan süre doğrudan görünür"
                        } else {
                            "Kilit ekranında gizlenir, yalnızca kilit açılınca görünür"
                        },
                        checked = prefs.liveNotificationShowOnLockScreen,
                        onCheckedChange = onToggleLiveNotificationShowOnLockScreen,
                        switchTag = "live_show_lockscreen_switch"
                    )
                }
            }
        }

        // 5. APP SHORTCUTS (BUGÜNLÜK SUSTUR)
        item(key = "app_shortcuts_group") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Uygulama Kısayolları")
                SettingsGroupCard {
                    SettingsActionRow(
                        iconRes = R.drawable.ic_vakit_bell_off,
                        title = "Ana Ekrana \"Bugünlük Sustur\" Ekle",
                        subtitle = "Tek dokunuşla bugünlük tüm sesleri açıp kapatın · Uygulama simgesine uzun basarak da erişebilirsiniz",
                        onClick = onPinMuteShortcut,
                        testTag = "pin_mute_shortcut_button"
                    )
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
        java.util.Locale.US,
        "%02d:%02d",
        state.countdown.remainingHours,
        state.countdown.remainingMinutes
    )
    val progress = state.countdown.periodProgress.coerceIn(0.08f, 0.94f)
    val dimmedAlpha = if (prefs.liveCountdownNotificationEnabled) 1f else 0.58f

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .alpha(dimmedAlpha)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Simulated Android Status Bar with Android 16 Live Update Chip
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
                        text = "14:20",
                        style = TabularTimeStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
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
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_vakit_nav_prayers),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = chipText,
                                    style = TabularTimeStyle.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                }
                Text(
                    text = if (prefs.liveNotificationShowOnLockScreen) "Kilit Ekranı" else "Gizli",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Simulated Notification Card Body
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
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
                            modifier = Modifier.size(14.dp)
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
                                    fontSize = if (prefs.liveNotificationStyle == LiveNotificationStyle.COMPACT) 18.sp else 16.sp,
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
                                fontSize = if (prefs.liveNotificationStyle == LiveNotificationStyle.COMPACT) 22.sp else 19.sp,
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
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(green)
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(progress)
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(green)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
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
                            modifier = Modifier.padding(top = 2.dp)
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
