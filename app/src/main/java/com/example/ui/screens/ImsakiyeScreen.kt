package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.DailyPrayerTimes
import com.example.model.ReligiousHoliday
import com.example.ui.VakitUiState
import com.example.ui.components.VakitBrandColors
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalElderlyReadingMode
import com.example.ui.theme.TabularCompactTimeStyle
import com.example.ui.theme.VakitSuccessEmeraldDark
import java.util.Calendar

private val SHORT_WEEKDAYS_TR = arrayOf("", "Pz", "Pt", "Sa", "Ça", "Pe", "Cu", "Ct")
private val SHORT_MONTHS_TR = arrayOf(
    "OCA", "ŞUB", "MAR", "NİS", "MAY", "HAZ",
    "TEM", "AĞU", "EYL", "EKİ", "KAS", "ARA"
)

@Composable
fun ImsakiyeScreen(
    state: VakitUiState,
    onShiftMonth: (Int) -> Unit,
    onSyncMonth: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val elderlyMode = LocalElderlyReadingMode.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))

        // 1. Minimal Editorial Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "İmsakiye",
                    style = if (elderlyMode) {
                        MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    } else {
                        MaterialTheme.typography.headlineMedium
                    },
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = state.selectedCity.displayName,
                    style = if (elderlyMode) {
                        MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        MaterialTheme.typography.bodySmall
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (selectedTab == 0) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.testTag("imsakiye_sync_button")
                ) {
                    IconButton(
                        onClick = onSyncMonth,
                        enabled = !state.isSyncing
                    ) {
                        if (state.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_vakit_sync),
                                contentDescription = stringResource(R.string.imsakiye_sync_button),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 2. Modern Borderless Sliding Pill Switcher
        ImsakiyePillSwitcher(
            selectedTab = selectedTab,
            onSelectTab = { selectedTab = it }
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (selectedTab == 0) {
            MonthlyTimetableView(
                year = state.imsakiyeYear,
                month = state.imsakiyeMonth,
                todayIso = state.todayIso,
                days = state.monthlyTimes,
                onShiftMonth = onShiftMonth
            )
        } else {
            ReligiousHolidaysView(holidays = state.holidays)
        }
    }
}

@Composable
private fun ImsakiyePillSwitcher(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PillTabItem(
                label = stringResource(R.string.imsakiye_tab_monthly),
                selected = selectedTab == 0,
                onClick = { onSelectTab(0) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("imsakiye_tab_monthly")
            )
            PillTabItem(
                label = stringResource(R.string.imsakiye_tab_holidays),
                selected = selectedTab == 1,
                onClick = { onSelectTab(1) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("imsakiye_tab_holidays")
            )
        }
    }
}

@Composable
private fun PillTabItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            Color.Transparent
        },
        animationSpec = tween(220),
        label = "pill_tab_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(220),
        label = "pill_tab_fg"
    )

    val elderlyMode = LocalElderlyReadingMode.current
    Box(
        modifier = modifier
            .heightIn(min = if (elderlyMode) 54.dp else 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = if (elderlyMode) 16.sp else 14.sp,
                fontWeight = if (selected || elderlyMode) FontWeight.Bold else FontWeight.Medium
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MonthlyTimetableView(
    year: Int,
    month: Int,
    todayIso: String,
    days: List<DailyPrayerTimes>,
    onShiftMonth: (Int) -> Unit
) {
    val elderlyMode = LocalElderlyReadingMode.current
    val listState = rememberLazyListState()

    val todayIndex = remember(days, todayIso) {
        days.indexOfFirst { it.dateIso == todayIso }
    }
    LaunchedEffect(year, month, todayIndex) {
        if (todayIndex > 0) {
            listState.scrollToItem((todayIndex - 2).coerceAtLeast(0))
        } else {
            listState.scrollToItem(0)
        }
    }

    // Minimal inline month navigation (no heavy bordered card)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = { onShiftMonth(-1) },
            modifier = Modifier.testTag("imsakiye_prev_month")
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_vakit_chevron_left),
                contentDescription = stringResource(R.string.imsakiye_prev_month_cd),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = DiyanetPrayerCalculator.monthYearLabel(year, month),
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = if (elderlyMode) 20.sp else 16.sp,
                fontWeight = FontWeight.Bold
            ),
            color = MaterialTheme.colorScheme.onBackground
        )
        IconButton(
            onClick = { onShiftMonth(1) },
            modifier = Modifier.testTag("imsakiye_next_month")
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_vakit_chevron_right),
                contentDescription = stringResource(R.string.imsakiye_next_month_cd),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(if (elderlyMode) 24.dp else 20.dp)
            )
        }
    }

    Spacer(modifier = Modifier.height(6.dp))

    if (elderlyMode) {
        ElderlyMonthlyCardsList(
            days = days,
            todayIso = todayIso,
            listState = listState
        )
        return
    }

    // Unified Seamless Rounded Sheet Table
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 12.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Clear Full-Name Column Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TableHeaderCell("Tarih", Modifier.weight(0.95f), TextAlign.Start)
                TableHeaderCell("İmsak", Modifier.weight(1f))
                TableHeaderCell("Güneş", Modifier.weight(1f))
                TableHeaderCell("Öğle", Modifier.weight(1f))
                TableHeaderCell("İkindi", Modifier.weight(1f))
                TableHeaderCell("Akşam", Modifier.weight(1f))
                TableHeaderCell("Yatsı", Modifier.weight(1f))
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("imsakiye_days_list"),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                itemsIndexed(days, key = { index, d -> "day_${index}_${d.dateIso}" }) { index, day ->
                    val isToday = day.dateIso == todayIso
                    val (dayNumber, weekdayShort, isFriday) = remember(day.dateIso) {
                        parseIsoDayMeta(day.dateIso)
                    }

                    val rowBg = when {
                        isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                        index % 2 == 1 -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.28f)
                        else -> Color.Transparent
                    }
                    val timeFg = if (isToday) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                    val timeSize = if (elderlyMode) 13.5.sp else 12.5.sp

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (isToday) 6.dp else 0.dp, vertical = if (isToday) 2.dp else 0.dp)
                            .clip(RoundedCornerShape(if (isToday) 12.dp else 0.dp))
                            .background(rowBg)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = if (isToday) 6.dp else 10.dp,
                                    vertical = if (elderlyMode) 11.dp else 10.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Date + Weekday (with subtle Friday accent)
                            Row(
                                modifier = Modifier.weight(0.95f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isToday) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = dayNumber,
                                    style = TabularCompactTimeStyle.copy(
                                        fontSize = timeSize,
                                        fontWeight = if (isToday || isFriday) FontWeight.Bold else FontWeight.SemiBold
                                    ),
                                    color = when {
                                        isToday -> MaterialTheme.colorScheme.primary
                                        isFriday -> MaterialTheme.colorScheme.secondary
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = weekdayShort,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = if (elderlyMode) 10.5.sp else 9.5.sp,
                                        fontWeight = if (isFriday || isToday) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = when {
                                        isToday -> MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                        isFriday -> MaterialTheme.colorScheme.secondary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                                    },
                                    maxLines = 1
                                )
                            }

                            TableTimeCell(day.imsak, timeFg, isToday, timeSize, Modifier.weight(1f))
                            TableTimeCell(day.gunes, timeFg.copy(alpha = if (isToday) 1f else 0.75f), isToday, timeSize, Modifier.weight(1f))
                            TableTimeCell(day.ogle, timeFg, isToday, timeSize, Modifier.weight(1f))
                            TableTimeCell(day.ikindi, timeFg, isToday, timeSize, Modifier.weight(1f))
                            TableTimeCell(day.aksam, timeFg, isToday, timeSize, Modifier.weight(1f))
                            TableTimeCell(day.yatsi, timeFg, isToday, timeSize, Modifier.weight(1f))
                        }
                    }

                    if (!isToday && index < days.lastIndex && days[index + 1].dateIso != todayIso) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Giant-typography, high-contrast Daily Cards view for Imsakiye when Büyük Yazı (Kolay Okuma) mode is active.
 * Replaces the dense 7-column timetable with effortless 2x3 grids per day.
 */
@Composable
private fun ElderlyMonthlyCardsList(
    days: List<DailyPrayerTimes>,
    todayIso: String,
    listState: androidx.compose.foundation.lazy.LazyListState
) {
    val green = com.example.ui.components.vakitSuccessGreen()
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .testTag("imsakiye_elderly_cards_list"),
        contentPadding = PaddingValues(top = 4.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(days, key = { index, d -> "elderly_day_${index}_${d.dateIso}" }) { _, day ->
            val isToday = day.dateIso == todayIso
            val (_, _, isFriday) = remember(day.dateIso) { parseIsoDayMeta(day.dateIso) }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (isToday) green.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    width = if (isToday) 2.2.dp else 1.2.dp,
                    color = if (isToday) green else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = day.gregorianDisplay,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = if (isToday) green else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = day.hijriDisplay,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isToday) {
                            Surface(shape = CircleShape, color = green) {
                                Text(
                                    text = "BUGÜN",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        } else if (isFriday) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "CUMA",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(
                        thickness = 0.8.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ElderlyImsakiyeCell("İmsak", day.imsak, isToday, Modifier.weight(1f))
                        ElderlyImsakiyeCell("Güneş", day.gunes, isToday, Modifier.weight(1f))
                        ElderlyImsakiyeCell("Öğle", day.ogle, isToday, Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ElderlyImsakiyeCell("İkindi", day.ikindi, isToday, Modifier.weight(1f))
                        ElderlyImsakiyeCell("Akşam", day.aksam, isToday, Modifier.weight(1f))
                        ElderlyImsakiyeCell("Yatsı", day.yatsi, isToday, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ElderlyImsakiyeCell(
    label: String,
    time: String,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (highlight) 0.72f else 0.55f))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = time,
            style = com.example.ui.theme.TabularTimeStyle.copy(
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun TableHeaderCell(
    text: String,
    modifier: Modifier,
    align: TextAlign = TextAlign.Center
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.sp
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = align,
        maxLines = 1,
        softWrap = false,
        modifier = modifier
    )
}

@Composable
private fun TableTimeCell(
    text: String,
    color: Color,
    isBold: Boolean,
    fontSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier
) {
    Text(
        text = text,
        style = TabularCompactTimeStyle.copy(
            fontSize = fontSize,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Medium
        ),
        color = color,
        textAlign = TextAlign.Center,
        maxLines = 1,
        softWrap = false,
        modifier = modifier
    )
}

@Composable
private fun ReligiousHolidaysView(holidays: List<ReligiousHoliday>) {
    val upcoming = remember(holidays) { holidays.filter { it.daysRemaining >= 0 } }
    val nextHoliday = upcoming.firstOrNull()
    val remainingHolidays = remember(upcoming) {
        if (upcoming.size > 1) upcoming.drop(1) else emptyList()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("holidays_list"),
        contentPadding = PaddingValues(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Clean Spotlight Hero for the Next Upcoming Religious Day (Zero Fluff)
        if (nextHoliday != null) {
            item(key = "hero_${nextHoliday.name}_${nextHoliday.gregorianIso}") {
                NextHolidaySpotlightCard(holiday = nextHoliday)
            }
        }

        // 2. Minimal Calendar Timeline Card for the Rest of the Year
        if (remainingHolidays.isNotEmpty()) {
            item(key = "timeline_container") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        remainingHolidays.forEachIndexed { idx, item ->
                            HolidayTimelineRow(holiday = item)
                            if (idx < remainingHolidays.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 74.dp, end = 16.dp),
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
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
private fun NextHolidaySpotlightCard(holiday: ReligiousHoliday) {
    val gradient = Brush.linearGradient(
        colors = listOf(
            VakitBrandColors.GunInk,
            VakitBrandColors.ObsidianSurface,
            VakitBrandColors.ObsidianCard
        )
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        border = BorderStroke(0.9.dp, Color.White.copy(alpha = 0.09f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(gradient)
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "SIRADAKİ",
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 1.4.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = VakitSuccessEmeraldDark
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = holiday.name,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = VakitBrandColors.GunPaper
                )
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = "${holiday.gregorianDisplay}  ·  ${holiday.hijriDisplay}",
                    style = MaterialTheme.typography.bodySmall,
                    color = VakitBrandColors.TextSecondary
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White.copy(alpha = 0.07f),
                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.10f))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (holiday.daysRemaining == 0) {
                        Text(
                            text = stringResource(R.string.holidays_today),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = VakitSuccessEmeraldDark
                        )
                    } else {
                        Text(
                            text = "${holiday.daysRemaining}",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 28.sp
                            ),
                            color = VakitBrandColors.GunPaper
                        )
                        Text(
                            text = "gün",
                            style = MaterialTheme.typography.labelSmall,
                            color = VakitSuccessEmeraldDark
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HolidayTimelineRow(holiday: ReligiousHoliday) {
    val elderly = LocalElderlyReadingMode.current
    val (dayNum, monthShort) = remember(holiday.gregorianIso) {
        parseIsoDayMonthBadge(holiday.gregorianIso)
    }
    val isSoon = holiday.daysRemaining in 0..30

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = if (elderly) 15.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Compact Calendar Tile
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (isSoon) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            modifier = Modifier.size(if (elderly) 56.dp else 48.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = dayNum,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = if (elderly) 18.sp else 14.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = if (elderly) 20.sp else 16.sp
                    ),
                    color = if (isSoon) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                Text(
                    text = monthShort,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = if (elderly) 11.5.sp else 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = if (elderly) 13.sp else 11.sp
                    ),
                    color = if (isSoon) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Clean Name + Hijri Date (No Verbose Paragraphs)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = holiday.name,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = if (elderly) 18.sp else 14.5.sp,
                    fontWeight = if (elderly) FontWeight.Bold else FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (elderly) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = holiday.hijriDisplay,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = if (elderly) 14.5.sp else 12.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Minimal Countdown Badge
        val countdownLabel = when {
            holiday.daysRemaining == 0 -> stringResource(R.string.holidays_today)
            holiday.daysRemaining > 0 -> "${holiday.daysRemaining} gün"
            else -> stringResource(R.string.holidays_passed)
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (isSoon) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f)
            }
        ) {
            Text(
                text = countdownLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (isSoon) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (isSoon) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }
}

private fun parseIsoDayMeta(dateIso: String): Triple<String, String, Boolean> {
    val parts = dateIso.split("-")
    val y = parts.getOrNull(0)?.toIntOrNull() ?: 2026
    val m = parts.getOrNull(1)?.toIntOrNull() ?: 1
    val d = parts.getOrNull(2)?.toIntOrNull() ?: 1
    val cal = Calendar.getInstance(DiyanetPrayerCalculator.turkeyTimeZone).apply {
        set(Calendar.YEAR, y)
        set(Calendar.MONTH, (m - 1).coerceIn(0, 11))
        set(Calendar.DAY_OF_MONTH, d)
    }
    val dow = cal.get(Calendar.DAY_OF_WEEK)
    val weekdayShort = SHORT_WEEKDAYS_TR.getOrElse(dow) { "" }
    return Triple(d.toString(), weekdayShort, dow == Calendar.FRIDAY)
}

private fun parseIsoDayMonthBadge(dateIso: String): Pair<String, String> {
    val parts = dateIso.split("-")
    val m = parts.getOrNull(1)?.toIntOrNull() ?: 1
    val d = parts.getOrNull(2)?.toIntOrNull() ?: 1
    val monthShort = SHORT_MONTHS_TR.getOrElse((m - 1).coerceIn(0, 11)) { "" }
    return d.toString() to monthShort
}
