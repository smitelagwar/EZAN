package com.example.ui.screens.settings

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.VakitBrandColors
import com.example.ui.components.VakitSwitch
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.LocalElderlyReadingMode
import com.example.ui.theme.LocalIsDarkTheme

/**
 * Unified, pixel-aligned Settings primitives modeled after Apple iOS & Google Pixel Settings.
 *
 * Strict spatial grid enforced across every screen:
 * - Outer screen gutter: 16.dp
 * - Section headers: 16.dp start inset (flush with card inner text edge)
 * - Leading icon slot: 32.dp squircle + 12.dp spacer -> text always begins at 60.dp
 * - Row dividers: 60.dp start inset (icon-led rows) or 16.dp (full-width rows), 0.5.dp thickness
 * - Minimum row height: 56.dp (all interactive targets >= 48.dp)
 * - Surface depth: pure tonal separation (no stacked double borders)
 * - Color restraint: neutral monochrome row icons; emerald reserved strictly for switches,
 *   active volume fill, completion checks, and live status indicators.
 */
object SettingsGrid {
    val ScreenHorizontal = 16.dp
    val CardHorizontal = 16.dp
    val CardRadius = 18.dp
    val IconBoxSize = 32.dp
    val IconGap = 12.dp
    val TextStartInset = 60.dp // CardHorizontal (16) + IconBoxSize (32) + IconGap (12)
    val MinRowHeight = 56.dp
    val GroupSpacing = 22.dp
}

@Composable
internal fun SettingsSubPageTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("settings_subpage_back")
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_vakit_arrow_back),
                contentDescription = stringResource(R.string.oobe_back_cd),
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.25).sp
            ),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp)
                .testTag("settings_subpage_title")
        )
    }
}

@Composable
internal fun SettingsSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    val elderly = LocalElderlyReadingMode.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = SettingsGrid.CardHorizontal, end = SettingsGrid.CardHorizontal, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title.uppercase(java.util.Locale("tr", "TR")),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = if (elderly) 13.5.sp else 11.5.sp,
                fontWeight = if (elderly) FontWeight.Bold else FontWeight.SemiBold,
                letterSpacing = 0.75.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (elderly) 0.95f else 0.85f)
        )
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
internal fun SettingsGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    Surface(
        shape = RoundedCornerShape(SettingsGrid.CardRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = if (isDark) null else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(SettingsGrid.CardRadius))
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
internal fun SettingsDivider(insetToText: Boolean = true) {
    HorizontalDivider(
        modifier = Modifier.padding(
            start = if (insetToText) SettingsGrid.TextStartInset else SettingsGrid.CardHorizontal,
            end = SettingsGrid.CardHorizontal
        ),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
    )
}

@Composable
internal fun SettingsLeadingIcon(
    @DrawableRes iconRes: Int,
    tintOverride: Color? = null,
    containerOverride: Color? = null,
    iconRotationProvider: () -> Float = { 0f }
) {
    val bg = containerOverride ?: MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f)
    val tint = tintOverride ?: MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
    Box(
        modifier = Modifier
            .size(SettingsGrid.IconBoxSize)
            .background(bg, RoundedCornerShape(9.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .size(17.dp)
                .graphicsLayer { rotationZ = iconRotationProvider() }
        )
    }
}

@Composable
internal fun SettingsNavRow(
    @DrawableRes iconRes: Int,
    title: String,
    trailingValue: String? = null,
    trailingValueColor: Color? = null,
    subtitle: String? = null,
    showAttentionDot: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    val elderly = LocalElderlyReadingMode.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (elderly) 68.dp else SettingsGrid.MinRowHeight)
            .clickable(onClick = onClick)
            .padding(horizontal = SettingsGrid.CardHorizontal, vertical = if (elderly) 13.dp else 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            SettingsLeadingIcon(iconRes = iconRes)
            if (showAttentionDot) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .align(Alignment.TopEnd)
                        .background(MaterialTheme.colorScheme.tertiary, CircleShape)
                )
            }
        }
        Spacer(modifier = Modifier.width(SettingsGrid.IconGap))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = if (elderly) 18.sp else 15.sp,
                    fontWeight = if (elderly) FontWeight.Bold else FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (elderly) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = if (elderly) 14.5.sp else 12.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (elderly) 2 else 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!trailingValue.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = trailingValue,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = if (elderly) 15.sp else 13.5.sp,
                    fontWeight = if (trailingValueColor != null || elderly) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = trailingValueColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            painter = painterResource(R.drawable.ic_vakit_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.size(if (elderly) 18.dp else 16.dp)
        )
    }
}

@Composable
internal fun SettingsSwitchRow(
    @DrawableRes iconRes: Int,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTag: String,
    subtitle: String? = null,
    subtitleAccent: Boolean = false
) {
    val green = vakitSuccessGreen()
    val elderly = LocalElderlyReadingMode.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (elderly) 68.dp else SettingsGrid.MinRowHeight)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = SettingsGrid.CardHorizontal, vertical = if (elderly) 12.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsLeadingIcon(iconRes = iconRes)
        Spacer(modifier = Modifier.width(SettingsGrid.IconGap))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = if (elderly) 18.sp else 15.sp,
                    fontWeight = if (elderly) FontWeight.Bold else FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (elderly) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = if (elderly) 14.5.sp else 12.sp
                    ),
                    color = if (subtitleAccent) green else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        VakitSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(switchTag)
        )
    }
}

@Composable
internal fun SettingsActionRow(
    @DrawableRes iconRes: Int,
    title: String,
    onClick: () -> Unit,
    testTag: String,
    subtitle: String? = null,
    isLoading: Boolean = false,
    isIconSpinning: Boolean = false,
    isDestructive: Boolean = false,
    enabled: Boolean = true
) {
    val green = vakitSuccessGreen()
    val errorColor = MaterialTheme.colorScheme.error
    val animLevel = LocalAnimationLevel.current
    val spinDegState: State<Float>? = if (isIconSpinning && animLevel.allowsMotion) {
        val infinite = rememberInfiniteTransition(label = "settings_action_spin")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (animLevel.allowsRichMotion) 1100 else 1800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "settings_action_spin_deg"
        )
    } else {
        null
    }

    val elderly = LocalElderlyReadingMode.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (elderly) 68.dp else SettingsGrid.MinRowHeight)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = SettingsGrid.CardHorizontal, vertical = if (elderly) 13.dp else 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsLeadingIcon(
            iconRes = iconRes,
            tintOverride = when {
                isDestructive -> errorColor
                isLoading -> green
                else -> null
            },
            containerOverride = when {
                isDestructive -> errorColor.copy(alpha = 0.12f)
                isLoading -> green.copy(alpha = 0.14f)
                else -> null
            },
            iconRotationProvider = { spinDegState?.value ?: 0f }
        )
        Spacer(modifier = Modifier.width(SettingsGrid.IconGap))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = if (elderly) 18.sp else 15.sp,
                    fontWeight = if (elderly) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (isDestructive) errorColor else MaterialTheme.colorScheme.onSurface,
                maxLines = if (elderly) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = if (elderly) 14.5.sp else 12.sp
                    ),
                    color = if (isLoading) green else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = green
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_vakit_chevron_right),
                contentDescription = null,
                tint = if (isDestructive) errorColor.copy(alpha = 0.60f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * Clean, borderless tonal segmented control with spring-animated sliding active pill.
 */
@Composable
internal fun SettingsSegmentedControl(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    testTags: List<String>? = null,
    modifier: Modifier = Modifier
) {
    if (labels.isEmpty()) return
    val isDark = LocalIsDarkTheme.current
    val animLevel = LocalAnimationLevel.current
    val safeIndex = selectedIndex.coerceIn(0, labels.lastIndex)
    val activePillColor = if (isDark) VakitBrandColors.GunPaper else MaterialTheme.colorScheme.onSurface

    Surface(
        shape = RoundedCornerShape(13.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp)
        ) {
            val count = labels.size
            val gap = 3.dp
            val segmentWidth = ((maxWidth - gap * (count - 1)) / count).coerceAtLeast(1.dp)
            val targetOffset = (segmentWidth + gap) * safeIndex
            val indicatorOffsetState = animateDpAsState(
                targetValue = targetOffset,
                animationSpec = when {
                    animLevel.allowsRichMotion -> spring(
                        dampingRatio = 0.78f,
                        stiffness = 520f
                    )
                    animLevel.allowsMotion -> tween(
                        durationMillis = 120,
                        easing = FastOutSlowInEasing
                    )
                    else -> snap()
                },
                label = "settings_seg_indicator_offset"
            )

            // Sliding active pill (pure GPU translation — zero layout re-measure per frame)
            Box(
                modifier = Modifier
                    .width(segmentWidth)
                    .height(48.dp)
                    .graphicsLayer {
                        translationX = indicatorOffsetState.value.toPx()
                    }
                    .clip(RoundedCornerShape(10.dp))
                    .background(activePillColor)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                labels.forEachIndexed { idx, label ->
                    val selected = idx == safeIndex
                    val txtColor by animateColorAsState(
                        targetValue = if (selected) {
                            if (isDark) VakitBrandColors.GunInk else MaterialTheme.colorScheme.surface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = if (animLevel.allowsMotion) tween(animLevel.duration(180)) else snap(),
                        label = "settings_seg_txt_$idx"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(idx) }
                            .then(testTags?.getOrNull(idx)?.let { Modifier.testTag(it) } ?: Modifier)
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = txtColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Clean, borderless option chip row with uniform 48.dp touch height.
 */
@Composable
internal fun SettingsChipRow(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    testTags: List<String>? = null,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val animLevel = LocalAnimationLevel.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        labels.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            val bg by animateColorAsState(
                targetValue = if (selected) {
                    if (isDark) VakitBrandColors.GunPaper else MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                animationSpec = tween(animLevel.duration(180)),
                label = "settings_chip_bg_$idx"
            )
            val fg by animateColorAsState(
                targetValue = if (selected) {
                    if (isDark) VakitBrandColors.GunInk else MaterialTheme.colorScheme.surface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = tween(animLevel.duration(180)),
                label = "settings_chip_fg_$idx"
            )
            Surface(
                shape = RoundedCornerShape(11.dp),
                color = bg,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .clickable { onSelect(idx) }
                    .then(testTags?.getOrNull(idx)?.let { Modifier.testTag(it) } ?: Modifier)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = fg,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingsFooterSpacer() {
    Spacer(modifier = Modifier.height(20.dp))
}
