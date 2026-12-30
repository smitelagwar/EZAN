package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.model.UserPreferences
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.LocalIsDarkTheme

enum class PrayerAlertSheetTab {
    ON_TIME,
    PRE_REMINDER
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrayerAlertSheet(
    initialConfig: PrayerAlertConfig,
    prayerTimeDisplay: String,
    playingSoundId: String?,
    onToggleBuiltInPreview: (String) -> Unit,
    onSave: (PrayerAlertConfig) -> Unit,
    onDismiss: () -> Unit,
    initialTab: PrayerAlertSheetTab = PrayerAlertSheetTab.ON_TIME,
    isFridayOgleSuppressed: Boolean = false
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val green = vakitSuccessGreen()
    val isDark = LocalIsDarkTheme.current
    val animLevel = LocalAnimationLevel.current

    var activeTab by remember(initialConfig, initialTab) { mutableStateOf(initialTab) }

    // On-Time state (independent)
    var onTimeEnabled by remember(initialConfig) {
        mutableStateOf(initialConfig.alertMode != AlertMode.SILENT)
    }
    var onTimeVibrateOnly by remember(initialConfig) {
        mutableStateOf(initialConfig.alertMode == AlertMode.VIBRATE)
    }
    var onTimeSoundId by remember(initialConfig) {
        mutableStateOf(BuiltInSounds.findById(initialConfig.soundId).id)
    }
    var onTimeSoundCategory by remember(initialConfig) {
        mutableStateOf(BuiltInSounds.findById(initialConfig.soundId).category)
    }

    // Pre-Reminder state (completely independent!)
    var preReminderOn by remember(initialConfig) {
        mutableStateOf(initialConfig.preReminderMinutes > 0 && initialConfig.preReminderMode != AlertMode.SILENT)
    }
    var reminderMinutes by remember(initialConfig) {
        mutableIntStateOf(
            if (initialConfig.preReminderMinutes > 0) initialConfig.preReminderMinutes else 15
        )
    }
    var preReminderVibrateOnly by remember(initialConfig) {
        mutableStateOf(initialConfig.preReminderMode == AlertMode.VIBRATE)
    }
    var preReminderSoundId by remember(initialConfig) {
        mutableStateOf(BuiltInSounds.findById(initialConfig.preReminderSoundId).id)
    }
    var preSoundCategory by remember(initialConfig) {
        mutableStateOf(BuiltInSounds.findById(initialConfig.preReminderSoundId).category)
    }

    val anyOn = onTimeEnabled || preReminderOn

    val onTimeLiveSummary = when {
        !onTimeEnabled -> "Kapalı"
        onTimeVibrateOnly -> "Titreşim"
        else -> BuiltInSounds.findById(onTimeSoundId).title
    }
    val preLiveSummary = when {
        !preReminderOn -> "Kapalı"
        preReminderVibrateOnly -> "$reminderMinutes dk önce · Titreşim"
        else -> "$reminderMinutes dk önce · ${BuiltInSounds.findById(preReminderSoundId).title}"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header + Live Summary
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    VakitIconBadge(
                        iconRes = prayerIconRes(initialConfig.prayerType),
                        active = anyOn
                    )
                    Spacer(modifier = Modifier.width(11.dp))
                    Column {
                        Text(
                            text = "${initialConfig.prayerType.turkishName} · $prayerTimeDisplay",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Vakitte: $onTimeLiveSummary",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                            color = if (onTimeEnabled) green else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Öncesinde: $preLiveSummary",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                            color = if (preReminderOn) green else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (initialConfig.prayerType == PrayerType.OGLE && isFridayOgleSuppressed) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = green.copy(alpha = 0.11f),
                    border = BorderStroke(0.8.dp, green.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Cuma Cami Modu açık olduğu için Cuma günleri Öğle ezanı susturulur; diğer günler bu ayar çalışır.",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }

            // Clear 2-Tab Switcher: Vakit Geldiğinde vs Vakitten Önce
            VakitSegmentedBar(
                labels = listOf("Vakit Geldiğinde", "Vakitten Önce"),
                selectedIndex = if (activeTab == PrayerAlertSheetTab.ON_TIME) 0 else 1,
                onSelect = { idx ->
                    activeTab = if (idx == 0) PrayerAlertSheetTab.ON_TIME else PrayerAlertSheetTab.PRE_REMINDER
                },
                testTags = listOf("sheet_tab_on_time", "sheet_tab_pre_reminder")
            )

            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    if (!animLevel.allowsMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        fadeIn(tween(animLevel.duration(180, 90), easing = FastOutSlowInEasing)) togetherWith
                            fadeOut(tween(animLevel.duration(140, 75)))
                    }
                },
                label = "sheet_section_switch"
            ) { tab ->
                if (tab == PrayerAlertSheetTab.ON_TIME) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        VakitGroupedCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    VakitIconBadge(
                                        iconRes = R.drawable.ic_vakit_bell,
                                        active = onTimeEnabled
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Vakit Geldiğinde Uyarı",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (onTimeEnabled) "Vakit girdiğinde uyarır" else "Vakit girdiğinde sessiz kalır",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    VakitSwitch(
                                        checked = onTimeEnabled,
                                        onCheckedChange = { onTimeEnabled = it },
                                        modifier = Modifier.testTag("sheet_on_time_switch")
                                    )
                                }

                                AnimatedVisibility(
                                    visible = onTimeEnabled,
                                    enter = if (animLevel.allowsMotion) {
                                        expandVertically(tween(animLevel.duration(220, 120))) + fadeIn(tween(animLevel.duration(180, 100)))
                                    } else EnterTransition.None,
                                    exit = if (animLevel.allowsMotion) {
                                        shrinkVertically(tween(animLevel.duration(180, 100))) + fadeOut(tween(animLevel.duration(140, 80)))
                                    } else ExitTransition.None
                                ) {
                                    VakitOptionChipRow(
                                        labels = listOf("Sesli", "Titreşim"),
                                        selectedIndex = if (onTimeVibrateOnly) 1 else 0,
                                        onSelect = { onTimeVibrateOnly = it == 1 },
                                        testTags = listOf("alert_mode_sound", "alert_mode_vibrate"),
                                        modifier = Modifier.padding(top = 10.dp)
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = onTimeEnabled && !onTimeVibrateOnly,
                            enter = if (animLevel.allowsMotion) {
                                expandVertically(tween(animLevel.duration(220, 110))) + fadeIn(tween(animLevel.duration(180, 90)))
                            } else EnterTransition.None,
                            exit = if (animLevel.allowsMotion) {
                                shrinkVertically(tween(animLevel.duration(180, 90))) + fadeOut(tween(animLevel.duration(140, 80)))
                            } else ExitTransition.None
                        ) {
                            SheetSoundPickerBlock(
                                selectedCategory = onTimeSoundCategory,
                                onSelectCategory = { onTimeSoundCategory = it },
                                selectedSoundId = onTimeSoundId,
                                onSelectSound = { onTimeSoundId = it },
                                playingSoundId = playingSoundId,
                                onToggleBuiltInPreview = onToggleBuiltInPreview,
                                tabTagPrefix = "sheet_sound_tab",
                                itemTagPrefix = "sheet_sound",
                                previewTagPrefix = "sheet_preview"
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        VakitGroupedCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    VakitIconBadge(
                                        iconRes = R.drawable.ic_vakit_clock,
                                        active = preReminderOn
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Vakitten Önce Hatırlat",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (preReminderOn) {
                                                "Vakitten $reminderMinutes dk önce uyarır"
                                            } else {
                                                "Kapalı · Vakitten önce uyarı yok"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    VakitSwitch(
                                        checked = preReminderOn,
                                        onCheckedChange = { preReminderOn = it },
                                        modifier = Modifier.testTag("sheet_pre_reminder_switch")
                                    )
                                }

                                AnimatedVisibility(
                                    visible = preReminderOn,
                                    enter = if (animLevel.allowsMotion) {
                                        expandVertically(tween(animLevel.duration(220, 120))) + fadeIn(tween(animLevel.duration(180, 100)))
                                    } else EnterTransition.None,
                                    exit = if (animLevel.allowsMotion) {
                                        shrinkVertically(tween(animLevel.duration(180, 100))) + fadeOut(tween(animLevel.duration(140, 80)))
                                    } else ExitTransition.None
                                ) {
                                    val options = UserPreferences.PRE_REMINDER_OPTIONS.reversed() // 3, 5, 10, 15, 20, 30
                                    Column(
                                        modifier = Modifier.padding(top = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Kaç Dakika Önce?",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        options.chunked(3).forEach { rowOpts ->
                                            VakitOptionChipRow(
                                                labels = rowOpts.map { "$it dk" },
                                                selectedIndex = rowOpts.indexOf(reminderMinutes),
                                                onSelect = { idx -> reminderMinutes = rowOpts[idx] },
                                                testTags = rowOpts.map { "reminder_chip_$it" }
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "Ön Hatırlatma Şekli",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        VakitOptionChipRow(
                                            labels = listOf("Sesli", "Titreşim"),
                                            selectedIndex = if (preReminderVibrateOnly) 1 else 0,
                                            onSelect = { preReminderVibrateOnly = it == 1 },
                                            testTags = listOf("sheet_pre_mode_sound", "sheet_pre_mode_vibrate")
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = preReminderOn && !preReminderVibrateOnly,
                            enter = if (animLevel.allowsMotion) {
                                expandVertically(tween(animLevel.duration(220, 110))) + fadeIn(tween(animLevel.duration(180, 90)))
                            } else EnterTransition.None,
                            exit = if (animLevel.allowsMotion) {
                                shrinkVertically(tween(animLevel.duration(180, 90))) + fadeOut(tween(animLevel.duration(140, 80)))
                            } else ExitTransition.None
                        ) {
                            SheetSoundPickerBlock(
                                selectedCategory = preSoundCategory,
                                onSelectCategory = { preSoundCategory = it },
                                selectedSoundId = preReminderSoundId,
                                onSelectSound = { preReminderSoundId = it },
                                playingSoundId = playingSoundId,
                                onToggleBuiltInPreview = onToggleBuiltInPreview,
                                tabTagPrefix = "sheet_pre_sound_tab",
                                itemTagPrefix = "sheet_pre_sound",
                                previewTagPrefix = "sheet_pre_preview"
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Button(
                onClick = {
                    val resolvedMode = when {
                        !onTimeEnabled -> AlertMode.SILENT
                        onTimeVibrateOnly -> AlertMode.VIBRATE
                        else -> AlertMode.SOUND
                    }
                    val resolvedPreMode = if (preReminderVibrateOnly) AlertMode.VIBRATE else AlertMode.SOUND
                    onSave(
                        initialConfig.copy(
                            alertMode = resolvedMode,
                            soundId = onTimeSoundId,
                            customRingtoneUri = null,
                            customRingtoneName = null,
                            preReminderMinutes = if (preReminderOn) reminderMinutes else 0,
                            preReminderMode = resolvedPreMode,
                            preReminderSoundId = preReminderSoundId
                        )
                    )
                    onDismiss()
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDark) VakitBrandColors.GunPaper else MaterialTheme.colorScheme.onSurface,
                    contentColor = if (isDark) VakitBrandColors.GunInk else MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_prayer_alert_button")
            ) {
                Text(
                    text = stringResource(R.string.save_button),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
private fun SheetSoundPickerBlock(
    selectedCategory: SoundCategory,
    onSelectCategory: (SoundCategory) -> Unit,
    selectedSoundId: String,
    onSelectSound: (String) -> Unit,
    playingSoundId: String?,
    onToggleBuiltInPreview: (String) -> Unit,
    tabTagPrefix: String,
    itemTagPrefix: String,
    previewTagPrefix: String
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        VakitSegmentedBar(
            labels = listOf("Bildirim Zili", "Gerçek Ezan"),
            selectedIndex = if (selectedCategory == SoundCategory.CHIME) 0 else 1,
            onSelect = { idx ->
                onSelectCategory(if (idx == 0) SoundCategory.CHIME else SoundCategory.EZAN)
            },
            testTags = listOf("${tabTagPrefix}_chime", "${tabTagPrefix}_ezan")
        )

        VakitGroupedCard {
            AnimatedContent(
                targetState = selectedCategory,
                transitionSpec = {
                    if (!animLevel.allowsMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        fadeIn(tween(animLevel.duration(180, 100), easing = FastOutSlowInEasing)) togetherWith
                            fadeOut(tween(animLevel.duration(140, 80)))
                    }
                },
                label = "sheet_sound_list_$tabTagPrefix"
            ) { cat ->
                val sounds = BuiltInSounds.all.filter { it.category == cat }
                Column(modifier = Modifier.fillMaxWidth()) {
                    sounds.forEachIndexed { idx, sound ->
                        val isSelected = selectedSoundId == sound.id
                        val isPlaying = playingSoundId == sound.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                                .clickable { onSelectSound(sound.id) }
                                .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
                                .testTag("${itemTagPrefix}_${sound.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.size(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Transparent,
                                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.size(20.dp)
                                ) {}
                                VakitGreenCheckCircle(visible = isSelected, size = 22.dp)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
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
                                onClick = { onToggleBuiltInPreview(sound.id) },
                                modifier = Modifier.testTag("${previewTagPrefix}_${sound.id}")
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
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        if (idx < sounds.lastIndex) {
                            VakitInsetDivider(startPadding = 52.dp)
                        }
                    }
                }
            }
        }
    }
}
