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

private enum class CacheDeleteTarget {
    OFFICIAL_30_DAY,
    ANNUAL,
    ALL
}

/**
 * Live month-by-month progress bar + instant Cancel button shown inside the Location & Data card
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
 * Minimalist offline cache management card inside Konum & Veriler.
 * Separately lists 30-day official Diyanet data and annual (12-month) cache so each can be
 * inspected and deleted independently without clutter.
 */
@Composable
internal fun OfflineCacheManagementCard(
    cityDisplayName: String,
    diagnostics: CacheDiagnostics,
    isSyncingAny: Boolean,
    onClearOfficial30DayCache: () -> Unit,
    onClearAnnualCache: () -> Unit,
    onClearCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    val secondaryAccent = MaterialTheme.colorScheme.secondary
    var pendingDelete by remember { mutableStateOf<CacheDeleteTarget?>(null) }

    val hasOfficial = diagnostics.officialDiyanetDays > 0
    val hasAnnual = diagnostics.annualEstimateDays > 0
    val hasAnyCache = hasOfficial || hasAnnual || diagnostics.totalUpcomingDays > 0
    val canClearAll = hasAnyCache && !isSyncingAny

    SettingsGroupCard(modifier = modifier.testTag("cache_management_card")) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Minimal header: Title + total ready badge + compact size/date
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = cityDisplayName,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${formatCacheBytes(diagnostics.estimatedStorageBytes)} · ${
                            formatLastSyncLabel(diagnostics.lastSyncedAtMillis)
                        }",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("cache_size_label")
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
                            "Yedek hesap"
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

            SettingsDivider(insetToText = false)

            // Row 1: 30-Day Official Diyanet Data (independent delete)
            CacheLayerDeleteRow(
                dotColor = green,
                title = "30 Günlük Diyanet Verisi",
                valueLabel = if (hasOfficial) "${diagnostics.officialDiyanetDays} gün" else "İndirilmedi",
                canDelete = hasOfficial && !isSyncingAny,
                rowTag = "cache_official_days_pill",
                deleteButtonTag = "clear_30day_cache_button",
                onDeleteClick = { pendingDelete = CacheDeleteTarget.OFFICIAL_30_DAY }
            )

            SettingsDivider(insetToText = true)

            // Row 2: Annual Offline Data (independent delete)
            CacheLayerDeleteRow(
                dotColor = secondaryAccent,
                title = "Yıllık Önbellek",
                valueLabel = if (hasAnnual) "${diagnostics.annualEstimateDays} gün" else "İndirilmedi",
                canDelete = hasAnnual && !isSyncingAny,
                rowTag = "cache_annual_days_pill",
                deleteButtonTag = "clear_annual_cache_button",
                onDeleteClick = { pendingDelete = CacheDeleteTarget.ANNUAL }
            )

            // Footer: Clean "Tümünü Temizle" row when both layers (or any cache) exist
            if (hasOfficial && hasAnnual) {
                SettingsDivider(insetToText = false)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .alpha(if (canClearAll) 1f else 0.38f)
                        .clickable(enabled = canClearAll) { pendingDelete = CacheDeleteTarget.ALL }
                        .testTag("clear_cache_button")
                        .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Tüm Önbelleği Temizle",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }

    pendingDelete?.let { target ->
        val (dialogTitle, dialogBody, confirmTag) = when (target) {
            CacheDeleteTarget.OFFICIAL_30_DAY -> Triple(
                "30 günlük veri silinsin mi?",
                "İndirilen 30 günlük resmi Diyanet vakitleri silinir. Yıllık önbellek varsa korunur; istediğiniz zaman yeniden indirebilirsiniz.",
                "confirm_clear_30day_cache_button"
            )
            CacheDeleteTarget.ANNUAL -> Triple(
                "Yıllık önbellek silinsin mi?",
                "İndirilen yıllık çevrimdışı vakitler cihazdan silinir. 30 günlük resmi Diyanet verisi varsa korunur.",
                "confirm_clear_annual_cache_button"
            )
            CacheDeleteTarget.ALL -> Triple(
                "Tüm önbellek temizlensin mi?",
                "İndirilen 30 günlük ve yıllık vakit kayıtlarının tamamı silinir. Uygulama cihaz içi hesaplayıcıyla çalışmaya devam eder.",
                "confirm_clear_cache_button"
            )
        }
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(text = dialogTitle) },
            text = { Text(text = dialogBody) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        when (target) {
                            CacheDeleteTarget.OFFICIAL_30_DAY -> onClearOfficial30DayCache()
                            CacheDeleteTarget.ANNUAL -> onClearAnnualCache()
                            CacheDeleteTarget.ALL -> onClearCache()
                        }
                    },
                    modifier = Modifier.testTag(confirmTag)
                ) {
                    Text(
                        text = "Sil",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(text = "Vazgeç")
                }
            }
        )
    }
}

@Composable
private fun CacheLayerDeleteRow(
    dotColor: Color,
    title: String,
    valueLabel: String,
    canDelete: Boolean,
    rowTag: String,
    deleteButtonTag: String,
    onDeleteClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(start = SettingsGrid.CardHorizontal, end = 8.dp, top = 6.dp, bottom = 6.dp)
            .testTag(rowTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (canDelete) dotColor else MaterialTheme.colorScheme.outlineVariant)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.bodySmall,
                color = if (canDelete) dotColor else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .alpha(if (canDelete) 1f else 0.32f)
                .clickable(enabled = canDelete, onClick = onDeleteClick)
                .testTag(deleteButtonTag)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Sil",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = if (canDelete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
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
