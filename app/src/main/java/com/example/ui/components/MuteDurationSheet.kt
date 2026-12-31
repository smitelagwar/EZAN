package com.example.ui.components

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.PrayerType
import com.example.ui.theme.LocalElderlyReadingMode
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.util.SyncDialogWindowBrightness

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MuteDurationSheet(
    nextPrayer: PrayerType,
    nextPrayerTime: String,
    activeMuteBadge: String?,
    hasAnyTemporaryMute: Boolean,
    isMutedToday: Boolean,
    isTimedMuteActive: Boolean,
    isNextPrayerSkipped: Boolean,
    onMuteNextPrayer: () -> Unit,
    onMuteTwoHours: () -> Unit,
    onMuteToday: () -> Unit,
    onUnmuteAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isDark = LocalIsDarkTheme.current
    val elderly = LocalElderlyReadingMode.current
    val green = vakitSuccessGreen()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        SyncDialogWindowBrightness()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("mute_duration_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Geçici Sustur",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = if (elderly) 24.sp else 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.25).sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (activeMuteBadge != null) {
                        "Şu an aktif: $activeMuteBadge"
                    } else {
                        "Toplantı, ders veya istirahat için sesleri geçici kapat."
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = if (elderly) 15.5.sp else 13.5.sp
                    ),
                    color = if (activeMuteBadge != null) {
                        VakitBrandColors.CoralEnd
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = if (isDark) null else BorderStroke(
                    0.5.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    MuteOptionRow(
                        iconRes = R.drawable.ic_vakit_clock,
                        title = "Sadece ${nextPrayer.turkishName} Vaktini Atla",
                        subtitle = "$nextPrayerTime vakti sessiz geçer, sonrakiler normal çalar",
                        selected = isNextPrayerSkipped && !isMutedToday && !isTimedMuteActive,
                        elderly = elderly,
                        accentColor = green,
                        testTag = "mute_option_next_prayer",
                        onClick = {
                            onMuteNextPrayer()
                            onDismiss()
                        }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 60.dp, end = 16.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
                    )
                    MuteOptionRow(
                        iconRes = R.drawable.ic_vakit_silent,
                        title = "2 Saat Sustur",
                        subtitle = "2 saat boyunca tüm uyarılar kapalı kalır, sonra devam eder",
                        selected = isTimedMuteActive && !isMutedToday,
                        elderly = elderly,
                        accentColor = green,
                        testTag = "mute_option_2_hours",
                        onClick = {
                            onMuteTwoHours()
                            onDismiss()
                        }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 60.dp, end = 16.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
                    )
                    MuteOptionRow(
                        iconRes = R.drawable.ic_vakit_bell_off,
                        title = "Bugünlük Sustur",
                        subtitle = "Bugün kalan tüm vakitler kapalı, yarın otomatik açılır",
                        selected = isMutedToday,
                        elderly = elderly,
                        accentColor = green,
                        testTag = "mute_option_today",
                        onClick = {
                            onMuteToday()
                            onDismiss()
                        }
                    )
                }
            }

            if (hasAnyTemporaryMute) {
                Button(
                    onClick = {
                        onUnmuteAll()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = green,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = if (elderly) 58.dp else 52.dp)
                        .testTag("mute_option_unmute_all")
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_vakit_bell),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Susturmayı Kaldır · Sesleri Aç",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = if (elderly) 16.5.sp else 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun MuteOptionRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    selected: Boolean,
    elderly: Boolean,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (elderly) 72.dp else 62.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(if (elderly) 38.dp else 34.dp)
                .background(
                    color = if (selected) {
                        VakitBrandColors.CoralStart.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    shape = RoundedCornerShape(10.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = if (selected) VakitBrandColors.CoralEnd else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.80f),
                modifier = Modifier.size(if (elderly) 20.dp else 18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = if (elderly) 17.5.sp else 15.5.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = if (elderly) 14.sp else 12.5.sp,
                    lineHeight = if (elderly) 19.sp else 16.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (selected) {
            Spacer(modifier = Modifier.width(10.dp))
            Icon(
                painter = painterResource(R.drawable.ic_vakit_check),
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
