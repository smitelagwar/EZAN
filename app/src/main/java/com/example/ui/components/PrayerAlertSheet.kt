package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.AlertMode
import com.example.model.BuiltInSounds
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.model.SoundCategory
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.TabularTimeStyle
import com.example.ui.util.SyncDialogWindowBrightness

enum class PrayerAlertSheetTab {
    ON_TIME,
    PRE_REMINDER
}

private enum class PopupViewMode {
    MAIN,
    ON_TIME_SOUND,
    PRE_REMINDER_SOUND
}

private val QuickReminderMinutes = listOf(5, 10, 15, 30)

/**
 * Centered floating Prayer Alert Pop-up with 3 strictly bounded categories:
 * 1. VAKİTTE UYARI (Sesli / Titreşim / Sessiz + inline sound selector)
 * 2. ÖN HATIRLATMA (Toggle + progressive disclosure for minutes, mode & sound)
 * 3. SADECE BUGÜN (One-day skip override, clearly separated from permanent rules)
 */
@Composable
fun PrayerAlertSheet(
    initialConfig: PrayerAlertConfig,
    prayerTimeDisplay: String,
    playingSoundId: String?,
    onToggleBuiltInPreview: (String) -> Unit,
    onSave: (PrayerAlertConfig) -> Unit,
    onDismiss: () -> Unit,
    initialTab: PrayerAlertSheetTab = PrayerAlertSheetTab.ON_TIME,
    isFridayOgleSuppressed: Boolean = false,
    isSkippedToday: Boolean = false,
    onToggleSkipToday: (() -> Unit)? = null
) {
    val green = vakitSuccessGreen()
    val isDark = LocalIsDarkTheme.current
    val animLevel = LocalAnimationLevel.current

    var viewMode by remember(initialConfig) { mutableStateOf(PopupViewMode.MAIN) }

    // Category 1: On-Time state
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

    // Category 2: Pre-Reminder state (completely independent)
    var preReminderOn by remember(initialConfig) {
        mutableStateOf(initialConfig.preReminderMinutes > 0 && initialConfig.preReminderMode != AlertMode.SILENT)
    }
    var reminderMinutes by remember(initialConfig) {
        mutableIntStateOf(if (initialConfig.preReminderMinutes > 0) initialConfig.preReminderMinutes else 15)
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

    val anyActive = (onTimeEnabled || preReminderOn) && !isSkippedToday

    // Crisp spring pop-in animation
    val popProgress = remember { Animatable(if (animLevel.allowsMotion) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (animLevel.allowsMotion) {
            popProgress.animateTo(
                targetValue = 1f,
                animationSpec = if (animLevel.allowsRichMotion) {
                    spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
                } else {
                    tween(150, easing = FastOutSlowInEasing)
                }
            )
        }
    }

    // Distinct 3-tier surface palette so every category border is unmistakably clear
    val shellBg = if (isDark) Color(0xFF111517) else Color(0xFFF2F4F3)
    val shellBorder = if (isDark) Color(0xFF283137) else MaterialTheme.colorScheme.outlineVariant
    val cardBg = if (isDark) Color(0xFF191F23) else Color.White
    val cardBorder = if (isDark) Color(0xFF2D373E) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
    val wellBg = if (isDark) Color(0xFF101417) else Color(0xFFEAEFED)
    val dividerColor = if (isDark) Color(0xFF252E33) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        SyncDialogWindowBrightness()
        // Inside sound sub-view, hardware Back smoothly steps back to the main 3-category pop-up
        BackHandler(enabled = viewMode != PopupViewMode.MAIN) {
            viewMode = PopupViewMode.MAIN
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .widthIn(max = 420.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = shellBg,
                border = BorderStroke(1.dp, shellBorder),
                shadowElevation = 20.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 640.dp)
                    .graphicsLayer {
                        val p = popProgress.value
                        alpha = p.coerceIn(0f, 1f)
                        val s = 0.92f + 0.08f * p
                        scaleX = s
                        scaleY = s
                    }
                    .testTag("prayer_alert_popup")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // 1. PINNED HEADER ZONE
                    PopupHeaderBar(
                        viewMode = viewMode,
                        prayerType = initialConfig.prayerType,
                        prayerTimeDisplay = prayerTimeDisplay,
                        anyActive = anyActive,
                        onBackToMain = { viewMode = PopupViewMode.MAIN },
                        onDismiss = onDismiss
                    )

                    HorizontalDivider(thickness = 0.8.dp, color = dividerColor)

                    // 2. BOUNDED BODY (Switches smoothly between 3-Category Main & Inline Sound Picker)
                    AnimatedContent(
                        targetState = viewMode,
                        transitionSpec = {
                            if (!animLevel.allowsMotion) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                                val enteringSub = targetState != PopupViewMode.MAIN
                                val enterSlide = slideInHorizontally(
                                    tween(animLevel.duration(210, 110), easing = VakitMotionEase)
                                ) { w -> if (enteringSub) (w * 0.24f).toInt() else -(w * 0.24f).toInt() }
                                val exitSlide = slideOutHorizontally(
                                    tween(animLevel.duration(150, 80), easing = FastOutSlowInEasing)
                                ) { w -> if (enteringSub) -(w * 0.16f).toInt() else (w * 0.16f).toInt() }
                                (enterSlide + fadeIn(tween(animLevel.duration(170, 90)))) togetherWith
                                    (exitSlide + fadeOut(tween(animLevel.duration(110, 70))))
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        label = "prayer_popup_view_mode"
                    ) { mode ->
                        val scrollState = rememberScrollState()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(scrollState)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            when (mode) {
                                PopupViewMode.MAIN -> {
                                    if (initialConfig.prayerType == PrayerType.OGLE && isFridayOgleSuppressed) {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = green.copy(alpha = 0.11f),
                                            border = BorderStroke(0.9.dp, green.copy(alpha = 0.36f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "Cuma Cami Modu açık olduğu için Cuma günleri Öğle ezanı susturulur; diğer günler bu ayar çalışır.",
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontSize = 12.sp,
                                                    lineHeight = 16.5.sp
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                            )
                                        }
                                    }

                                    // CATEGORY 1: VAKİTTE UYARI
                                    val onTimeStatusText = when {
                                        !onTimeEnabled -> "Sessiz"
                                        onTimeVibrateOnly -> "Titreşim"
                                        else -> "Sesli"
                                    }
                                    val onTimeStatusColor = when {
                                        !onTimeEnabled -> MaterialTheme.colorScheme.onSurfaceVariant
                                        onTimeVibrateOnly -> if (isDark) VakitBrandColors.GoldStart else Color(0xFFA86B0A)
                                        else -> green
                                    }
                                    PopupCategoryBox(
                                        iconRes = R.drawable.ic_vakit_bell,
                                        title = "VAKİTTE UYARI",
                                        accentColor = if (onTimeEnabled) onTimeStatusColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                        cardBg = cardBg,
                                        borderColor = if (initialTab == PrayerAlertSheetTab.ON_TIME && onTimeEnabled) {
                                            green.copy(alpha = 0.34f)
                                        } else {
                                            cardBorder
                                        },
                                        dividerColor = dividerColor,
                                        testTag = "popup_category_on_time",
                                        headerTrailing = {
                                            PopupStatusPill(
                                                label = onTimeStatusText,
                                                accentColor = onTimeStatusColor
                                            )
                                        }
                                    ) {
                                        PopupSegmentedChoice(
                                            items = listOf(
                                                PopupChoiceItem("Sesli", R.drawable.ic_vakit_volume, "sheet_quick_sound"),
                                                PopupChoiceItem("Titreşim", R.drawable.ic_vakit_vibrate, "sheet_quick_vibrate"),
                                                PopupChoiceItem("Sessiz", R.drawable.ic_vakit_silent, "sheet_quick_silent")
                                            ),
                                            selectedIndex = when {
                                                !onTimeEnabled -> 2
                                                onTimeVibrateOnly -> 1
                                                else -> 0
                                            },
                                            wellBg = wellBg,
                                            onSelect = { idx ->
                                                when (idx) {
                                                    0 -> {
                                                        onTimeEnabled = true
                                                        onTimeVibrateOnly = false
                                                    }
                                                    1 -> {
                                                        onTimeEnabled = true
                                                        onTimeVibrateOnly = true
                                                    }
                                                    else -> {
                                                        onTimeEnabled = false
                                                    }
                                                }
                                            }
                                        )

                                        AnimatedVisibility(
                                            visible = onTimeEnabled && !onTimeVibrateOnly,
                                            enter = if (animLevel.allowsMotion) {
                                                expandVertically(tween(animLevel.duration(200, 100))) +
                                                    fadeIn(tween(animLevel.duration(160, 80)))
                                            } else EnterTransition.None,
                                            exit = if (animLevel.allowsMotion) {
                                                shrinkVertically(tween(animLevel.duration(160, 80))) +
                                                    fadeOut(tween(animLevel.duration(120, 70)))
                                            } else ExitTransition.None
                                        ) {
                                            val currentSound = BuiltInSounds.findById(onTimeSoundId)
                                            Column {
                                                HorizontalDivider(
                                                    modifier = Modifier.padding(vertical = 6.dp),
                                                    thickness = 0.6.dp,
                                                    color = dividerColor
                                                )
                                                PopupSoundSummaryRow(
                                                    soundTitle = currentSound.title,
                                                    categoryLabel = if (currentSound.category == SoundCategory.EZAN) "Ezan" else "Zil",
                                                    isPlaying = playingSoundId == currentSound.id,
                                                    onTogglePreview = { onToggleBuiltInPreview(currentSound.id) },
                                                    onOpenPicker = { viewMode = PopupViewMode.ON_TIME_SOUND },
                                                    rowTag = "popup_on_time_sound_row",
                                                    previewTag = "popup_on_time_preview_btn"
                                                )
                                            }
                                        }
                                    }

                                    // CATEGORY 2: ÖN HATIRLATMA
                                    PopupCategoryBox(
                                        iconRes = R.drawable.ic_vakit_clock,
                                        title = "ÖN HATIRLATMA",
                                        subtitle = if (preReminderOn) null else "Kapalı",
                                        accentColor = if (preReminderOn) green else MaterialTheme.colorScheme.onSurfaceVariant,
                                        cardBg = cardBg,
                                        borderColor = if (preReminderOn || initialTab == PrayerAlertSheetTab.PRE_REMINDER) {
                                            green.copy(alpha = if (preReminderOn) 0.40f else 0.30f)
                                        } else {
                                            cardBorder
                                        },
                                        dividerColor = dividerColor,
                                        showHeaderDivider = preReminderOn,
                                        testTag = "popup_category_pre_reminder",
                                        headerTrailing = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                if (preReminderOn) {
                                                    PopupStatusPill(
                                                        label = "$reminderMinutes dk",
                                                        accentColor = green
                                                    )
                                                }
                                                VakitSwitch(
                                                    checked = preReminderOn,
                                                    onCheckedChange = { preReminderOn = it },
                                                    modifier = Modifier.testTag("sheet_pre_reminder_switch")
                                                )
                                            }
                                        }
                                    ) {
                                        AnimatedVisibility(
                                            visible = preReminderOn,
                                            enter = if (animLevel.allowsMotion) {
                                                expandVertically(tween(animLevel.duration(220, 110))) +
                                                    fadeIn(tween(animLevel.duration(170, 90)))
                                            } else EnterTransition.None,
                                            exit = if (animLevel.allowsMotion) {
                                                shrinkVertically(tween(animLevel.duration(170, 90))) +
                                                    fadeOut(tween(animLevel.duration(120, 70)))
                                            } else ExitTransition.None
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(
                                                        text = "Kaç dakika önce?",
                                                        style = MaterialTheme.typography.labelMedium.copy(
                                                            fontWeight = FontWeight.Medium
                                                        ),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    PopupSegmentedChoice(
                                                        items = QuickReminderMinutes.map { mins ->
                                                            PopupChoiceItem(
                                                                label = "$mins dk",
                                                                iconRes = null,
                                                                testTag = "reminder_chip_$mins"
                                                            )
                                                        },
                                                        selectedIndex = QuickReminderMinutes.indexOf(reminderMinutes),
                                                        wellBg = wellBg,
                                                        onSelect = { idx -> reminderMinutes = QuickReminderMinutes[idx] }
                                                    )
                                                }

                                                PopupSegmentedChoice(
                                                    items = listOf(
                                                        PopupChoiceItem("Sesli", R.drawable.ic_vakit_volume, "sheet_pre_mode_sound"),
                                                        PopupChoiceItem("Titreşim", R.drawable.ic_vakit_vibrate, "sheet_pre_mode_vibrate")
                                                    ),
                                                    selectedIndex = if (preReminderVibrateOnly) 1 else 0,
                                                    wellBg = wellBg,
                                                    onSelect = { idx -> preReminderVibrateOnly = idx == 1 }
                                                )

                                                AnimatedVisibility(
                                                    visible = !preReminderVibrateOnly,
                                                    enter = if (animLevel.allowsMotion) {
                                                        expandVertically(tween(animLevel.duration(190, 90))) +
                                                            fadeIn(tween(animLevel.duration(150, 80)))
                                                    } else EnterTransition.None,
                                                    exit = if (animLevel.allowsMotion) {
                                                        shrinkVertically(tween(animLevel.duration(150, 80))) +
                                                            fadeOut(tween(animLevel.duration(110, 70)))
                                                    } else ExitTransition.None
                                                ) {
                                                    val preSound = BuiltInSounds.findById(preReminderSoundId)
                                                    Column {
                                                        HorizontalDivider(
                                                            modifier = Modifier.padding(bottom = 10.dp),
                                                            thickness = 0.6.dp,
                                                            color = dividerColor
                                                        )
                                                        PopupSoundSummaryRow(
                                                            soundTitle = preSound.title,
                                                            categoryLabel = if (preSound.category == SoundCategory.EZAN) "Ezan" else "Zil",
                                                            isPlaying = playingSoundId == preSound.id,
                                                            onTogglePreview = { onToggleBuiltInPreview(preSound.id) },
                                                            onOpenPicker = { viewMode = PopupViewMode.PRE_REMINDER_SOUND },
                                                            rowTag = "popup_pre_sound_row",
                                                            previewTag = "popup_pre_preview_btn"
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // CATEGORY 3: SADECE BUGÜN (One-Day Override — compact single-card boundary)
                                    if (onToggleSkipToday != null) {
                                        val coral = VakitBrandColors.CoralEnd
                                        Surface(
                                            shape = RoundedCornerShape(18.dp),
                                            color = if (isSkippedToday) {
                                                coral.copy(alpha = if (isDark) 0.11f else 0.07f)
                                            } else {
                                                cardBg
                                            },
                                            border = BorderStroke(
                                                1.dp,
                                                if (isSkippedToday) coral.copy(alpha = 0.55f) else cardBorder
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("popup_category_today")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 52.dp)
                                                    .clip(RoundedCornerShape(18.dp))
                                                    .clickable { onToggleSkipToday() }
                                                    .padding(horizontal = 13.dp, vertical = 8.dp)
                                                    .testTag("sheet_skip_today_row"),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Icon(
                                                            painter = painterResource(R.drawable.ic_vakit_bell_off),
                                                            contentDescription = null,
                                                            tint = if (isSkippedToday) coral else MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                        Text(
                                                            text = if (isSkippedToday) "SADECE BUGÜN · ATLANDI" else "SADECE BUGÜN",
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontSize = 10.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                letterSpacing = 0.85.sp
                                                            ),
                                                            color = if (isSkippedToday) coral else MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Text(
                                                        text = if (isSkippedToday) "Bugün çalmayacak (Yarın açılır)" else "Bugün bu vakti atla",
                                                        style = MaterialTheme.typography.titleSmall.copy(
                                                            fontSize = 14.sp,
                                                            fontWeight = FontWeight.SemiBold
                                                        ),
                                                        color = if (isSkippedToday) coral else MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                VakitSwitch(
                                                    checked = isSkippedToday,
                                                    onCheckedChange = { onToggleSkipToday() },
                                                    modifier = Modifier.testTag("sheet_skip_today_switch")
                                                )
                                            }
                                        }
                                    }
                                }

                                PopupViewMode.ON_TIME_SOUND -> {
                                    PopupSoundPickerBody(
                                        selectedCategory = onTimeSoundCategory,
                                        onSelectCategory = { onTimeSoundCategory = it },
                                        selectedSoundId = onTimeSoundId,
                                        onSelectSound = { onTimeSoundId = it },
                                        playingSoundId = playingSoundId,
                                        onToggleBuiltInPreview = onToggleBuiltInPreview,
                                        cardBg = cardBg,
                                        cardBorder = cardBorder,
                                        wellBg = wellBg,
                                        dividerColor = dividerColor,
                                        tabTagPrefix = "sheet_sound_tab",
                                        itemTagPrefix = "sheet_sound",
                                        previewTagPrefix = "sheet_preview"
                                    )
                                }

                                PopupViewMode.PRE_REMINDER_SOUND -> {
                                    PopupSoundPickerBody(
                                        selectedCategory = preSoundCategory,
                                        onSelectCategory = { preSoundCategory = it },
                                        selectedSoundId = preReminderSoundId,
                                        onSelectSound = { preReminderSoundId = it },
                                        playingSoundId = playingSoundId,
                                        onToggleBuiltInPreview = onToggleBuiltInPreview,
                                        cardBg = cardBg,
                                        cardBorder = cardBorder,
                                        wellBg = wellBg,
                                        dividerColor = dividerColor,
                                        tabTagPrefix = "sheet_pre_sound_tab",
                                        itemTagPrefix = "sheet_pre_sound",
                                        previewTagPrefix = "sheet_pre_preview"
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(thickness = 0.8.dp, color = dividerColor)

                    // 3. PINNED FOOTER ZONE (Strictly limited, unmistakable actions)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (viewMode == PopupViewMode.MAIN) {
                            OutlinedButton(
                                onClick = onDismiss,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, cardBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier
                                    .weight(0.9f)
                                    .heightIn(min = 48.dp)
                                    .testTag("popup_cancel_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.cancel_button),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                    maxLines = 1
                                )
                            }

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
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isDark) VakitBrandColors.GunPaper else MaterialTheme.colorScheme.onSurface,
                                    contentColor = if (isDark) VakitBrandColors.GunInk else MaterialTheme.colorScheme.surface
                                ),
                                modifier = Modifier
                                    .weight(1.35f)
                                    .heightIn(min = 48.dp)
                                    .testTag("save_prayer_alert_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.save_button),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1
                                )
                            }
                        } else {
                            Button(
                                onClick = { viewMode = PopupViewMode.MAIN },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isDark) VakitBrandColors.GunPaper else MaterialTheme.colorScheme.onSurface,
                                    contentColor = if (isDark) VakitBrandColors.GunInk else MaterialTheme.colorScheme.surface
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("popup_sound_done_button")
                            ) {
                                Text(
                                    text = "Tamam",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PopupHeaderBar(
    viewMode: PopupViewMode,
    prayerType: PrayerType,
    prayerTimeDisplay: String,
    anyActive: Boolean,
    onBackToMain: () -> Unit,
    onDismiss: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (viewMode == PopupViewMode.MAIN) 14.dp else 4.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (viewMode == PopupViewMode.MAIN) {
            VakitIconBadge(
                iconRes = prayerIconRes(prayerType),
                active = anyActive,
                size = 38.dp,
                iconSize = 19.dp
            )
            Spacer(modifier = Modifier.width(11.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = prayerType.turkishName,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = prayerTimeDisplay,
                        style = TabularTimeStyle.copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        } else {
            IconButton(
                onClick = onBackToMain,
                modifier = Modifier.testTag("popup_sound_back_button")
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_vakit_arrow_back),
                    contentDescription = "Geri",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (viewMode == PopupViewMode.ON_TIME_SOUND) "Vakit Sesi" else "Ön Hatırlatma Sesi",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${prayerType.turkishName} · $prayerTimeDisplay",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }

        IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("popup_close_button")
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_vakit_clear),
                    contentDescription = stringResource(R.string.close_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun PopupCategoryBox(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String? = null,
    accentColor: Color,
    cardBg: Color,
    borderColor: Color,
    dividerColor: Color,
    showHeaderDivider: Boolean = true,
    testTag: String,
    headerTrailing: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            painter = painterResource(iconRes),
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.85.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                headerTrailing()
            }

            if (showHeaderDivider) {
                HorizontalDivider(
                    modifier = Modifier.padding(top = 6.dp, bottom = 7.dp),
                    thickness = 0.6.dp,
                    color = dividerColor
                )
            }

            content()
        }
    }
}

@Composable
private fun PopupStatusPill(
    label: String,
    accentColor: Color
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = accentColor.copy(alpha = 0.14f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = accentColor,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
        )
    }
}

private data class PopupChoiceItem(
    val label: String,
    @DrawableRes val iconRes: Int?,
    val testTag: String
)

@Composable
private fun PopupSegmentedChoice(
    items: List<PopupChoiceItem>,
    selectedIndex: Int,
    wellBg: Color,
    onSelect: (Int) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val animLevel = LocalAnimationLevel.current

    Surface(
        shape = RoundedCornerShape(13.dp),
        color = wellBg,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            items.forEachIndexed { idx, item ->
                val selected = idx == selectedIndex
                val pillBg by animateColorAsState(
                    targetValue = if (selected) {
                        if (isDark) VakitBrandColors.GunPaper else MaterialTheme.colorScheme.onSurface
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(animLevel.duration(180), easing = FastOutSlowInEasing),
                    label = "popup_seg_bg_$idx"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (selected) {
                        if (isDark) VakitBrandColors.GunInk else MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = tween(animLevel.duration(180)),
                    label = "popup_seg_fg_$idx"
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = pillBg,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelect(idx) }
                        .testTag(item.testTag)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (item.iconRes != null) {
                            Icon(
                                painter = painterResource(item.iconRes),
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                        }
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PopupSoundSummaryRow(
    soundTitle: String,
    categoryLabel: String,
    isPlaying: Boolean,
    onTogglePreview: () -> Unit,
    onOpenPicker: () -> Unit,
    rowTag: String,
    previewTag: String
) {
    val green = vakitSuccessGreen()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpenPicker)
            .padding(start = 2.dp, end = 2.dp)
            .testTag(rowTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Seçili ses · $categoryLabel",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = soundTitle,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(
            onClick = onTogglePreview,
            modifier = Modifier.testTag(previewTag)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(
                        if (isPlaying) green.copy(alpha = 0.18f)
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(if (isPlaying) R.drawable.ic_vakit_stop else R.drawable.ic_vakit_play),
                    contentDescription = stringResource(
                        if (isPlaying) R.string.preview_stop_cd else R.string.preview_play_cd
                    ),
                    tint = if (isPlaying) green else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        Icon(
            painter = painterResource(R.drawable.ic_vakit_chevron_right),
            contentDescription = "Sesi değiştir",
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun PopupSoundPickerBody(
    selectedCategory: SoundCategory,
    onSelectCategory: (SoundCategory) -> Unit,
    selectedSoundId: String,
    onSelectSound: (String) -> Unit,
    playingSoundId: String?,
    onToggleBuiltInPreview: (String) -> Unit,
    cardBg: Color,
    cardBorder: Color,
    wellBg: Color,
    dividerColor: Color,
    tabTagPrefix: String,
    itemTagPrefix: String,
    previewTagPrefix: String
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PopupSegmentedChoice(
            items = listOf(
                PopupChoiceItem("Bildirim Zili", null, "${tabTagPrefix}_chime"),
                PopupChoiceItem("Gerçek Ezan", null, "${tabTagPrefix}_ezan")
            ),
            selectedIndex = if (selectedCategory == SoundCategory.CHIME) 0 else 1,
            wellBg = wellBg,
            onSelect = { idx ->
                onSelectCategory(if (idx == 0) SoundCategory.CHIME else SoundCategory.EZAN)
            }
        )

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = cardBg,
            border = BorderStroke(1.dp, cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            AnimatedContent(
                targetState = selectedCategory,
                transitionSpec = {
                    if (!animLevel.allowsMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        fadeIn(tween(animLevel.duration(160, 80))) togetherWith
                            fadeOut(tween(animLevel.duration(120, 70)))
                    }
                },
                label = "popup_sound_list_$tabTagPrefix"
            ) { cat ->
                val sounds = BuiltInSounds.all.filter { it.category == cat }
                Column(modifier = Modifier.fillMaxWidth()) {
                    sounds.forEachIndexed { idx, sound ->
                        val isSelected = selectedSoundId == sound.id
                        val isPlaying = playingSoundId == sound.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clickable { onSelectSound(sound.id) }
                                .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
                                .testTag("${itemTagPrefix}_${sound.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.size(22.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Transparent,
                                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.size(19.dp)
                                ) {}
                                VakitGreenCheckCircle(visible = isSelected, size = 21.dp)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sound.title,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontSize = 14.5.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = sound.subtitle,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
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
                                        .size(32.dp)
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
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                        if (idx < sounds.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 48.dp, end = 14.dp),
                                thickness = 0.6.dp,
                                color = dividerColor
                            )
                        }
                    }
                }
            }
        }
    }
}
