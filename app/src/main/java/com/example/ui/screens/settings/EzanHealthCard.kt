package com.example.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.alarm.EzanHealthAction
import com.example.alarm.EzanHealthCheckItem
import com.example.alarm.EzanHealthReport
import com.example.alarm.EzanHealthSeverity
import com.example.alarm.EzanHealthStatus
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.TabularTimeStyle

private val COMPACT_HIDDEN_PERMISSION_ISSUE_IDS = setOf(
    "notifications",
    "exact_alarm",
    "battery",
    "lock_screen"
)

@Composable
internal fun EzanHealthCard(
    report: EzanHealthReport,
    onAction: (EzanHealthAction) -> Unit,
    onRunLiveTest: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    var showOkChecks by rememberSaveable { mutableStateOf(false) }

    val displayedIssues = if (compact) {
        // In compact mode, permission items live right underneath in the unified İzinler card,
        // so only show runtime/audio/cache warnings here to avoid repeating permissions twice.
        report.issueItems.filter { it.id !in COMPACT_HIDDEN_PERMISSION_ISSUE_IDS }
    } else {
        report.issueItems
    }

    val accentColor by animateColorAsState(
        targetValue = when (report.status) {
            EzanHealthStatus.READY -> green
            EzanHealthStatus.ATTENTION -> MaterialTheme.colorScheme.tertiary
            EzanHealthStatus.CRITICAL -> MaterialTheme.colorScheme.error
        },
        animationSpec = tween(animLevel.duration(260, 120)),
        label = "health_accent"
    )
    val animatedSweep by animateFloatAsState(
        targetValue = (report.scorePercent / 100f).coerceIn(0f, 1f) * 360f,
        animationSpec = tween(animLevel.duration(480, 160)),
        label = "health_ring_sweep"
    )
    val cardBg = when (report.status) {
        EzanHealthStatus.READY -> MaterialTheme.colorScheme.surfaceContainer
        EzanHealthStatus.ATTENTION -> MaterialTheme.colorScheme.surfaceContainer
        EzanHealthStatus.CRITICAL -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.22f)
    }

    Surface(
        shape = RoundedCornerShape(SettingsGrid.CardRadius),
        color = cardBg,
        border = BorderStroke(
            width = if (report.status == EzanHealthStatus.READY) 0.85.dp else 1.25.dp,
            color = accentColor.copy(alpha = if (report.status == EzanHealthStatus.READY) 0.35f else 0.55f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ezan_health_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Summary Row with Animated Readiness Ring + Honest Verdict + Quick Live Test
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = SettingsGrid.CardHorizontal,
                        vertical = if (compact) 12.dp else 14.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(if (compact) 42.dp else 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    Canvas(modifier = Modifier.size(if (compact) 40.dp else 46.dp)) {
                        val strokeW = (if (compact) 3.5.dp else 4.dp).toPx()
                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = accentColor,
                            startAngle = -90f,
                            sweepAngle = animatedSweep.coerceAtLeast(8f),
                            useCenter = false,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                    }
                    if (report.status == EzanHealthStatus.READY) {
                        Icon(
                            painter = painterResource(R.drawable.ic_vakit_check),
                            contentDescription = "Tam hazır",
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(
                            text = "${report.scorePercent}%",
                            style = TabularTimeStyle.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = accentColor
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = report.headline,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("ezan_health_headline")
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = report.summary,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accentColor.copy(alpha = 0.14f),
                    border = BorderStroke(0.9.dp, accentColor.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onRunLiveTest)
                        .testTag("health_quick_test_btn")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Test Et",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = accentColor
                        )
                    }
                }
            }

            // Actionable Warning / Critical Items (Directly visible for immediate 1-tap fix)
            if (displayedIssues.isNotEmpty()) {
                SettingsDivider(insetToText = false)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    displayedIssues.forEach { item ->
                        EzanHealthIssueRow(
                            item = item,
                            onAction = onAction
                        )
                    }
                }
            }

            // Collapsible "Sorunsuz Kontroller" footer row (omitted in compact mode)
            if (!compact) {
                SettingsDivider(insetToText = false)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { showOkChecks = !showOkChecks }
                        .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 10.dp)
                        .testTag("health_expand_ok_btn"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_vakit_check),
                        contentDescription = null,
                        tint = green,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Kontrol Özeti · ${report.okCount}/${report.checks.size} sorunsuz",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        painter = painterResource(
                            if (showOkChecks) R.drawable.ic_vakit_chevron_down else R.drawable.ic_vakit_chevron_right
                        ),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(15.dp)
                    )
                }

                AnimatedVisibility(
                    visible = showOkChecks,
                enter = if (animLevel.allowsMotion) {
                    expandVertically(tween(animLevel.duration(200, 100))) + fadeIn(tween(animLevel.duration(160, 80)))
                } else EnterTransition.None,
                exit = if (animLevel.allowsMotion) {
                    shrinkVertically(tween(animLevel.duration(160, 80))) + fadeOut(tween(animLevel.duration(120, 60)))
                } else ExitTransition.None
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = SettingsGrid.CardHorizontal,
                            end = SettingsGrid.CardHorizontal,
                            bottom = 12.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    report.okItems.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(green, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = item.detail,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EzanHealthIssueRow(
    item: EzanHealthCheckItem,
    onAction: (EzanHealthAction) -> Unit
) {
    val tint = if (item.severity == EzanHealthSeverity.CRITICAL) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.tertiary
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tint.copy(alpha = 0.09f),
        border = BorderStroke(0.9.dp, tint.copy(alpha = 0.30f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("health_issue_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(tint, CircleShape)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.detail,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (item.action != null && !item.actionLabel.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tint,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onAction(item.action) }
                        .testTag("health_action_${item.id}")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = item.actionLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
