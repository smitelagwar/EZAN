package com.example.ui.screens

import android.hardware.SensorManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.TurkishCity
import com.example.sensor.CompassReading
import com.example.ui.theme.TabularTimeStyle
import kotlinx.coroutines.flow.Flow
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun QiblaScreen(
    city: TurkishCity,
    compassFlow: Flow<CompassReading>,
    modifier: Modifier = Modifier
) {
    val reading by compassFlow.collectAsStateWithLifecycle(initialValue = CompassReading())
    val qiblaBearing = remember(city.id) {
        DiyanetPrayerCalculator.calculateQiblaBearing(city.latitude, city.longitude).toFloat()
    }
    val distanceKm = remember(city.id) {
        DiyanetPrayerCalculator.distanceToKaabaKm(city.latitude, city.longitude)
    }
    val cardinal = remember(qiblaBearing) {
        DiyanetPrayerCalculator.cardinalDirectionTurkish(qiblaBearing.toDouble())
    }

    // Wrap-safe continuous rotation so dial never spins 360 degrees across North
    var continuousDialAngle by remember { mutableFloatStateOf(0f) }
    val targetDialAngle = if (reading.isSensorAvailable) -reading.azimuthDegrees else 0f
    LaunchedEffect(targetDialAngle) {
        val currentMod = ((continuousDialAngle % 360f) + 360f) % 360f
        val targetMod = ((targetDialAngle % 360f) + 360f) % 360f
        var delta = targetMod - currentMod
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        continuousDialAngle += delta
    }

    val animatedDialAngle by animateFloatAsState(
        targetValue = continuousDialAngle,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "compass_dial"
    )

    val signedDiff = remember(reading.azimuthDegrees, qiblaBearing) {
        var diff = qiblaBearing - reading.azimuthDegrees
        while (diff > 180f) diff -= 360f
        while (diff < -180f) diff += 360f
        diff
    }
    val isAligned = reading.isSensorAvailable && abs(signedDiff) <= 4.5f

    // Gentle haptic pulse once when entering Qibla alignment
    val haptic = LocalHapticFeedback.current
    var wasAligned by remember { mutableStateOf(false) }
    LaunchedEffect(isAligned) {
        if (isAligned && !wasAligned) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        wasAligned = isAligned
    }

    val ringAccent by animateColorAsState(
        targetValue = if (isAligned) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.secondary
        },
        label = "qibla_ring"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .testTag("qibla_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.qibla_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.LocationOn,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = city.displayName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Alignment Status Pill
        Surface(
            shape = RoundedCornerShape(50),
            color = if (isAligned) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            modifier = Modifier.testTag("qibla_status_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isAligned) Icons.Rounded.CheckCircle else Icons.Rounded.Explore,
                    contentDescription = null,
                    tint = if (isAligned) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                val statusText = when {
                    !reading.isSensorAvailable -> "Sabit Kılavuz · ${qiblaBearing.roundToInt()}° $cardinal"
                    isAligned -> stringResource(R.string.qibla_aligned_status)
                    signedDiff > 0 -> "${abs(signedDiff).roundToInt()}° ${stringResource(R.string.qibla_turn_right)}"
                    else -> "${abs(signedDiff).roundToInt()}° ${stringResource(R.string.qibla_turn_left)}"
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isAligned) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Custom Ottoman Qibla Compass Dial
        Box(
            modifier = Modifier
                .widthIn(max = 310.dp)
                .fillMaxWidth(0.86f)
                .aspectRatio(1f),
            contentAlignment = Alignment.Center
        ) {
            val surfaceColor = MaterialTheme.colorScheme.surfaceContainer
            val outlineColor = MaterialTheme.colorScheme.outlineVariant
            val primaryColor = MaterialTheme.colorScheme.primary
            val goldColor = MaterialTheme.colorScheme.secondary
            val northColor = MaterialTheme.colorScheme.tertiary

            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension / 2f - 10.dp.toPx()

                // Outer alignment glow
                if (isAligned) {
                    drawCircle(
                        color = primaryColor.copy(alpha = 0.16f),
                        radius = radius + 9.dp.toPx(),
                        center = center
                    )
                }

                // Dial body
                drawCircle(
                    color = surfaceColor,
                    radius = radius,
                    center = center
                )
                drawCircle(
                    color = ringAccent,
                    radius = radius,
                    center = center,
                    style = Stroke(width = if (isAligned) 3.5.dp.toPx() else 2.dp.toPx())
                )

                // Top fixed reference indicator (phone heading)
                val topPointer = Path().apply {
                    moveTo(center.x, center.y - radius - 8.dp.toPx())
                    lineTo(center.x - 6.dp.toPx(), center.y - radius + 4.dp.toPx())
                    lineTo(center.x + 6.dp.toPx(), center.y - radius + 4.dp.toPx())
                    close()
                }
                drawPath(topPointer, color = ringAccent)

                // Rotating compass rose + Qibla needle
                rotate(degrees = animatedDialAngle, pivot = center) {
                    // Degree ticks every 10°
                    for (deg in 0 until 360 step 10) {
                        val isMajor = deg % 90 == 0
                        val isMid = deg % 30 == 0
                        val rad = Math.toRadians((deg - 90).toDouble())
                        val outerR = radius - 8.dp.toPx()
                        val innerR = when {
                            isMajor -> radius - 22.dp.toPx()
                            isMid -> radius - 16.dp.toPx()
                            else -> radius - 12.dp.toPx()
                        }
                        val tickColor = when {
                            deg == 0 -> northColor
                            isMajor -> primaryColor
                            else -> outlineColor
                        }
                        drawLine(
                            color = tickColor,
                            start = Offset(
                                center.x + (innerR * cos(rad)).toFloat(),
                                center.y + (innerR * sin(rad)).toFloat()
                            ),
                            end = Offset(
                                center.x + (outerR * cos(rad)).toFloat(),
                                center.y + (outerR * sin(rad)).toFloat()
                            ),
                            strokeWidth = if (isMajor) 2.6.dp.toPx() else 1.2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Inner ornamental ring
                    drawCircle(
                        color = outlineColor.copy(alpha = 0.55f),
                        radius = radius * 0.62f,
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )

                    // Qibla directional arrow anchored at exact Qibla bearing
                    rotate(degrees = qiblaBearing, pivot = center) {
                        val needleTipY = center.y - radius * 0.78f
                        val needleTailY = center.y + radius * 0.28f
                        val needlePath = Path().apply {
                            moveTo(center.x, needleTipY)
                            lineTo(center.x - 10.dp.toPx(), center.y)
                            lineTo(center.x, needleTailY)
                            lineTo(center.x + 10.dp.toPx(), center.y)
                            close()
                        }
                        drawPath(needlePath, color = if (isAligned) primaryColor else goldColor)

                        // Kaaba square emblem on the outer Qibla rim
                        val kaabaCenter = Offset(center.x, center.y - radius + 28.dp.toPx())
                        drawCircle(
                            color = if (isAligned) primaryColor else goldColor,
                            radius = 12.dp.toPx(),
                            center = kaabaCenter
                        )
                        drawRect(
                            color = Color(0xFF141D1B),
                            topLeft = Offset(kaabaCenter.x - 5.dp.toPx(), kaabaCenter.y - 5.dp.toPx()),
                            size = androidx.compose.ui.geometry.Size(10.dp.toPx(), 10.dp.toPx())
                        )
                        drawLine(
                            color = Color(0xFFE8B85A),
                            start = Offset(kaabaCenter.x - 5.dp.toPx(), kaabaCenter.y - 2.dp.toPx()),
                            end = Offset(kaabaCenter.x + 5.dp.toPx(), kaabaCenter.y - 2.dp.toPx()),
                            strokeWidth = 1.6.dp.toPx()
                        )
                    }
                }

                // Center jewel pivot
                drawCircle(color = primaryColor, radius = 7.dp.toPx(), center = center)
                drawCircle(color = surfaceColor, radius = 3.dp.toPx(), center = center)
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Bearing & Distance Metric Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricCard(
                label = stringResource(R.string.qibla_bearing_label),
                value = "${qiblaBearing.roundToInt()}° $cardinal",
                modifier = Modifier.weight(1f)
            )
            MetricCard(
                label = stringResource(R.string.qibla_distance_label),
                value = "$distanceKm km",
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Sensor Status / Calibration Guidance Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    if (!reading.isSensorAvailable) {
                        Text(
                            text = stringResource(R.string.qibla_sensor_unavailable_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.qibla_sensor_unavailable_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val accuracyText = when (reading.accuracy) {
                            SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> stringResource(R.string.qibla_accuracy_high)
                            SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> stringResource(R.string.qibla_accuracy_medium)
                            else -> stringResource(R.string.qibla_accuracy_low)
                        }
                        Text(
                            text = accuracyText,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.qibla_calibration_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = TabularTimeStyle.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
        }
    }
}
