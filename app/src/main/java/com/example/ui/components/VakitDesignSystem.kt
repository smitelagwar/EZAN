package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.PrayerType
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalLightweightMode
import com.example.ui.theme.VakitSuccessEmeraldDark
import com.example.ui.theme.VakitSuccessEmeraldLight

/**
 * Shared Swiss/Apple-inspired minimalist primitives for the unified "ezan vakti — Gün" UI.
 * Automatically adapts to both Light (Gün Kağıt) and Dark (Gün Mürekkep) themes.
 */
val VakitMotionEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * Zero-recomposition GPU-only tactile press scale modifier.
 * Reads the animated scale strictly inside the draw/layer phase ([graphicsLayer]) so pressing
 * buttons, tiles, and cards never triggers layout or composable recomposition.
 * Automatically becomes a zero-cost no-op when animations are reduced/off or in lightweight mode.
 */
@Composable
fun Modifier.vakitPressScale(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.965f
): Modifier {
    val animLevel = LocalAnimationLevel.current
    val isLightweight = LocalLightweightMode.current
    if (!enabled || !animLevel.allowsRichMotion || isLightweight) return this
    val pressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 620f
        ),
        label = "vakit_press_scale"
    )
    return this.graphicsLayer {
        val s = scaleState.value
        scaleX = s
        scaleY = s
    }
}

@Composable
fun vakitSuccessGreen(): Color =
    if (LocalIsDarkTheme.current) VakitSuccessEmeraldDark else VakitSuccessEmeraldLight

@DrawableRes
fun prayerIconRes(type: PrayerType): Int = when (type) {
    PrayerType.IMSAK -> R.drawable.ic_vakit_prayer_imsak
    PrayerType.GUNES -> R.drawable.ic_vakit_prayer_gunes
    PrayerType.OGLE -> R.drawable.ic_vakit_prayer_ogle
    PrayerType.IKINDI -> R.drawable.ic_vakit_prayer_ikindi
    PrayerType.AKSAM -> R.drawable.ic_vakit_prayer_aksam
    PrayerType.YATSI -> R.drawable.ic_vakit_prayer_yatsi
}

@Composable
fun VakitSectionLabel(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text.uppercase(java.util.Locale("tr", "TR")),
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 6.dp, bottom = 6.dp)
    )
}

@Composable
fun VakitGroupedCard(
    modifier: Modifier = Modifier,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.9.dp, borderColor),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun VakitInsetDivider(startPadding: Dp = 62.dp) {
    HorizontalDivider(
        modifier = Modifier.padding(start = startPadding, end = 16.dp),
        thickness = 0.6.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    )
}

@Composable
fun VakitIconBadge(
    @DrawableRes iconRes: Int,
    active: Boolean = false,
    tintOverride: Color? = null,
    containerOverride: Color? = null,
    size: Dp = 36.dp,
    iconSize: Dp = 19.dp
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val targetContainer = containerOverride ?: if (active) {
        green.copy(alpha = 0.15f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val targetTint = tintOverride ?: if (active) {
        green
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
    }
    val animatedBg by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = tween(animLevel.duration(180)),
        label = "vakit_badge_bg"
    )
    val animatedTint by animateColorAsState(
        targetValue = targetTint,
        animationSpec = tween(animLevel.duration(180)),
        label = "vakit_badge_tint"
    )
    Box(
        modifier = Modifier
            .size(size)
            .background(animatedBg, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = animatedTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun VakitSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = green,
            checkedBorderColor = green,
            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            uncheckedBorderColor = MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
    )
}

@Composable
fun VakitGreenCheckCircle(
    visible: Boolean = true,
    size: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val scaleState = animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (animLevel.allowsRichMotion) {
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            )
        } else {
            tween(animLevel.duration(120))
        },
        label = "vakit_check_circle"
    )
    if (visible || scaleState.value > 0.02f) {
        Box(
            modifier = modifier
                .size(size)
                .graphicsLayer {
                    val s = scaleState.value
                    scaleX = s
                    scaleY = s
                    alpha = s.coerceIn(0f, 1f)
                }
                .background(green, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_vakit_check),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(size * 0.56f)
            )
        }
    }
}

@Composable
fun VakitSegmentedBar(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    testTags: List<String>? = null,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val animLevel = LocalAnimationLevel.current
    Surface(
        shape = RoundedCornerShape(15.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            labels.forEachIndexed { idx, label ->
                val selected = idx == selectedIndex
                val pillBg by animateColorAsState(
                    targetValue = if (selected) {
                        if (isDark) VakitBrandColors.GunPaper else MaterialTheme.colorScheme.onSurface
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(animLevel.duration(220), easing = FastOutSlowInEasing),
                    label = "vakit_seg_bg_$idx"
                )
                val txtColor by animateColorAsState(
                    targetValue = if (selected) {
                        if (isDark) VakitBrandColors.GunInk else MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = tween(animLevel.duration(220)),
                    label = "vakit_seg_txt_$idx"
                )
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = pillBg,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .clickable { onSelect(idx) }
                        .then(testTags?.getOrNull(idx)?.let { Modifier.testTag(it) } ?: Modifier)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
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

@Composable
fun VakitOptionChipRow(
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
                label = "opt_chip_bg_$idx"
            )
            val fg by animateColorAsState(
                targetValue = if (selected) {
                    if (isDark) VakitBrandColors.GunInk else MaterialTheme.colorScheme.surface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = tween(animLevel.duration(180)),
                label = "opt_chip_fg_$idx"
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = bg,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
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
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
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
fun VakitPermissionStatusRow(
    @DrawableRes iconRes: Int,
    title: String,
    isReady: Boolean,
    readyLabel: String = "Hazır",
    actionLabel: String = "Aç",
    onAction: () -> Unit,
    testTag: String,
    subtitle: String? = null,
    onReadyClick: (() -> Unit)? = null
) {
    val green = vakitSuccessGreen()
    val isDark = LocalIsDarkTheme.current
    val animLevel = LocalAnimationLevel.current
    val flashAlpha = remember { Animatable(0f) }
    var previousReady by remember { mutableStateOf(isReady) }

    LaunchedEffect(isReady) {
        if (isReady && !previousReady && animLevel.allowsRichMotion) {
            flashAlpha.snapTo(0.20f)
            flashAlpha.animateTo(0f, tween(600, easing = FastOutSlowInEasing))
        }
        previousReady = isReady
    }

    val rowClick: (() -> Unit)? = if (isReady) onReadyClick else null

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (subtitle != null) 62.dp else 56.dp)
            .then(
                if (rowClick != null) {
                    Modifier
                        .clickable(onClick = rowClick)
                        .testTag(testTag)
                } else {
                    Modifier
                }
            )
            .drawBehind {
                val a = flashAlpha.value
                if (a > 0.004f) {
                    drawRect(green.copy(alpha = a))
                }
            }
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VakitIconBadge(
            iconRes = iconRes,
            active = false,
            size = 32.dp,
            iconSize = 17.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))

        AnimatedContent(
            targetState = isReady,
            transitionSpec = {
                if (!animLevel.allowsMotion) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else if (!animLevel.allowsRichMotion) {
                    fadeIn(tween(120)) togetherWith fadeOut(tween(90))
                } else {
                    (scaleIn(
                        initialScale = 0.68f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    ) + fadeIn(tween(180))) togetherWith (scaleOut(
                        targetScale = 0.85f,
                        animationSpec = tween(130)
                    ) + fadeOut(tween(110)))
                }
            },
            label = "vakit_perm_anim_$testTag"
        ) { granted ->
            if (granted) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .then(if (rowClick == null) Modifier.testTag(testTag) else Modifier),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = readyLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = green
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .background(green, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_vakit_check),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            } else {
                val interactionSource = remember { MutableInteractionSource() }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isDark) VakitBrandColors.GunPaper else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .vakitPressScale(interactionSource, pressedScale = 0.94f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            interactionSource = interactionSource,
                            indication = androidx.compose.material3.ripple(),
                            onClick = onAction
                        )
                        .testTag(testTag)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (isDark) VakitBrandColors.GunInk else MaterialTheme.colorScheme.surface
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VakitTactilePill(
    onClick: () -> Unit,
    containerColor: Color,
    borderColor: Color,
    testTag: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(0.9.dp, borderColor),
        modifier = modifier
            .heightIn(min = 48.dp)
            .vakitPressScale(interactionSource, enabled = enabled, pressedScale = 0.955f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}
