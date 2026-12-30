package com.example.ui.screens.settings

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.example.model.AlertMode
import com.example.model.BuiltInSounds
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.model.SoundCategory
import com.example.model.SoundOption
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import com.example.ui.components.VakitGreenCheckCircle
import com.example.ui.components.VakitIconBadge
import com.example.ui.components.VakitMotionEase
import com.example.ui.components.VakitSwitch
import com.example.ui.components.prayerIconRes
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.LocalAnimationLevel

internal enum class SoundAlertTab(val key: String, val label: String, @DrawableRes val iconRes: Int) {
    ON_TIME("on_time", "Vakitte", R.drawable.ic_vakit_bell),
    PRE_REMINDER("pre_reminder", "Öncesinde", R.drawable.ic_vakit_clock),
    FRIDAY("friday", "Cuma", R.drawable.ic_vakit_moon)
}

@Composable
internal fun SoundCategorySelectorRow(
    selectedTab: SoundAlertTab,
    prefs: UserPreferences,
    onSelectTab: (SoundAlertTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current

    val activeOnTimeCount = PrayerType.entries.count { type ->
        (prefs.alertConfigs[type]?.alertMode ?: type.defaultAlertMode) != AlertMode.SILENT
    }
    val activePreCount = PrayerType.entries.count { type ->
        prefs.alertConfigs[type]?.isPreReminderActive(prefs.preReminderEnabled) == true
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SoundAlertTab.entries.forEach { tab ->
            val selected = tab == selectedTab
            val statusText = when (tab) {
                SoundAlertTab.ON_TIME -> if (activeOnTimeCount == 0) "Kapalı" else "$activeOnTimeCount/6 açık"
                SoundAlertTab.PRE_REMINDER -> if (activePreCount == 0) "Kapalı" else "$activePreCount/6 açık"
                SoundAlertTab.FRIDAY -> if (prefs.fridayReminderEnabled) "${prefs.fridayReminderMinutes} dk" else "Kapalı"
            }
            val isFeatureActive = when (tab) {
                SoundAlertTab.ON_TIME -> activeOnTimeCount > 0
                SoundAlertTab.PRE_REMINDER -> activePreCount > 0
                SoundAlertTab.FRIDAY -> prefs.fridayReminderEnabled
            }
            val bgColor by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
                animationSpec = tween(animLevel.duration(200, 90)),
                label = "sound_tab_bg_${tab.key}"
            )
            val borderColor by animateColorAsState(
                targetValue = if (selected) {
                    green
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                },
                animationSpec = tween(animLevel.duration(200, 90)),
                label = "sound_tab_border_${tab.key}"
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = bgColor,
                border = BorderStroke(if (selected) 1.5.dp else 0.8.dp, borderColor),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 78.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelectTab(tab) }
                    .testTag("sound_cat_${tab.key}")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .background(
                                if (selected || isFeatureActive) {
                                    green.copy(alpha = if (selected) 0.20f else 0.12f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)
                                },
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(tab.iconRes),
                            contentDescription = null,
                            tint = if (selected || isFeatureActive) green else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = if (isFeatureActive) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (isFeatureActive) green else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun PlainGuideBanner(
    text: String,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) {
            green.copy(alpha = 0.11f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = 0.8.dp,
            color = if (highlighted) {
                green.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            }
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                lineHeight = 18.sp
            ),
            color = if (highlighted) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
        )
    }
}

@Composable
internal fun OnTimeAlertsSection(
    state: VakitUiState,
    onTogglePrayerOnTime: (PrayerType, AlertMode) -> Unit,
    onConfigurePrayerOnTime: (PrayerType) -> Unit,
    onToggleBuiltInPreview: (String) -> Unit,
    onApplyBuiltInToAll: (String, String) -> Unit
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val prefs = state.preferences

    val activeSoundIds = PrayerType.entries
        .mapNotNull { type ->
            val cfg = prefs.alertConfigs[type] ?: PrayerAlertConfig(type)
            if (cfg.alertMode == AlertMode.SOUND) BuiltInSounds.findById(cfg.soundId).id else null
        }
        .toSet()
    val unifiedActiveId = activeSoundIds.singleOrNull()
    val defaultSound = BuiltInSounds.findById(prefs.alertConfigs[PrayerType.OGLE]?.soundId)
    var selectedCategory by rememberSaveable { mutableStateOf(defaultSound.category) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SettingsGrid.GroupSpacing)
    ) {
        PlainGuideBanner(
            text = "Namaz vakti girdiğinde hangi vakitte ses veya titreşim çalışacağını tek tek belirleyebilirsin. Ayrıntılı ses seçmek için vakit satırına dokun."
        )

        // 1. Per-prayer On-Time list (Primary focus)
        Column(modifier = Modifier.fillMaxWidth()) {
            SettingsSectionHeader(
                title = "Vakit Geldiğinde (Tek Tek Ayarla)",
                trailing = {
                    Text(
                        text = "Ses için dokun",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            )
            SettingsGroupCard {
                PrayerType.entries.forEachIndexed { idx, type ->
                    val cfg = prefs.alertConfigs[type] ?: PrayerAlertConfig(type)
                    val isOn = cfg.alertMode != AlertMode.SILENT
                    val fridayNote = type == PrayerType.OGLE && prefs.shouldSuppressFridayOgleAlert

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 66.dp)
                            .clickable { onConfigurePrayerOnTime(type) }
                            .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 10.dp)
                            .testTag("settings_prayer_rule_${type.key}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VakitIconBadge(
                            iconRes = prayerIconRes(type),
                            active = isOn
                        )
                        Spacer(modifier = Modifier.width(SettingsGrid.IconGap))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = type.turkishName,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = state.todayTimes.timeFor(type),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = cfg.onTimeSummaryLabel,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    fontWeight = if (isOn) FontWeight.Medium else FontWeight.Normal
                                ),
                                color = if (isOn) green else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (fridayNote) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Cuma günleri Cami Modu ile susturulur",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                    color = MaterialTheme.colorScheme.tertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        VakitSwitch(
                            checked = isOn,
                            onCheckedChange = { checked ->
                                val targetMode = if (checked) {
                                    if (type == PrayerType.GUNES) AlertMode.VIBRATE else AlertMode.SOUND
                                } else {
                                    AlertMode.SILENT
                                }
                                onTogglePrayerOnTime(type, targetMode)
                            },
                            modifier = Modifier.testTag("on_time_switch_${type.key}")
                        )
                    }
                    if (idx < PrayerType.entries.lastIndex) {
                        SettingsDivider(insetToText = true)
                    }
                }
            }
        }

        // 2. Quick Apply One Sound to All On-Time Prayers
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SettingsSectionHeader("Tüm Vakitlere Tek Ses Uygula")
            Text(
                text = "Seçilen ses yalnızca 'Vakit Geldiğinde' sesli olan vakitlere uygulanır; vakit öncesi sesini değiştirmez.",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            SettingsSegmentedControl(
                labels = listOf("Bildirim Zili", "Gerçek Ezan"),
                selectedIndex = if (selectedCategory == SoundCategory.CHIME) 0 else 1,
                onSelect = { idx ->
                    selectedCategory = if (idx == 0) SoundCategory.CHIME else SoundCategory.EZAN
                },
                testTags = listOf("settings_sound_tab_chime", "settings_sound_tab_ezan")
            )

            SettingsGroupCard {
                AnimatedContent(
                    targetState = selectedCategory,
                    transitionSpec = {
                        if (!animLevel.allowsMotion) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else if (!animLevel.allowsRichMotion) {
                            fadeIn(tween(110)) togetherWith fadeOut(tween(80))
                        } else {
                            val toEzan = targetState == SoundCategory.EZAN
                            val enter = slideInHorizontally(tween(220, easing = VakitMotionEase)) { w ->
                                if (toEzan) w / 5 else -w / 5
                            } + fadeIn(tween(180))
                            val exit = slideOutHorizontally(tween(160, easing = FastOutSlowInEasing)) { w ->
                                if (toEzan) -w / 6 else w / 6
                            } + fadeOut(tween(130))
                            enter togetherWith exit
                        }
                    },
                    label = "settings_sound_category"
                ) { category ->
                    val sounds = BuiltInSounds.all.filter { it.category == category }
                    Column(modifier = Modifier.fillMaxWidth()) {
                        sounds.forEachIndexed { idx, sound ->
                            SoundPickerListRow(
                                sound = sound,
                                isSelected = unifiedActiveId == sound.id,
                                isPlaying = state.playingSoundId == sound.id,
                                onSelect = { onApplyBuiltInToAll(sound.id, sound.title) },
                                onTogglePreview = { onToggleBuiltInPreview(sound.id) },
                                rowTestTag = "apply_sound_all_${sound.id}",
                                previewTestTag = "preview_sound_${sound.id}"
                            )
                            if (idx < sounds.lastIndex) {
                                SettingsDivider(insetToText = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PreReminderAlertsSection(
    state: VakitUiState,
    onTogglePreReminderMaster: (Boolean) -> Unit,
    onSelectPreReminderMinutesAll: (Int) -> Unit,
    onSelectPreReminderModeAll: (AlertMode) -> Unit,
    onSelectPreReminderSoundAll: (String, String) -> Unit,
    onToggleSinglePrayerPreReminder: (PrayerType, Boolean) -> Unit,
    onConfigurePrayerPreReminder: (PrayerType) -> Unit,
    onToggleBuiltInPreview: (String) -> Unit
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val prefs = state.preferences

    val activePreCount = PrayerType.entries.count { type ->
        prefs.alertConfigs[type]?.isPreReminderActive(prefs.preReminderEnabled) == true
    }
    val activePreModes = PrayerType.entries
        .mapNotNull { type ->
            val cfg = prefs.alertConfigs[type] ?: return@mapNotNull null
            if (cfg.isPreReminderActive(prefs.preReminderEnabled)) cfg.preReminderMode else null
        }
        .toSet()
    val isAllVibrate = activePreModes.singleOrNull() == AlertMode.VIBRATE
    val activePreSounds = PrayerType.entries
        .mapNotNull { type ->
            val cfg = prefs.alertConfigs[type] ?: return@mapNotNull null
            if (cfg.isPreReminderActive(prefs.preReminderEnabled) && cfg.preReminderMode == AlertMode.SOUND) {
                BuiltInSounds.findById(cfg.preReminderSoundId).id
            } else null
        }
        .toSet()
    val unifiedPreSoundId = activePreSounds.singleOrNull()
    val chimeSounds = BuiltInSounds.all.filter { it.category == SoundCategory.CHIME }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SettingsGrid.GroupSpacing)
    ) {
        PlainGuideBanner(
            text = if (activePreCount == 0) {
                "Varsayılan olarak vakitten önce hiçbir uyarı çalmaz. Aşağıdan yalnızca istediğin vakitleri tek tek açabilir veya hepsine aynı süreyi verebilirsin."
            } else {
                "$activePreCount vakit için ön hatırlatma açık. Vakit öncesi uyarı sesi, vakit geldiğinde çalan ezandan tamamen bağımsızdır."
            },
            highlighted = activePreCount > 0
        )

        // 1. Per-Prayer Individual Pre-Reminder List (Immediate single-prayer freedom!)
        Column(modifier = Modifier.fillMaxWidth()) {
            SettingsSectionHeader(
                title = "Hangi Vakitten Önce Uyarsın?",
                trailing = {
                    Text(
                        text = "Süre ve ses için dokun",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            )
            SettingsGroupCard {
                PrayerType.entries.forEachIndexed { idx, type ->
                    val cfg = prefs.alertConfigs[type] ?: PrayerAlertConfig(type)
                    val preActive = cfg.isPreReminderActive(prefs.preReminderEnabled)
                    val fridayPreNote = type == PrayerType.OGLE && prefs.fridayReminderEnabled

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 66.dp)
                            .clickable { onConfigurePrayerPreReminder(type) }
                            .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 10.dp)
                            .testTag("settings_pre_rule_${type.key}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VakitIconBadge(
                            iconRes = prayerIconRes(type),
                            active = preActive
                        )
                        Spacer(modifier = Modifier.width(SettingsGrid.IconGap))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = type.turkishName,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = cfg.preReminderSummaryLabel(prefs.preReminderEnabled),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    fontWeight = if (preActive) FontWeight.Medium else FontWeight.Normal
                                ),
                                color = if (preActive) green else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (fridayPreNote) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Cuma günleri Cuma Özel uyarısı kullanılır",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                    color = MaterialTheme.colorScheme.tertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        VakitSwitch(
                            checked = preActive,
                            onCheckedChange = { checked ->
                                onToggleSinglePrayerPreReminder(type, checked)
                            },
                            modifier = Modifier.testTag("pre_switch_${type.key}")
                        )
                    }
                    if (idx < PrayerType.entries.lastIndex) {
                        SettingsDivider(insetToText = true)
                    }
                }
            }
        }

        // 2. Master Switch + Quick Batch Controls
        Column(modifier = Modifier.fillMaxWidth()) {
            SettingsSectionHeader("Toplu Ön Hatırlatma Ayarı")
            SettingsGroupCard {
                SettingsSwitchRow(
                    iconRes = R.drawable.ic_vakit_clock,
                    title = "Vakit Öncesi Uyarılar",
                    subtitle = if (prefs.preReminderEnabled && activePreCount > 0) {
                        "$activePreCount vakit aktif"
                    } else {
                        "Kapalı · Vakitten önce uyarı yok"
                    },
                    subtitleAccent = prefs.preReminderEnabled && activePreCount > 0,
                    checked = prefs.preReminderEnabled && activePreCount > 0,
                    onCheckedChange = onTogglePreReminderMaster,
                    switchTag = "pre_reminder_switch"
                )
                AnimatedVisibility(
                    visible = prefs.preReminderEnabled && activePreCount > 0,
                    enter = if (animLevel.allowsMotion) {
                        expandVertically(tween(animLevel.duration(210, 110))) + fadeIn(tween(animLevel.duration(170, 90)))
                    } else EnterTransition.None,
                    exit = if (animLevel.allowsMotion) {
                        shrinkVertically(tween(animLevel.duration(170, 90))) + fadeOut(tween(animLevel.duration(130, 80)))
                    } else ExitTransition.None
                ) {
                    val options = UserPreferences.PRE_REMINDER_OPTIONS.reversed() // 3, 5, 10, 15, 20, 30
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SettingsDivider(insetToText = false)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Tümüne Süre Uygula",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            options.chunked(3).forEach { rowOpts ->
                                SettingsChipRow(
                                    labels = rowOpts.map { "$it dk" },
                                    selectedIndex = rowOpts.indexOf(prefs.defaultPreReminderMinutes),
                                    onSelect = { idx -> onSelectPreReminderMinutesAll(rowOpts[idx]) },
                                    testTags = rowOpts.map { "pre_reminder_all_$it" }
                                )
                            }

                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Ön Hatırlatma Şekli",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SettingsChipRow(
                                labels = listOf("Sesli", "Titreşim"),
                                selectedIndex = if (isAllVibrate) 1 else 0,
                                onSelect = { idx ->
                                    onSelectPreReminderModeAll(if (idx == 1) AlertMode.VIBRATE else AlertMode.SOUND)
                                },
                                testTags = listOf("pre_reminder_mode_sound", "pre_reminder_mode_vibrate")
                            )
                        }

                        if (!isAllVibrate) {
                            SettingsDivider(insetToText = false)
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Ön Hatırlatma Sesi (Nazik Ziller)",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(
                                        start = SettingsGrid.CardHorizontal,
                                        end = SettingsGrid.CardHorizontal,
                                        top = 12.dp,
                                        bottom = 4.dp
                                    )
                                )
                                chimeSounds.forEachIndexed { idx, sound ->
                                    SoundPickerListRow(
                                        sound = sound,
                                        isSelected = unifiedPreSoundId == sound.id,
                                        isPlaying = state.playingSoundId == sound.id,
                                        onSelect = { onSelectPreReminderSoundAll(sound.id, sound.title) },
                                        onTogglePreview = { onToggleBuiltInPreview(sound.id) },
                                        rowTestTag = "pre_reminder_sound_${sound.id}",
                                        previewTestTag = "pre_reminder_preview_${sound.id}"
                                    )
                                    if (idx < chimeSounds.lastIndex) {
                                        SettingsDivider(insetToText = true)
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

@Composable
internal fun FridayMosqueModeSection(
    state: VakitUiState,
    onToggleFridayReminder: (Boolean) -> Unit,
    onSelectFridayReminderMinutes: (Int) -> Unit,
    onToggleFridayMuteOgleOnTime: (Boolean) -> Unit,
    onSelectFridayReminderMode: (AlertMode) -> Unit,
    onSelectFridayReminderSoundId: (String, String) -> Unit,
    onToggleFridayAutoSilent: (Boolean) -> Unit,
    onSelectFridayAutoSilentDuration: (Int) -> Unit,
    onToggleBuiltInPreview: (String) -> Unit
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val prefs = state.preferences
    val chimeSounds = BuiltInSounds.all.filter { it.category == SoundCategory.CHIME }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SettingsGrid.GroupSpacing)
    ) {
        PlainGuideBanner(
            text = if (prefs.fridayReminderEnabled && prefs.fridayMuteOgleOnTime) {
                "Cami Modu Aktif: Cuma günleri Öğle'den ${prefs.fridayReminderMinutes} dk önce hatırlatma gelir, Cuma vaktinde ezan ve bildirim çalmaz. Cumartesi günü normal Öğle ezanı devam eder."
            } else if (prefs.fridayReminderEnabled) {
                "Cuma günü Öğle'den ${prefs.fridayReminderMinutes} dk önce hatırlatma gelir. Camide telefonun çalmaması için aşağıdaki 'Cuma vaktinde ezan çalmasın' seçeneğini açık tutabilirsin."
            } else {
                "Cuma namazında camide ezan veya bildirimin gereksiz çalmasını önlemek için Cuma Özel Modu'nu açabilirsin."
            },
            highlighted = prefs.fridayReminderEnabled
        )

        // 1. Main Cuma Mosque Mode Card
        Column(modifier = Modifier.fillMaxWidth()) {
            SettingsSectionHeader(
                title = "Cuma Namazı (Cami Modu)",
                trailing = if (prefs.fridayReminderEnabled) {
                    {
                        Surface(
                            shape = CircleShape,
                            color = green.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "Açık",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = green,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                } else null
            )

            SettingsGroupCard {
                SettingsSwitchRow(
                    iconRes = R.drawable.ic_vakit_moon,
                    title = "Cuma Özel Uyarısı",
                    subtitle = if (prefs.fridayReminderEnabled) {
                        "Cuma'dan ${prefs.fridayReminderMinutes} dk önce uyarır"
                    } else {
                        "Kapalı · Cuma günü normal Öğle ayarı geçerli"
                    },
                    subtitleAccent = prefs.fridayReminderEnabled,
                    checked = prefs.fridayReminderEnabled,
                    onCheckedChange = onToggleFridayReminder,
                    switchTag = "friday_reminder_switch"
                )

                AnimatedVisibility(
                    visible = prefs.fridayReminderEnabled,
                    enter = if (animLevel.allowsMotion) {
                        expandVertically(tween(animLevel.duration(220, 110))) + fadeIn(tween(animLevel.duration(180, 90)))
                    } else EnterTransition.None,
                    exit = if (animLevel.allowsMotion) {
                        shrinkVertically(tween(animLevel.duration(180, 90))) + fadeOut(tween(animLevel.duration(140, 80)))
                    } else ExitTransition.None
                ) {
                    val opts = UserPreferences.FRIDAY_REMINDER_OPTIONS.reversed() // 5, 10, 15, 20, 30, 45, 60
                    val firstRow = opts.take(4) // 5, 10, 15, 20
                    val secondRow = opts.drop(4) // 30, 45, 60
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SettingsDivider(insetToText = false)

                        // A. Lead time selector (explicitly highlighting 5, 10, 15 dk first!)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Cuma'dan Kaç Dakika Önce Uyarsın?",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SettingsChipRow(
                                labels = firstRow.map { "$it dk" },
                                selectedIndex = firstRow.indexOf(prefs.fridayReminderMinutes),
                                onSelect = { idx -> onSelectFridayReminderMinutes(firstRow[idx]) },
                                testTags = firstRow.map { "friday_reminder_$it" }
                            )
                            if (secondRow.isNotEmpty()) {
                                SettingsChipRow(
                                    labels = secondRow.map { "$it dk" },
                                    selectedIndex = secondRow.indexOf(prefs.fridayReminderMinutes),
                                    onSelect = { idx -> onSelectFridayReminderMinutes(secondRow[idx]) },
                                    testTags = secondRow.map { "friday_reminder_$it" }
                                )
                            }
                        }

                        SettingsDivider(insetToText = false)

                        // B. Core Mosque Silence Switch
                        SettingsSwitchRow(
                            iconRes = R.drawable.ic_vakit_bell_off,
                            title = "Cuma vaktinde ezan çalmasın",
                            subtitle = if (prefs.fridayMuteOgleOnTime) {
                                "Cuma Öğle ezanı ve bildirimi susturulur"
                            } else {
                                "Cuma günü normal Öğle ezanı da çalar"
                            },
                            subtitleAccent = prefs.fridayMuteOgleOnTime,
                            checked = prefs.fridayMuteOgleOnTime,
                            onCheckedChange = onToggleFridayMuteOgleOnTime,
                            switchTag = "friday_mute_ogle_switch"
                        )

                        SettingsDivider(insetToText = false)

                        // C. Friday Pre-Reminder Style & Sound
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Cuma Hatırlatma Şekli",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SettingsChipRow(
                                labels = listOf("Sesli", "Titreşim"),
                                selectedIndex = if (prefs.fridayReminderMode == AlertMode.VIBRATE) 1 else 0,
                                onSelect = { idx ->
                                    onSelectFridayReminderMode(if (idx == 1) AlertMode.VIBRATE else AlertMode.SOUND)
                                },
                                testTags = listOf("friday_mode_sound", "friday_mode_vibrate")
                            )
                        }

                        if (prefs.fridayReminderMode == AlertMode.SOUND) {
                            SettingsDivider(insetToText = false)
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Cuma Hatırlatma Sesi",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(
                                        start = SettingsGrid.CardHorizontal,
                                        end = SettingsGrid.CardHorizontal,
                                        top = 12.dp,
                                        bottom = 4.dp
                                    )
                                )
                                chimeSounds.forEachIndexed { idx, sound ->
                                    SoundPickerListRow(
                                        sound = sound,
                                        isSelected = BuiltInSounds.findById(prefs.fridayReminderSoundId).id == sound.id,
                                        isPlaying = state.playingSoundId == sound.id,
                                        onSelect = { onSelectFridayReminderSoundId(sound.id, sound.title) },
                                        onTogglePreview = { onToggleBuiltInPreview(sound.id) },
                                        rowTestTag = "friday_sound_${sound.id}",
                                        previewTestTag = "friday_preview_${sound.id}"
                                    )
                                    if (idx < chimeSounds.lastIndex) {
                                        SettingsDivider(insetToText = true)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Optional Companion: Auto-Silent Entire Phone During Cuma
        Column(modifier = Modifier.fillMaxWidth()) {
            SettingsSectionHeader("İsteğe Bağlı: Telefonu Sessize Al")
            SettingsGroupCard {
                SettingsSwitchRow(
                    iconRes = R.drawable.ic_vakit_silent,
                    title = "Cuma Namazında Telefonu Sessize Al",
                    subtitle = if (prefs.fridayAutoSilentEnabled) {
                        "Arama ve bildirimler ${prefs.fridayAutoSilentDurationMinutes} dk sessizde kalır"
                    } else {
                        "Cuma boyunca aramaları da otomatik sessize alır"
                    },
                    subtitleAccent = prefs.fridayAutoSilentEnabled,
                    checked = prefs.fridayAutoSilentEnabled,
                    onCheckedChange = onToggleFridayAutoSilent,
                    switchTag = "sound_friday_auto_silent_switch"
                )
                AnimatedVisibility(
                    visible = prefs.fridayAutoSilentEnabled,
                    enter = if (animLevel.allowsMotion) {
                        expandVertically(tween(animLevel.duration(210, 110))) + fadeIn(tween(animLevel.duration(170, 90)))
                    } else EnterTransition.None,
                    exit = if (animLevel.allowsMotion) {
                        shrinkVertically(tween(animLevel.duration(170, 90))) + fadeOut(tween(animLevel.duration(130, 80)))
                    } else ExitTransition.None
                ) {
                    val durs = UserPreferences.FRIDAY_SILENT_DURATIONS
                    SettingsChipRow(
                        labels = durs.map { "$it dk" },
                        selectedIndex = durs.indexOf(prefs.fridayAutoSilentDurationMinutes),
                        onSelect = { idx -> onSelectFridayAutoSilentDuration(durs[idx]) },
                        testTags = durs.map { "sound_friday_silent_duration_$it" },
                        modifier = Modifier.padding(
                            start = SettingsGrid.CardHorizontal,
                            end = SettingsGrid.CardHorizontal,
                            bottom = 12.dp
                        )
                    )
                }
            }
        }
    }
}

@Composable
internal fun SoundPickerListRow(
    sound: SoundOption,
    isSelected: Boolean,
    isPlaying: Boolean,
    onSelect: () -> Unit,
    onTogglePreview: () -> Unit,
    rowTestTag: String,
    previewTestTag: String
) {
    val green = vakitSuccessGreen()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SettingsGrid.MinRowHeight)
            .clickable(onClick = onSelect)
            .padding(start = SettingsGrid.CardHorizontal, end = 6.dp, top = 4.dp, bottom = 4.dp)
            .testTag(rowTestTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(SettingsGrid.IconBoxSize),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Transparent,
                border = BorderStroke(1.4.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                modifier = Modifier.size(20.dp)
            ) {}
            VakitGreenCheckCircle(visible = isSelected, size = 22.dp)
        }
        Spacer(modifier = Modifier.width(SettingsGrid.IconGap))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = sound.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sound.subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(
            onClick = onTogglePreview,
            modifier = Modifier.testTag(previewTestTag)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(
                        if (isPlaying) green.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(
                        if (isPlaying) R.drawable.ic_vakit_stop else R.drawable.ic_vakit_play
                    ),
                    contentDescription = stringResource(
                        if (isPlaying) R.string.preview_stop_cd else R.string.preview_play_cd
                    ),
                    tint = if (isPlaying) green else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}
