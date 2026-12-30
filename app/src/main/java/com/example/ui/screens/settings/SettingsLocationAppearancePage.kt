package com.example.ui.screens.settings

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AnimationLevel
import com.example.model.ThemeMode
import com.example.ui.VakitUiState
import com.example.ui.components.VakitGreenCheckCircle
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.TabularTimeStyle

@Composable
internal fun SettingsLocationAppearancePage(
    state: VakitUiState,
    onOpenCityPicker: () -> Unit,
    onSync30Days: () -> Unit,
    onSyncAnnualCache: () -> Unit,
    onToggleBackgroundAutoRefresh: (Boolean) -> Unit,
    onToggleElderlyReadingMode: (Boolean) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectAnimationLevel: (AnimationLevel) -> Unit,
    onChangeTemkinOffset: (Int) -> Unit,
    onPinHomeWidget: () -> Unit,
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val elderlyOn = state.preferences.elderlyReadingMode

    val previewTitleSp by animateFloatAsState(
        targetValue = if (elderlyOn) 20f else 15.5f,
        animationSpec = if (animLevel.allowsRichMotion) {
            spring(dampingRatio = 0.78f, stiffness = 260f)
        } else if (animLevel.allowsMotion) {
            tween(120)
        } else {
            snap()
        },
        label = "settings_elderly_title_sp"
    )
    val previewTimeSp by animateFloatAsState(
        targetValue = if (elderlyOn) 26f else 19f,
        animationSpec = if (animLevel.allowsRichMotion) {
            spring(dampingRatio = 0.78f, stiffness = 260f)
        } else if (animLevel.allowsMotion) {
            tween(120)
        } else {
            snap()
        },
        label = "settings_elderly_time_sp"
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_location_appearance_page"),
        contentPadding = PaddingValues(
            horizontal = SettingsGrid.ScreenHorizontal,
            vertical = 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(SettingsGrid.GroupSpacing)
    ) {
        // 1. Location & Offline Sync
        item(key = "loc_section") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Konum")
                SettingsGroupCard {
                    SettingsNavRow(
                        iconRes = R.drawable.ic_vakit_pin,
                        title = state.selectedCity.displayName,
                        subtitle = if (state.cachedOfflineDaysCount > 0) {
                            "${state.cachedOfflineDaysCount} gün çevrimdışı hazır"
                        } else {
                            "Çevrimdışı hazır"
                        },
                        onClick = onOpenCityPicker,
                        testTag = "change_location_button"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsActionRow(
                        iconRes = R.drawable.ic_vakit_sync,
                        title = "30 Günlük Güncelle",
                        isLoading = state.isSyncing,
                        enabled = !state.isSyncing && !state.isSyncingAnnual,
                        onClick = onSync30Days,
                        testTag = "sync_30_days_button"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsActionRow(
                        iconRes = R.drawable.ic_vakit_download,
                        title = "Yıllık Önbellek İndir",
                        isLoading = state.isSyncingAnnual,
                        enabled = !state.isSyncing && !state.isSyncingAnnual,
                        onClick = onSyncAnnualCache,
                        testTag = "sync_annual_cache_button"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_auto_theme,
                        title = "Otomatik Güncelle",
                        checked = state.preferences.backgroundAutoRefreshEnabled,
                        onCheckedChange = onToggleBackgroundAutoRefresh,
                        switchTag = "bg_auto_refresh_switch"
                    )
                }
            }
        }

        // 2. Appearance (Theme · Large Text · Animations)
        item(key = "appearance_section") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingsSectionHeader("Görünüm")

                // Clean tonal 3-tile Theme selector (no heavy borders)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val selected = state.preferences.themeMode == mode
                        val iconRes = when (mode) {
                            ThemeMode.DYNAMIC -> R.drawable.ic_vakit_auto_theme
                            ThemeMode.LIGHT -> R.drawable.ic_vakit_sun
                            ThemeMode.DARK -> R.drawable.ic_vakit_moon
                        }
                        CleanThemeTile(
                            iconRes = iconRes,
                            label = mode.label,
                            selected = selected,
                            onClick = { onSelectThemeMode(mode) },
                            testTag = "theme_mode_${mode.key}",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                SettingsGroupCard {
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_text_size,
                        title = "Büyük Yazı",
                        checked = elderlyOn,
                        onCheckedChange = onToggleElderlyReadingMode,
                        switchTag = "elderly_reading_mode_switch"
                    )

                    SettingsDivider(insetToText = false)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Öğle",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = previewTitleSp.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "13:15",
                            style = TabularTimeStyle.copy(
                                fontSize = previewTimeSp.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = green
                        )
                    }

                    SettingsDivider(insetToText = false)

                    val currentAnimLevel = state.preferences.animationLevel
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 12.dp)
                    ) {
                        Text(
                            text = "Animasyonlar",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        SettingsSegmentedControl(
                            labels = listOf("Tam", "Azalt", "Kapalı"),
                            selectedIndex = when (currentAnimLevel) {
                                AnimationLevel.FULL -> 0
                                AnimationLevel.REDUCED -> 1
                                AnimationLevel.OFF -> 2
                            },
                            onSelect = { idx ->
                                val next = when (idx) {
                                    1 -> AnimationLevel.REDUCED
                                    2 -> AnimationLevel.OFF
                                    else -> AnimationLevel.FULL
                                }
                                onSelectAnimationLevel(next)
                            },
                            testTags = listOf("anim_level_full", "anim_level_reduced", "anim_level_off")
                        )
                    }
                }
            }
        }

        // 3. Tools & Calibration
        item(key = "tools_section") {
            val offset = state.preferences.temkinOffsetMinutes
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Araçlar")
                SettingsGroupCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = SettingsGrid.MinRowHeight)
                            .padding(start = SettingsGrid.CardHorizontal, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingsLeadingIcon(iconRes = R.drawable.ic_vakit_clock)
                        Spacer(modifier = Modifier.width(SettingsGrid.IconGap))
                        Text(
                            text = "Temkin (dk)",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { onChangeTemkinOffset((offset - 1).coerceAtLeast(-10)) },
                            modifier = Modifier.testTag("temkin_minus_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_vakit_minus),
                                    contentDescription = "1 dakika azalt",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Text(
                            text = if (offset > 0) "+$offset" else "$offset",
                            style = TabularTimeStyle.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = if (offset != 0) green else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        IconButton(
                            onClick = { onChangeTemkinOffset((offset + 1).coerceAtMost(10)) },
                            modifier = Modifier.testTag("temkin_plus_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_vakit_plus),
                                    contentDescription = "1 dakika artır",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    SettingsDivider(insetToText = true)

                    SettingsActionRow(
                        iconRes = R.drawable.ic_vakit_widget,
                        title = "Ana Ekran Widget'ı Ekle",
                        onClick = onPinHomeWidget,
                        testTag = "pin_home_widget_button"
                    )
                }
            }
        }

        item(key = "loc_footer") { SettingsFooterSpacer() }
    }
}

@Composable
private fun CleanThemeTile(
    @DrawableRes iconRes: Int,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && animLevel.allowsRichMotion) 0.96f else 1f,
        animationSpec = if (animLevel.allowsRichMotion) spring(stiffness = Spring.StiffnessMedium) else snap(),
        label = "clean_theme_scale"
    )
    val bg by animateColorAsState(
        targetValue = if (selected) {
            green.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = if (animLevel.allowsMotion) tween(animLevel.duration(200, 100)) else snap(),
        label = "clean_theme_bg"
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        modifier = modifier
            .heightIn(min = 80.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            VakitGreenCheckCircle(
                visible = selected,
                size = 17.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            )
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(vertical = 14.dp, horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = label,
                    tint = if (selected) green else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}
