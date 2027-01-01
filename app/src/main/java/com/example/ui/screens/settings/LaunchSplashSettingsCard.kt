package com.example.ui.screens.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.LaunchSplashPalette
import com.example.model.LaunchSplashSpeed
import com.example.ui.branding.logo_morph.LogoMorphPalette
import com.example.ui.branding.mosque_launch.LaunchSplashMode
import com.example.ui.components.VakitGreenCheckCircle
import com.example.ui.components.vakitPressScale
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.LocalAnimationLevel

/**
 * Clean, flagship Material 3 studio card inside Settings -> Görünüm allowing users to:
 * 1. Choose daily cold-launch speed (Seri 1.1 sn / Anında 0.45 sn)
 * 2. Pick the launch stage color palette (signature Zümrüt & Kum default, Gece Siyahı, Saf Beyaz)
 * 3. Live-preview both the full 4.6s Epic Mosque->#26 launch and the 1.1s Daily Fast launch
 */
@Composable
internal fun LaunchSplashSettingsCard(
    selectedSpeed: LaunchSplashSpeed,
    selectedPalette: LaunchSplashPalette,
    animationsEnabled: Boolean,
    onSelectSpeed: (LaunchSplashSpeed) -> Unit,
    onSelectPalette: (LaunchSplashPalette) -> Unit,
    onPreviewLaunchMode: (LaunchSplashMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    val speeds = LaunchSplashSpeed.entries
    val palettes = LaunchSplashPalette.entries

    Column(modifier = modifier.fillMaxWidth()) {
        SettingsSectionHeader("Açılış Sahnesi")
        SettingsGroupCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header with subtle architectural description
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsLeadingIcon(
                        iconRes = R.drawable.ic_vakit_sparkle,
                        tintOverride = green
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Minareden Logoya Açılış",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (animationsEnabled) {
                                selectedSpeed.durationHint
                            } else {
                                "Animasyonlar kapalı · Önizleme ile yine de izleyebilirsiniz"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 1. Daily Launch Speed Selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Günlük Açılış Hızı",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SettingsChipRow(
                        labels = speeds.map { it.label },
                        selectedIndex = speeds.indexOf(selectedSpeed).coerceAtLeast(0),
                        onSelect = { idx -> onSelectSpeed(speeds[idx]) },
                        testTags = speeds.map { "launch_splash_speed_${it.key}" }
                    )
                }

                // 2. Signature Palette Selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Sahne Paleti",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        palettes.forEach { palette ->
                            LaunchPaletteSwatchTile(
                                palette = palette,
                                selected = selectedPalette == palette,
                                onClick = { onSelectPalette(palette) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // 3. Live Preview Buttons (Epic 4.6s & Daily 1.1s)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Canlı Önizleme",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LaunchPreviewActionButton(
                            title = "Epik İzle",
                            subtitle = "4.6 sn · 4 Perde",
                            isPrimary = true,
                            onClick = { onPreviewLaunchMode(LaunchSplashMode.EPIC_SETUP) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("preview_epic_launch_button")
                        )
                        LaunchPreviewActionButton(
                            title = "Günlük İzle",
                            subtitle = if (selectedSpeed == LaunchSplashSpeed.INSTANT) "0.45 sn · Anında" else "1.1 sn · Seri",
                            isPrimary = false,
                            onClick = {
                                val target = if (selectedSpeed == LaunchSplashSpeed.INSTANT) {
                                    LaunchSplashMode.INSTANT_SEAL
                                } else {
                                    LaunchSplashMode.DAILY_FAST
                                }
                                onPreviewLaunchMode(target)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("preview_daily_launch_button")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LaunchPaletteSwatchTile(
    palette: LaunchSplashPalette,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    val (bgColor, fgColor, swatchBorder) = when (palette) {
        LaunchSplashPalette.EMERALD_SAND -> Triple(
            LogoMorphPalette.BrandEmerald,
            LogoMorphPalette.WarmSand,
            Color(0xFF287564)
        )
        LaunchSplashPalette.NIGHT_BLACK -> Triple(
            LogoMorphPalette.NightBlack,
            LogoMorphPalette.OffWhite,
            Color(0xFF34383E)
        )
        LaunchSplashPalette.PURE_WHITE -> Triple(
            LogoMorphPalette.PureWhite,
            LogoMorphPalette.BrandEmerald,
            Color(0xFFD2DBD7)
        )
    }

    val animLevel = LocalAnimationLevel.current
    val interaction = remember { MutableInteractionSource() }
    val containerBg by animateColorAsState(
        targetValue = if (selected) {
            green.copy(alpha = 0.11f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.45f)
        },
        animationSpec = if (animLevel.allowsMotion) tween(160) else snap(),
        label = "launch_palette_bg_${palette.key}"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            green
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        },
        animationSpec = if (animLevel.allowsMotion) tween(160) else snap(),
        label = "launch_palette_border_${palette.key}"
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerBg,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .heightIn(min = 78.dp)
            .vakitPressScale(interaction, pressedScale = 0.95f)
            .clip(RoundedCornerShape(14.dp))
            .semantics { this.selected = selected }
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(),
                role = Role.RadioButton,
                onClick = onClick
            )
            .testTag("launch_palette_${palette.key}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                // Mini architectural #26 badge preview in the chosen palette
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = bgColor,
                    border = BorderStroke(1.dp, swatchBorder),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(16.dp)
                                    .background(fgColor, RoundedCornerShape(1.dp))
                            )
                            Box(
                                modifier = Modifier
                                    .size(width = 10.dp, height = 11.dp)
                                    .background(
                                        fgColor,
                                        RoundedCornerShape(topEnd = 10.dp)
                                    )
                            )
                        }
                    }
                }

                if (selected) {
                    VakitGreenCheckCircle(
                        size = 16.dp,
                        modifier = Modifier.align(Alignment.TopEnd)
                    )
                }
            }

            Text(
                text = palette.label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 11.5.sp
                ),
                color = if (selected) green else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LaunchPreviewActionButton(
    title: String,
    subtitle: String,
    isPrimary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    val bgColor = if (isPrimary) {
        green.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.60f)
    }
    val borderColor = if (isPrimary) {
        green.copy(alpha = 0.42f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.50f)
    }
    val titleColor = if (isPrimary) green else MaterialTheme.colorScheme.onSurface

    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .heightIn(min = 54.dp)
            .vakitPressScale(interaction, pressedScale = 0.96f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (isPrimary) green.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_vakit_sparkle),
                    contentDescription = null,
                    tint = titleColor,
                    modifier = Modifier.size(15.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
