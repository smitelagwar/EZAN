package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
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
import com.example.ui.theme.LocalElderlyReadingMode
import com.example.ui.theme.TabularTimeStyle

fun iconForPrayer(type: PrayerType): ImageVector = when (type) {
    PrayerType.IMSAK -> Icons.Rounded.NightsStay
    PrayerType.GUNES -> Icons.Rounded.WbTwilight
    PrayerType.OGLE -> Icons.Rounded.WbSunny
    PrayerType.IKINDI -> Icons.Rounded.LightMode
    PrayerType.AKSAM -> Icons.Rounded.DarkMode
    PrayerType.YATSI -> Icons.Rounded.Bedtime
}

@Composable
fun VakitlerScreen(
    state: VakitUiState,
    onOpenCityPicker: () -> Unit,
    onSyncNow: () -> Unit,
    onCycleAlertMode: (PrayerType) -> Unit,
    onConfigurePrayer: (PrayerType) -> Unit,
    modifier: Modifier = Modifier
) {
    val entries = state.todayTimes.orderedEntries()
    val preReminderEnabled = state.preferences.preReminderEnabled
    val elderlyMode = LocalElderlyReadingMode.current
    val isFridayToday = com.example.domain.DiyanetPrayerCalculator.nowInTurkey()
        .get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.FRIDAY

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

        if (isTwoPaneLandscape) {
            val heroDensity = if (availHeight < 420.dp) HeroDensity.COMPACT else HeroDensity.STANDARD
            val rowCompact = availHeight < 440.dp
            val rowGap = if (rowCompact) 5.dp else 8.dp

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
                    density = heroDensity,
                    fillHeight = true,
                    modifier = Modifier
                        .weight(0.47f)
                        .fillMaxHeight()
                )

                Column(
                    modifier = Modifier
                        .weight(0.53f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(rowGap)
                ) {
                    ScheduleSectionHeader(compact = rowCompact)
                    entries.forEach { (type, timeStr) ->
                        val config = state.preferences.alertConfigs[type] ?: PrayerAlertConfig(type)
                        PrayerTimeRowCard(
                            prayerType = type,
                            timeDisplay = timeStr,
                            config = config,
                            preReminderEnabled = preReminderEnabled,
                            isFridayBadge = isFridayToday && type == PrayerType.OGLE,
                            isNext = state.countdown.nextPrayer == type,
                            isCurrent = state.countdown.currentPeriod == type,
                            compact = rowCompact,
                            onClick = { onConfigurePrayer(type) },
                            onQuickToggleAlert = { onCycleAlertMode(type) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }
                }
            }
        } else {
            // Portrait phones & tablets: dynamically scale hero & distribute all 6 prayer cards
            // evenly to fill 100% of available height with ZERO vertical scrolling!
            val heroDensity = when {
                elderlyMode && availHeight < 760.dp -> HeroDensity.COMPACT
                availHeight < 630.dp -> HeroDensity.COMPACT
                availHeight < 790.dp -> HeroDensity.STANDARD
                else -> HeroDensity.SPACIOUS
            }
            val rowCompact = availHeight < 670.dp
            val outerVerticalPad = if (availHeight < 630.dp) 6.dp else 10.dp
            val outerHorizontalPad = if (availWidth < 360.dp) 12.dp else 16.dp
            val rowGap = when {
                availHeight < 610.dp -> 5.dp
                availHeight < 730.dp -> 6.dp
                else -> 8.dp
            }
            // Only enable scroll fallback on tiny split-screen multi-window (< 500dp portrait)
            // where 6 x 48dp accessible touch rows + hero physically cannot fit without clipping.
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
                        density = HeroDensity.COMPACT
                    )
                    ScheduleSectionHeader(compact = true)
                    entries.forEach { (type, timeStr) ->
                        val config = state.preferences.alertConfigs[type] ?: PrayerAlertConfig(type)
                        PrayerTimeRowCard(
                            prayerType = type,
                            timeDisplay = timeStr,
                            config = config,
                            preReminderEnabled = preReminderEnabled,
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
                    verticalArrangement = Arrangement.spacedBy(rowGap)
                ) {
                    VakitHeroCard(
                        city = state.selectedCity,
                        todayTimes = state.todayTimes,
                        countdown = state.countdown,
                        cachedOfflineDaysCount = state.cachedOfflineDaysCount,
                        isSyncing = state.isSyncing,
                        onSelectCityClick = onOpenCityPicker,
                        onSyncClick = onSyncNow,
                        density = heroDensity
                    )

                    ScheduleSectionHeader(compact = rowCompact)

                    // All 6 prayer rows dynamically share the exact remaining screen height!
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(rowGap)
                    ) {
                        entries.forEach { (type, timeStr) ->
                            val config = state.preferences.alertConfigs[type] ?: PrayerAlertConfig(type)
                            PrayerTimeRowCard(
                                prayerType = type,
                                timeDisplay = timeStr,
                                config = config,
                                preReminderEnabled = preReminderEnabled,
                                isFridayBadge = isFridayToday && type == PrayerType.OGLE,
                                isNext = state.countdown.nextPrayer == type,
                                isCurrent = state.countdown.currentPeriod == type,
                                compact = rowCompact,
                                onClick = { onConfigurePrayer(type) },
                                onQuickToggleAlert = { onCycleAlertMode(type) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleSectionHeader(compact: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = if (compact) 0.dp else 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.todays_schedule_title),
            style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "Ayarlamak için vakte dokunun",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PrayerTimeRowCard(
    prayerType: PrayerType,
    timeDisplay: String,
    config: PrayerAlertConfig,
    preReminderEnabled: Boolean,
    isFridayBadge: Boolean,
    isNext: Boolean,
    isCurrent: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    onQuickToggleAlert: () -> Unit,
    modifier: Modifier = Modifier
) {
    val elderlyMode = LocalElderlyReadingMode.current
    val containerColor by animateColorAsState(
        targetValue = when {
            isNext -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (elderlyMode) 0.90f else 0.72f)
            isCurrent -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (elderlyMode) 0.88f else 0.7f)
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = tween(300),
        label = "prayer_row_bg"
    )

    val borderStroke = when {
        isNext -> BorderStroke(if (elderlyMode) 2.dp else 1.5.dp, MaterialTheme.colorScheme.primary)
        isCurrent -> BorderStroke(if (elderlyMode) 1.5.dp else 1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.75f))
        else -> BorderStroke(
            if (elderlyMode) 1.2.dp else 1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (elderlyMode) 0.95f else 0.65f)
        )
    }

    val alertIcon = when (config.alertMode) {
        AlertMode.SOUND -> Icons.Rounded.NotificationsActive
        AlertMode.VIBRATE -> Icons.Rounded.Vibration
        AlertMode.SILENT -> Icons.Rounded.NotificationsOff
    }
    val alertTint = when (config.alertMode) {
        AlertMode.SOUND -> MaterialTheme.colorScheme.primary
        AlertMode.VIBRATE -> MaterialTheme.colorScheme.secondary
        AlertMode.SILENT -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (elderlyMode) 0.75f else 0.5f)
    }

    val cornerRadius = if (compact) 15.dp else 18.dp
    val iconBoxSize = if (compact) 34.dp else 38.dp
    val iconSize = if (compact) 18.dp else 20.dp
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
        tonalElevation = if (isNext) 2.dp else 0.dp,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(cornerRadius))
            .clickable(onClick = onClick)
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
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        shape = RoundedCornerShape(if (compact) 10.dp else 12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = iconForPrayer(prayerType),
                    contentDescription = null,
                    tint = if (isNext) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(iconSize)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (isFridayBadge) "${prayerType.turkishName} · Cuma" else prayerType.turkishName,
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
                            else -> MaterialTheme.typography.titleMedium
                        },
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    if (isNext) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = "Sıradaki",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = if (elderlyMode) 11.sp else 10.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onPrimary,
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
                val reminderPart = if (preReminderEnabled &&
                    config.preReminderMinutes > 0 &&
                    config.alertMode != AlertMode.SILENT
                ) {
                    " · ${config.preReminderMinutes} dk önce"
                } else {
                    ""
                }
                Text(
                    text = "${config.effectiveSoundLabel}$reminderPart",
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
                    fontWeight = if (elderlyMode) FontWeight.Bold else TabularTimeStyle.fontWeight
                ),
                color = if (isNext) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1
            )

            IconButton(
                onClick = onQuickToggleAlert,
                modifier = Modifier.testTag("toggle_alert_${prayerType.key}")
            ) {
                Icon(
                    imageVector = alertIcon,
                    contentDescription = "${prayerType.turkishName} ${stringResource(R.string.toggle_alert_cd)}",
                    tint = alertTint,
                    modifier = Modifier.size(if (compact) 20.dp else 22.dp)
                )
            }
        }
    }
}
