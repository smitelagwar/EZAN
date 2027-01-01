package com.example.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BuiltInSounds
import com.example.model.FastingViewMode
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import com.example.ui.components.VakitPermissionStatusRow
import com.example.ui.components.VakitIosMinuteSlider
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.LocalAnimationLevel

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.example.model.ReligiousHoliday
import com.example.ui.components.SpecialDayCardCatalog

@Composable
internal fun SettingsSpecialDaysPage(
    state: VakitUiState,
    onSelectFastingViewMode: (FastingViewMode) -> Unit,
    onToggleSahurAlarm: (Boolean) -> Unit,
    onSelectSahurAlarmMinutes: (Int) -> Unit,
    onSelectSahurAlarmSoundId: (String) -> Unit,
    onToggleBuiltInPreview: (String) -> Unit,
    onToggleFridayReminder: (Boolean) -> Unit,
    onSelectFridayReminderMinutes: (Int) -> Unit,
    onToggleSpecialDayCards: (Boolean) -> Unit = {},
    onPreviewSpecialDayCard: (ReligiousHoliday) -> Unit = {},
    onResetSeenSpecialDayCards: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val prefs = state.preferences

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_special_days_page"),
        contentPadding = PaddingValues(
            horizontal = SettingsGrid.ScreenHorizontal,
            vertical = 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(SettingsGrid.GroupSpacing)
    ) {
        // 1. Ramadan & Sahur
        item(key = "special_ramadan") {
            val selectedModeIndex = when (prefs.fastingViewMode) {
                FastingViewMode.AUTO -> 0
                FastingViewMode.FORCE_FASTING -> 1
                FastingViewMode.FORCE_STANDARD -> 2
            }
            val sahurSounds = BuiltInSounds.all
            val currentSahurSound = BuiltInSounds.findById(prefs.sahurAlarmSoundId)
            val isPreviewingSahur = state.playingSoundId == currentSahurSound.id

            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader(
                    title = "Ramazan & Oruç",
                    trailing = if (state.isRamadanToday) {
                        {
                            Surface(
                                shape = CircleShape,
                                color = green.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "Ramazan",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = green,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }
                    } else null
                )

                SettingsGroupCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 14.dp)
                    ) {
                        Text(
                            text = "Geri Sayım Görünümü",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        SettingsSegmentedControl(
                            labels = listOf("Otomatik", "İftar · Sahur", "Normal"),
                            selectedIndex = selectedModeIndex,
                            onSelect = { idx ->
                                val nextMode = when (idx) {
                                    1 -> FastingViewMode.FORCE_FASTING
                                    2 -> FastingViewMode.FORCE_STANDARD
                                    else -> FastingViewMode.AUTO
                                }
                                onSelectFastingViewMode(nextMode)
                            },
                            testTags = listOf("fasting_mode_auto", "fasting_mode_fasting", "fasting_mode_standard")
                        )
                    }

                    SettingsDivider(insetToText = false)

                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_alarm,
                        title = "Sahur Uyandırma Zili",
                        subtitle = if (prefs.sahurAlarmEnabled) {
                            "İmsak'tan ${prefs.sahurAlarmMinutesBeforeImsak} dk önce"
                        } else null,
                        subtitleAccent = true,
                        checked = prefs.sahurAlarmEnabled,
                        onCheckedChange = onToggleSahurAlarm,
                        switchTag = "sahur_alarm_switch"
                    )

                    AnimatedVisibility(
                        visible = prefs.sahurAlarmEnabled,
                        enter = if (animLevel.allowsMotion) {
                            expandVertically(tween(animLevel.duration(210, 110))) + fadeIn(tween(animLevel.duration(170, 90)))
                        } else EnterTransition.None,
                        exit = if (animLevel.allowsMotion) {
                            shrinkVertically(tween(animLevel.duration(170, 90))) + fadeOut(tween(animLevel.duration(130, 80)))
                        } else ExitTransition.None
                    ) {
                        val opts = UserPreferences.SAHUR_ALARM_OPTIONS
                        Column(modifier = Modifier.fillMaxWidth()) {
                            SettingsDivider(insetToText = false)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SettingsChipRow(
                                    labels = opts.map { "$it dk" },
                                    selectedIndex = opts.indexOf(prefs.sahurAlarmMinutesBeforeImsak),
                                    onSelect = { idx -> onSelectSahurAlarmMinutes(opts[idx]) },
                                    testTags = opts.map { "sahur_alarm_min_$it" }
                                )

                                // Clean tonal Sahur Sound cycler + play preview
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            val curIdx = sahurSounds.indexOfFirst { it.id == currentSahurSound.id }.coerceAtLeast(0)
                                            val nextSound = sahurSounds[(curIdx + 1) % sahurSounds.size]
                                            onSelectSahurAlarmSoundId(nextSound.id)
                                        }
                                        .testTag("sahur_sound_cycle_btn")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 50.dp)
                                            .padding(start = 12.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_vakit_volume),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Sahur Sesi · ${currentSahurSound.title}",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = { onToggleBuiltInPreview(currentSahurSound.id) },
                                            modifier = Modifier.testTag("sahur_sound_preview_btn")
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .background(
                                                        if (isPreviewingSahur) green.copy(alpha = 0.16f)
                                                        else MaterialTheme.colorScheme.surfaceContainer,
                                                        CircleShape
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    painter = painterResource(
                                                        if (isPreviewingSahur) R.drawable.ic_vakit_stop else R.drawable.ic_vakit_play
                                                    ),
                                                    contentDescription = stringResource(
                                                        if (isPreviewingSahur) R.string.preview_stop_cd else R.string.preview_play_cd
                                                    ),
                                                    tint = if (isPreviewingSahur) green else MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Friday Special Reminder
        item(key = "special_friday") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Cuma")
                SettingsGroupCard {
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_bell,
                        title = "Cuma Öncesi Uyarı",
                        subtitle = if (prefs.fridayReminderEnabled) {
                            "Cuma'dan ${prefs.fridayReminderMinutes} dk önce uyarır"
                        } else null,
                        subtitleAccent = prefs.fridayReminderEnabled,
                        checked = prefs.fridayReminderEnabled,
                        onCheckedChange = onToggleFridayReminder,
                        switchTag = "friday_reminder_switch"
                    )
                    AnimatedVisibility(
                        visible = prefs.fridayReminderEnabled,
                        enter = if (animLevel.allowsMotion) {
                            expandVertically(tween(animLevel.duration(210, 110))) + fadeIn(tween(animLevel.duration(170, 90)))
                        } else EnterTransition.None,
                        exit = if (animLevel.allowsMotion) {
                            shrinkVertically(tween(animLevel.duration(170, 90))) + fadeOut(tween(animLevel.duration(130, 80)))
                        } else ExitTransition.None
                    ) {
                        val opts = UserPreferences.FRIDAY_REMINDER_OPTIONS.reversed()
                        Column(modifier = Modifier.fillMaxWidth()) {
                            SettingsDivider(insetToText = false)
                            VakitIosMinuteSlider(
                                options = opts,
                                selectedMinutes = prefs.fridayReminderMinutes,
                                onSelectMinutes = onSelectFridayReminderMinutes,
                                title = "Süre",
                                valueFormatter = { "$it dk önce" },
                                trackTestTag = "special_friday_minute_slider",
                                optionTestTags = opts.map { "friday_reminder_$it" },
                                modifier = Modifier.padding(
                                    horizontal = SettingsGrid.CardHorizontal,
                                    vertical = 12.dp
                                )
                            )
                        }
                    }
                }
            }
        }

        // 3. Collectible Kandil & Special Days Cards + Live Test Area
        item(key = "special_kandil_cards") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Kandil & Özel Gün Kartları")
                SettingsGroupCard {
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_sparkle,
                        title = "Özel Gün Hatırlatma Kartı",
                        subtitle = if (prefs.specialDayCardsEnabled) {
                            "Kandil ve bayramlarda tek seferlik kart gösterilir · Her yöne kaydırarak kapatılabilir"
                        } else {
                            "Kandil ve özel gün kartları kapalı"
                        },
                        subtitleAccent = prefs.specialDayCardsEnabled,
                        checked = prefs.specialDayCardsEnabled,
                        onCheckedChange = onToggleSpecialDayCards,
                        switchTag = "special_day_cards_switch"
                    )

                    SettingsDivider(insetToText = false)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Kart Görünümünü ve Kaydırmayı Test Et",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Kartı açıp sağa, sola, yukarı, aşağı fırlatarak veya × tuşuyla kapatmayı deneyebilirsiniz.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Button(
                            onClick = { onPreviewSpecialDayCard(SpecialDayCardCatalog.testPresets.first()) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = green,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("test_mirac_card_btn")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_vakit_sparkle),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Miraç Kandili Kartını Test Et",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }

                        // Horizontal preset chips for testing all other card themes too
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SpecialDayCardCatalog.testPresets.forEach { preset ->
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(
                                        0.8.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(CircleShape)
                                        .clickable { onPreviewSpecialDayCard(preset) }
                                        .testTag("test_card_${preset.gregorianIso}")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = preset.name,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        if (prefs.seenSpecialDayCardIds.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = onResetSeenSpecialDayCards)
                                    .testTag("reset_seen_special_cards_btn")
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Görülen Kart Geçmişini Sıfırla (${prefs.seenSpecialDayCardIds.size})",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "special_footer") { SettingsFooterSpacer() }
    }
}
