package com.example.ui.screens.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.VakitUiState
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.TabularTimeStyle

import com.example.widget.VakitWidgetStyle

/**
 * Gelişmiş Ayarlar page: Ana Ekran Widget'ları (Tam, Mini 2x1, Şeffaf Cam),
 * Temkin (±10 dk), and Kurulum & Sıfırlama.
 */
@Composable
internal fun SettingsAdvancedPage(
    state: VakitUiState,
    onPinHomeWidget: () -> Unit,
    onPinHomeWidgetStyle: (VakitWidgetStyle) -> Unit = { onPinHomeWidget() },
    onChangeTemkinOffset: (Int) -> Unit,
    onReopenOnboardingWizard: () -> Unit = {},
    onResetApp: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val offset = state.preferences.temkinOffsetMinutes
    val canDecrease = offset > -10
    val canIncrease = offset < 10
    var showResetDialog by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_advanced_page"),
        contentPadding = PaddingValues(
            horizontal = SettingsGrid.ScreenHorizontal,
            vertical = 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(SettingsGrid.GroupSpacing)
    ) {
        // 1. Home Screen Widgets (3 Styles: Adaptive, Mini 2x1, Glass Minimal)
        item(key = "advanced_widget_group") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Ana Ekran Araçları")
                SettingsGroupCard {
                    SettingsActionRow(
                        iconRes = R.drawable.ic_vakit_widget,
                        title = "Tam ve Uyumlu Widget Ekle",
                        subtitle = "4 farklı boyuta uyum sağlayan canlı geri sayım aracı",
                        onClick = { onPinHomeWidgetStyle(VakitWidgetStyle.ADAPTIVE) },
                        testTag = "pin_home_widget_button"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsActionRow(
                        iconRes = R.drawable.ic_vakit_clock,
                        title = "Mini Şerit Widget (2×1)",
                        subtitle = "Sadece sıradaki vakit ve canlı geri sayım",
                        onClick = { onPinHomeWidgetStyle(VakitWidgetStyle.MINI_2X1) },
                        testTag = "pin_mini_widget_button"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsActionRow(
                        iconRes = R.drawable.ic_vakit_sparkle,
                        title = "Şeffaf Cam Minimal Widget",
                        subtitle = "Duvar kağıdıyla bütünleşen şeffaf 6 vakit şeridi",
                        onClick = { onPinHomeWidgetStyle(VakitWidgetStyle.GLASS_MINIMAL) },
                        testTag = "pin_glass_widget_button"
                    )
                }
            }
        }

        // 2. Prayer Time Calibration (Temkin)
        item(key = "advanced_calibration_group") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Vakit İnce Ayarı")
                SettingsGroupCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = SettingsGrid.MinRowHeight)
                            .padding(start = SettingsGrid.CardHorizontal, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingsLeadingIcon(iconRes = R.drawable.ic_vakit_clock)
                        Spacer(modifier = Modifier.width(SettingsGrid.IconGap))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Temkin (dk)",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (offset == 0) "±10 dk ince ayar" else "Diyanet vaktine uygulanır",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (offset != 0) green else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(
                            visible = offset != 0,
                            enter = if (animLevel.allowsMotion) {
                                fadeIn(tween(animLevel.duration(180))) + expandHorizontally()
                            } else {
                                fadeIn(snap())
                            },
                            exit = if (animLevel.allowsMotion) {
                                fadeOut(tween(animLevel.duration(140))) + shrinkHorizontally()
                            } else {
                                fadeOut(snap())
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onChangeTemkinOffset(0) }
                                    .testTag("temkin_reset_button")
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Sıfırla",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = green
                                )
                            }
                        }

                        IconButton(
                            onClick = { onChangeTemkinOffset((offset - 1).coerceAtLeast(-10)) },
                            enabled = canDecrease,
                            modifier = Modifier.testTag("temkin_minus_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .alpha(if (canDecrease) 1f else 0.35f)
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

                        AnimatedContent(
                            targetState = offset,
                            transitionSpec = {
                                if (!animLevel.allowsMotion) {
                                    fadeIn(snap()) togetherWith fadeOut(snap())
                                } else {
                                    val up = targetState > initialState
                                    val dur = animLevel.duration(180, 90)
                                    (slideInVertically(tween(dur)) { if (up) it / 2 else -it / 2 } + fadeIn(tween(dur)))
                                        .togetherWith(
                                            slideOutVertically(tween(dur)) { if (up) -it / 2 else it / 2 } + fadeOut(tween(dur))
                                        )
                                }
                            },
                            label = "temkin_rolling_value",
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.widthIn(min = 34.dp)
                        ) { value ->
                            Text(
                                text = if (value > 0) "+$value" else "$value",
                                style = TabularTimeStyle.copy(
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (value != 0) green else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .widthIn(min = 34.dp)
                                    .testTag("temkin_value_text")
                            )
                        }

                        IconButton(
                            onClick = { onChangeTemkinOffset((offset + 1).coerceAtMost(10)) },
                            enabled = canIncrease,
                            modifier = Modifier.testTag("temkin_plus_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .alpha(if (canIncrease) 1f else 0.35f)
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
                }
            }
        }

        // 3. Setup & Factory Reset (moved here from Pil, İzinler & Cihaz)
        item(key = "advanced_setup_reset_group") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Kurulum & Sıfırlama")
                SettingsGroupCard {
                    SettingsActionRow(
                        iconRes = R.drawable.ic_vakit_sparkle,
                        title = "Kurulumu Tekrarla",
                        subtitle = "5 adımlı başlangıç kurulum rehberini yeniden aç",
                        onClick = onReopenOnboardingWizard,
                        testTag = "replay_onboarding_button"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsActionRow(
                        iconRes = R.drawable.ic_vakit_reset,
                        title = stringResource(R.string.reset_app_title),
                        subtitle = "Tüm ayarları ve kayıtlı konumu silip baştan başla",
                        isDestructive = true,
                        onClick = { showResetDialog = true },
                        testTag = "reset_app_button"
                    )
                }
            }
        }

        item(key = "advanced_footer") { SettingsFooterSpacer() }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            icon = {
                Icon(
                    painter = painterResource(R.drawable.ic_vakit_reset),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(24.dp)
                )
            },
            title = { Text(text = stringResource(R.string.reset_app_confirm_title)) },
            text = { Text(text = stringResource(R.string.reset_app_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showResetDialog = false
                        onResetApp()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("reset_app_confirm_button")
                ) {
                    Text(stringResource(R.string.reset_app_confirm_action))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetDialog = false },
                    modifier = Modifier.testTag("reset_app_cancel_button")
                ) {
                    Text(stringResource(R.string.cancel_button))
                }
            },
            modifier = Modifier.testTag("reset_app_confirm_dialog")
        )
    }
}
