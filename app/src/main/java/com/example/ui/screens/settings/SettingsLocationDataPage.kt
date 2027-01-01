package com.example.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.VakitUiState
import com.example.ui.components.vakitSuccessGreen

/**
 * Konum & Veriler page: active location picker, GPS refresh, Seyahat Modu,
 * 30-day & annual offline sync, automatic Wi-Fi refresh, and simplified per-layer cache deletion.
 */
@Composable
internal fun SettingsLocationDataPage(
    state: VakitUiState,
    onOpenCityPicker: () -> Unit,
    onQuickRefreshLocation: () -> Unit = {},
    onToggleTravelAutoLocation: (Boolean) -> Unit = {},
    onSync30Days: () -> Unit,
    onSyncAnnualCache: () -> Unit,
    onCancelAnnualCache: () -> Unit = {},
    onClearOfficial30DayCache: () -> Unit = {},
    onClearAnnualCache: () -> Unit = {},
    onClearPrayerCache: () -> Unit = {},
    onToggleBackgroundAutoRefresh: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_location_data_page"),
        contentPadding = PaddingValues(
            horizontal = SettingsGrid.ScreenHorizontal,
            vertical = 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(SettingsGrid.GroupSpacing)
    ) {
        // 1. LOCATION SELECTION & TRAVEL MODE
        item(key = "loc_primary_group") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Konum")
                SettingsGroupCard {
                    SettingsNavRow(
                        iconRes = R.drawable.ic_vakit_pin,
                        title = state.selectedCity.displayName,
                        subtitle = if (state.cachedOfflineDaysCount > 0) {
                            "${state.cachedOfflineDaysCount} gün çevrimdışı hazır"
                        } else {
                            "Çevrimdışı yedek hazır"
                        },
                        trailingValue = "Değiştir",
                        trailingValueColor = green,
                        onClick = onOpenCityPicker,
                        testTag = "change_location_button"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsActionRow(
                        iconRes = R.drawable.ic_vakit_sync,
                        title = "Konumu GPS ile Yenile",
                        subtitle = if (state.isDetectingLocation) {
                            "GPS ile güncel konum alınıyor..."
                        } else {
                            "Tek dokunuşla bulunduğun konumu güncelle"
                        },
                        isLoading = state.isDetectingLocation,
                        isIconSpinning = state.isDetectingLocation,
                        enabled = !state.isDetectingLocation,
                        onClick = onQuickRefreshLocation,
                        testTag = "quick_refresh_location_button"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_nav_qibla,
                        title = "Seyahat Modu",
                        subtitle = if (state.preferences.travelAutoLocationEnabled) {
                            "Uygulama açıldığında şehir değiştiyse vakitleri otomatik günceller"
                        } else {
                            "Şehir değiştiğinde konumu ve vakitleri otomatik yenile"
                        },
                        subtitleAccent = state.preferences.travelAutoLocationEnabled,
                        checked = state.preferences.travelAutoLocationEnabled,
                        onCheckedChange = onToggleTravelAutoLocation,
                        switchTag = "travel_auto_location_switch"
                    )
                }
            }
        }

        // 2. PRAYER TIME DATA DOWNLOADS
        item(key = "loc_data_downloads") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Vakit Verileri")
                SettingsGroupCard {
                    SettingsActionRow(
                        iconRes = R.drawable.ic_vakit_sync,
                        title = "30 Günlük Güncelle",
                        subtitle = if (state.isSyncing) {
                            "Resmi Diyanet vakitleri alınıyor..."
                        } else {
                            "Resmi T.C. Diyanet verisi"
                        },
                        isLoading = state.isSyncing,
                        isIconSpinning = state.isSyncing,
                        enabled = !state.isSyncing && !state.isSyncingAnnual,
                        onClick = onSync30Days,
                        testTag = "sync_30_days_button"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsActionRow(
                        iconRes = R.drawable.ic_vakit_download,
                        title = "Yıllık Önbellek İndir",
                        subtitle = if (state.isSyncingAnnual) {
                            state.annualSyncProgress.currentLabel.ifBlank { "12 aylık takvim indiriliyor..." }
                        } else {
                            "İlk 30 gün Diyanet · 12 ay çevrimdışı"
                        },
                        isLoading = state.isSyncingAnnual,
                        enabled = !state.isSyncing && !state.isSyncingAnnual,
                        onClick = onSyncAnnualCache,
                        testTag = "sync_annual_cache_button"
                    )
                    AnnualSyncProgressStrip(
                        progress = state.annualSyncProgress,
                        onCancel = onCancelAnnualCache
                    )
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_auto_theme,
                        title = "Otomatik Güncelle",
                        subtitle = "Wi-Fi ve şarjda resmi 30 günü tazele",
                        checked = state.preferences.backgroundAutoRefreshEnabled,
                        onCheckedChange = onToggleBackgroundAutoRefresh,
                        switchTag = "bg_auto_refresh_switch"
                    )
                }
            }
        }

        // 3. SIMPLIFIED OFFLINE CACHE MANAGEMENT (Separate 30-day & Annual deletion)
        item(key = "loc_cache_management") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Çevrimdışı Önbellek")
                OfflineCacheManagementCard(
                    cityDisplayName = state.selectedCity.displayName,
                    diagnostics = state.cacheDiagnostics,
                    isSyncingAny = state.isSyncing || state.isSyncingAnnual,
                    onClearOfficial30DayCache = onClearOfficial30DayCache,
                    onClearAnnualCache = onClearAnnualCache,
                    onClearCache = onClearPrayerCache
                )
            }
        }

        item(key = "loc_data_footer") { SettingsFooterSpacer() }
    }
}
