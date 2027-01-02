package com.example.ui.screens.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.alarm.BatteryHealthHelper
import com.example.alarm.OemBatteryBrand
import com.example.alarm.OemBatteryProfile
import com.example.alarm.OemGuideStep
import androidx.compose.ui.graphics.graphicsLayer
import com.example.ui.components.vakitPressScale
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.TabularTimeStyle

/**
 * Interactive brand-specific background reliability guide (Xiaomi, Samsung, Huawei, Oppo/OnePlus, Vivo).
 * Auto-detects the current phone brand, lets users check off each step as completed, and opens
 * the exact OEM Autostart / Battery screen directly with safe Android fallback.
 */
@Composable
internal fun OemBackgroundGuideCard(
    detectedProfile: OemBatteryProfile,
    completedStepIds: Set<String>,
    onToggleStepCompleted: (String, Boolean) -> Unit,
    onOpenAppBatteryDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current

    var expanded by rememberSaveable { mutableStateOf(detectedProfile.isAggressiveOem) }
    var selectedBrandKey by rememberSaveable { mutableStateOf(detectedProfile.brand.name) }
    val selectedBrand = remember(selectedBrandKey) {
        OemBatteryBrand.entries.firstOrNull { it.name == selectedBrandKey } ?: detectedProfile.brand
    }
    val activeProfile = remember(selectedBrand) {
        BatteryHealthHelper.profileForBrand(selectedBrand)
    }
    val isCurrentDevice = selectedBrand == detectedProfile.brand
    val steps = activeProfile.actionSteps
    val doneCount = steps.count { it.id in completedStepIds }
    val allDone = steps.isNotEmpty() && doneCount == steps.size

    Surface(
        shape = RoundedCornerShape(SettingsGrid.CardRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (detectedProfile.isAggressiveOem && !allDone) 1.1.dp else 0.75.dp,
            color = if (allDone) {
                green.copy(alpha = 0.4f)
            } else if (detectedProfile.isAggressiveOem) {
                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("oem_background_guide_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header Row (always clickable, preserves battery_oem_guide_toggle tag)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 58.dp)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 12.dp)
                    .testTag("battery_oem_guide_toggle"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsLeadingIcon(
                    iconRes = R.drawable.ic_vakit_battery,
                    tintOverride = if (allDone) green else MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(SettingsGrid.IconGap))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${detectedProfile.displayName} Rehberi",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (allDone) green.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = if (allDone) "Hazır" else "$doneCount/${steps.size}",
                                style = TabularTimeStyle.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (allDone) green else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                                    .testTag("oem_guide_progress_badge")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = detectedProfile.headline,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                val chevronRotState = animateFloatAsState(
                    targetValue = if (expanded) 90f else 0f,
                    animationSpec = if (animLevel.allowsMotion) {
                        tween(animLevel.duration(200, 100), easing = FastOutSlowInEasing)
                    } else {
                        snap()
                    },
                    label = "oem_chevron_rot"
                )
                Icon(
                    painter = painterResource(R.drawable.ic_vakit_chevron_right),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer { rotationZ = chevronRotState.value }
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = if (animLevel.allowsMotion) {
                    expandVertically(tween(animLevel.duration(220, 110))) + fadeIn(tween(animLevel.duration(170, 90)))
                } else EnterTransition.None,
                exit = if (animLevel.allowsMotion) {
                    shrinkVertically(tween(animLevel.duration(170, 90))) + fadeOut(tween(animLevel.duration(130, 60)))
                } else ExitTransition.None
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = SettingsGrid.CardHorizontal,
                            end = SettingsGrid.CardHorizontal,
                            bottom = 14.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SettingsDivider(insetToText = false)

                    // Brand selector chips (auto-detected brand highlighted first)
                    val orderedBrands = remember(detectedProfile.brand) {
                        listOf(detectedProfile.brand) +
                            OemBatteryBrand.entries.filter { it != detectedProfile.brand }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        orderedBrands.forEach { brand ->
                            val isSelected = brand == selectedBrand
                            val isMine = brand == detectedProfile.brand
                            val label = if (isMine) "${brand.shortLabel} (Cihazım)" else brand.shortLabel
                            val bg by animateColorAsState(
                                targetValue = if (isSelected) green.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                animationSpec = tween(animLevel.duration(160, 80)),
                                label = "oem_brand_chip_${brand.name}"
                            )
                            Surface(
                                shape = CircleShape,
                                color = bg,
                                border = BorderStroke(
                                    width = if (isSelected) 1.dp else 0.7.dp,
                                    color = if (isSelected) green.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable { selectedBrandKey = brand.name }
                                    .testTag("oem_brand_chip_${brand.name.lowercase(java.util.Locale.US)}")
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = if (isSelected) green else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    // Step-by-step interactive cards with smooth crossfade when switching OEM brands
                    AnimatedContent(
                        targetState = activeProfile,
                        transitionSpec = {
                            if (!animLevel.allowsMotion) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                                fadeIn(tween(160, easing = FastOutSlowInEasing)) togetherWith
                                    fadeOut(tween(110, easing = FastOutSlowInEasing))
                            }
                        },
                        label = "oem_brand_steps_content"
                    ) { profile ->
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            profile.actionSteps.forEachIndexed { idx, step ->
                                val isCompleted = step.id in completedStepIds
                                OemStepCard(
                                    index = idx + 1,
                                    step = step,
                                    completed = isCompleted,
                                    onToggleCompleted = { onToggleStepCompleted(step.id, !isCompleted) },
                                    onLaunchSetting = {
                                        BatteryHealthHelper.openOemStepSetting(
                                            context = context,
                                            brand = profile.brand,
                                            actionType = step.actionType
                                        )
                                        if (isCurrentDevice && !isCompleted) {
                                            onToggleStepCompleted(step.id, true)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    // Always-available direct App Info fallback button
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenAppBatteryDetails)
                            .testTag("battery_open_app_info_btn")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.battery_open_app_info),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OemStepCard(
    index: Int,
    step: OemGuideStep,
    completed: Boolean,
    onToggleCompleted: () -> Unit,
    onLaunchSetting: () -> Unit
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val cardBg by animateColorAsState(
        targetValue = if (completed) green.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceContainerLow,
        animationSpec = if (animLevel.allowsMotion) tween(160) else snap(),
        label = "oem_step_bg_${step.id}"
    )
    val cardBorder by animateColorAsState(
        targetValue = if (completed) green.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f),
        animationSpec = if (animLevel.allowsMotion) tween(160) else snap(),
        label = "oem_step_border_${step.id}"
    )
    val checkBg by animateColorAsState(
        targetValue = if (completed) green else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = if (animLevel.allowsMotion) tween(160) else snap(),
        label = "oem_step_check_${step.id}"
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cardBg,
        border = BorderStroke(width = 0.8.dp, color = cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("oem_step_card_${step.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                // Interactive step check circle (48dp touch area via minimumInteractiveComponentSize)
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(checkBg)
                        .clickable(onClick = onToggleCompleted)
                        .testTag("oem_step_check_${step.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    if (completed) {
                        Icon(
                            painter = painterResource(R.drawable.ic_vakit_check),
                            contentDescription = "Tamamlandı",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    } else {
                        Text(
                            text = "$index",
                            style = TabularTimeStyle.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = step.title,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            textDecoration = if (completed) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        color = if (completed) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = step.detail,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!step.buttonLabel.isNullOrBlank()) {
                val btnInteraction = remember { MutableInteractionSource() }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = green.copy(alpha = 0.14f),
                    border = BorderStroke(0.8.dp, green.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .vakitPressScale(btnInteraction, pressedScale = 0.97f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            interactionSource = btnInteraction,
                            indication = androidx.compose.material3.ripple(),
                            onClick = onLaunchSetting
                        )
                        .testTag("oem_step_action_${step.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = step.buttonLabel,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = green
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            painter = painterResource(R.drawable.ic_vakit_chevron_right),
                            contentDescription = null,
                            tint = green,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}
