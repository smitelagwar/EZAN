package com.example.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AnnualSyncProgress
import com.example.model.CacheDiagnostics
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.LocalAnimationLevel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Live month-by-month progress bar + instant Cancel button shown inside the Location card
 * while the 12-month hybrid Diyanet offline cache is downloading.
 */
@Composable
internal fun AnnualSyncProgressStrip(
    progress: AnnualSyncProgress,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current

    AnimatedVisibility(
        visible = progress.isRunning,
        enter = if (animLevel.allowsMotion) {
            fadeIn(tween(animLevel.duration(200))) + expandVertically(tween(animLevel.duration(220)))
        } else {
            fadeIn(snap())
        },
        exit = if (animLevel.allowsMotion) {
            fadeOut(tween(animLevel.duration(160))) + shrinkVertically(tween(animLevel.duration(180)))
        } else {
            fadeOut(snap())
        },
        modifier = modifier
    ) {
        val animatedFraction by animateFloatAsState(
            targetValue = progress.fraction,
            animationSpec = if (animLevel.allowsMotion) {
                tween(durationMillis = animLevel.duration(260, 120), easing = FastOutSlowInEasing)
            } else {
                snap()
            },
            label = "annual_sync_progress_fraction"
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = SettingsGrid.CardHorizontal,
                    end = SettingsGrid.CardHorizontal,
                    bottom = 12.dp
                )
                .clip(RoundedCornerShape(13.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.58f))
                .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)
                .testTag("annual_sync_progress_strip"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = progress.currentLabel.ifBlank { "Yıllık önbellek indiriliyor..." },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("annual_sync_progress_label")
                    )
                    val pct = (progress.fraction * 100f).toInt().coerceIn(0, 100)
                    Text(
                        text = "%$pct · İndirilen aylar iptal edilse de korunur",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = !progress.isCancelling, onClick = onCancel)
                        .testTag("cancel_annual_sync_button")
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (progress.isCancelling) "Durduruluyor" else "İptal",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            LinearProgressIndicator(
                progress = { animatedFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp)
                    .height(5.dp)
                    .clip(CircleShape),
                color = green,
                trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                strokeCap = StrokeCap.Round
            )
        }
    }
}

/**
 * Calm, transparent offline cache summary & management card inside Konum & Görünüm.
 * Displays active city cache coverage split by Official Diyanet vs Annual Estimate,
 * estimated local disk size, last successful update timestamp, and manual cache reset.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OfflineCacheManagementCard(
    cityDisplayName: String,
    diagnostics: CacheDiagnostics,
    isSyncingAny: Boolean,
    onClearCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    val secondaryAccent = MaterialTheme.colorScheme.secondary
    var showConfirmDialog by remember { mutableStateOf(false) }

    val hasCachedData = diagnostics.totalUpcomingDays > 0 || diagnostics.estimatedStorageBytes > 0L
    val canClear = hasCachedData && !isSyncingAny

    SettingsGroupCard(modifier = modifier.testTag("cache_management_card")) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header: Active cached city + total days badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Çevrimdışı Önbellek",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = cityDisplayName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = if (diagnostics.totalUpcomingDays > 0) {
                        green.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                ) {
                    Text(
                        text = if (diagnostics.totalUpcomingDays > 0) {
                            "${diagnostics.totalUpcomingDays} gün hazır"
                        } else {
                            "Yedek hesaplama"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (diagnostics.totalUpcomingDays > 0) {
                            green
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("cache_total_days_badge")
                    )
                }
            }

            // Source breakdown pills (Resmi Diyanet vs Yıllık Önbellek)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CacheSourcePill(
                    dotColor = green,
                    text = "${diagnostics.officialDiyanetDays} gün Resmi Diyanet",
                    testTag = "cache_official_days_pill"
                )
                if (diagnostics.annualEstimateDays > 0) {
                    CacheSourcePill(
                        dotColor = secondaryAccent,
                        text = "${diagnostics.annualEstimateDays} gün Yıllık Önbellek",
                        testTag = "cache_annual_days_pill"
                    )
                }
            }

            // Metadata: Disk size + Last sync + Clear action
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Boyut: ${formatCacheBytes(diagnostics.estimatedStorageBytes)} · ${
                            formatLastSyncLabel(diagnostics.lastSyncedAtMillis)
                        }",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("cache_size_label")
                    )
                    Text(
                        text = "Yeni şehirde eski veri silinir · 7 günden eski günler temizlenir",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                        maxLines = 2
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .alpha(if (canClear) 1f else 0.38f)
                        .clickable(enabled = canClear) { showConfirmDialog = true }
                        .testTag("clear_cache_button")
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Temizle",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text(text = "Önbellek temizlensin mi?") },
            text = {
                Text(
                    text = "İndirilen çevrimdışı vakit kayıtları cihazdan silinir. İnternet olmasa bile uygulama cihaz içi hesaplayıcıyla çalışmaya devam eder; istediğiniz an yeniden indirebilirsiniz."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmDialog = false
                        onClearCache()
                    },
                    modifier = Modifier.testTag("confirm_clear_cache_button")
                ) {
                    Text(
                        text = "Temizle",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text(text = "Vazgeç")
                }
            }
        )
    }
}

@Composable
private fun CacheSourcePill(
    dotColor: Color,
    text: String,
    testTag: String
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f))
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

internal fun formatCacheBytes(bytes: Long): String = when {
    bytes <= 0L -> "0 KB"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${(bytes / 1024.0).toInt().coerceAtLeast(1)} KB"
    else -> String.format(Locale("tr", "TR"), "%.1f MB", bytes / (1024.0 * 1024.0))
}

internal fun formatLastSyncLabel(epochMillis: Long): String {
    if (epochMillis <= 0L) return "Henüz indirilmedi"
    val formatter = SimpleDateFormat("d MMM · HH:mm", Locale("tr", "TR"))
    return "Son: ${formatter.format(Date(epochMillis))}"
}
