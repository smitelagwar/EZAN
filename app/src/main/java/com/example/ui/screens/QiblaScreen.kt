package com.example.ui.screens

import android.hardware.SensorManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.TurkishCity
import com.example.sensor.CompassReading
import com.example.sensor.QiblaHapticEngine
import com.example.sensor.QiblaProximityZone
import com.example.ui.components.QiblaCalibrationSheet
import com.example.ui.components.VakitBrandColors
import com.example.ui.theme.LocalElderlyReadingMode
import kotlinx.coroutines.flow.Flow
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun QiblaScreen(
    city: TurkishCity,
    compassFlow: Flow<CompassReading>,
    isDetectingLocation: Boolean = false,
    onOpenCityPicker: (() -> Unit)? = null,
    onQuickRefreshLocation: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val elderlyMode = LocalElderlyReadingMode.current
    val reading by compassFlow.collectAsStateWithLifecycle(initialValue = CompassReading())

    var showCalibrationSheet by rememberSaveable { mutableStateOf(false) }

    val qiblaBearing = remember(city.id, city.latitude, city.longitude) {
        DiyanetPrayerCalculator.calculateQiblaBearing(city.latitude, city.longitude).toFloat()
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

    val animatedDialAngleState = animateFloatAsState(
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
    val absDiff = abs(signedDiff)
    val proximityZone = remember(absDiff, reading.isSensorAvailable) {
        QiblaHapticEngine.classifyZone(absDiff, reading.isSensorAvailable)
    }
    val isAligned = proximityZone == QiblaProximityZone.ALIGNED
    val needsCalibration = reading.isSensorAvailable &&
        reading.accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW

    // Graduated proximity haptic feedback
    val haptic = LocalHapticFeedback.current
    val hapticEngine = remember(context) { QiblaHapticEngine(context) }
    var wasAligned by remember { mutableStateOf(false) }

    DisposableEffect(hapticEngine) {
        onDispose { hapticEngine.reset() }
    }

    LaunchedEffect(absDiff, reading.isSensorAvailable) {
        hapticEngine.onBearingDelta(
            absDiffDegrees = absDiff,
            sensorAvailable = reading.isSensorAvailable,
            enabled = true
        )
        if (isAligned && !wasAligned) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        wasAligned = isAligned
    }

    val ringAccent by animateColorAsState(
        targetValue = when {
            isAligned -> MaterialTheme.colorScheme.primary
            proximityZone == QiblaProximityZone.VERY_CLOSE -> MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
            else -> MaterialTheme.colorScheme.secondary
        },
        label = "qibla_ring"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("qibla_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Title
            Text(
                text = stringResource(R.string.qibla_title),
                style = if (elderlyMode) {
                    MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                } else {
                    MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
                },
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(10.dp))

            // City Pill + 1-Tap Quick GPS Location Refresh Button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (onOpenCityPicker != null) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        Color.Transparent
                    },
                    modifier = Modifier
                        .widthIn(max = 260.dp)
                        .clip(RoundedCornerShape(50))
                        .then(
                            if (onOpenCityPicker != null) {
                                Modifier
                                    .heightIn(min = 48.dp)
                                    .clickable(onClick = onOpenCityPicker)
                                    .testTag("qibla_city_button")
                            } else {
                                Modifier
                            }
                        )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_vakit_pin),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(if (elderlyMode) 20.dp else 16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = city.displayName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = if (elderlyMode) {
                                MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                MaterialTheme.typography.bodyMedium
                            },
                            color = if (elderlyMode) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                if (onQuickRefreshLocation != null) {
                    IconButton(
                        onClick = onQuickRefreshLocation,
                        enabled = !isDetectingLocation,
                        modifier = Modifier.testTag("qibla_refresh_location_button")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                if (isDetectingLocation) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_vakit_sync),
                                        contentDescription = "Konumu GPS ile yenile",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Alignment Status Pill
            AlignmentStatusPill(
                reading = reading,
                signedDiff = signedDiff,
                proximityZone = proximityZone,
                isAligned = isAligned
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Custom Ottoman Qibla Compass Dial
            QiblaCompassDial(
                dialAngleProvider = { animatedDialAngleState.value },
                qiblaBearing = qiblaBearing,
                proximityZone = proximityZone,
                isAligned = isAligned,
                ringAccent = ringAccent
            )

            Spacer(modifier = Modifier.height(26.dp))

            // Refined Minimal Sensor Precision & Calibration Card
            SensorPrecisionCard(
                reading = reading,
                needsCalibration = needsCalibration,
                onOpenCalibration = { showCalibrationSheet = true }
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Quiet, unobtrusive phone-compass accuracy footnote
            Text(
                text = stringResource(R.string.qibla_compass_disclaimer),
                style = if (elderlyMode) {
                    MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp
                    )
                } else {
                    MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Normal
                    )
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("qibla_compass_disclaimer")
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showCalibrationSheet) {
        QiblaCalibrationSheet(
            accuracy = reading.accuracy,
            onDismiss = { showCalibrationSheet = false }
        )
    }
}

@Composable
private fun AlignmentStatusPill(
    reading: CompassReading,
    signedDiff: Float,
    proximityZone: QiblaProximityZone,
    isAligned: Boolean
) {
    val elderlyMode = LocalElderlyReadingMode.current
    val pillBg by animateColorAsState(
        targetValue = if (isAligned) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "qibla_pill_bg"
    )

    Surface(
        shape = RoundedCornerShape(50),
        color = pillBg,
        border = if (elderlyMode) {
            BorderStroke(
                1.8.dp,
                if (isAligned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            )
        } else {
            BorderStroke(
                1.dp,
                if (isAligned) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                }
            )
        },
        modifier = Modifier
            .then(if (elderlyMode) Modifier.fillMaxWidth().heightIn(min = 58.dp) else Modifier)
            .testTag("qibla_status_pill")
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (elderlyMode) 20.dp else 18.dp,
                vertical = if (elderlyMode) 14.dp else 10.dp
            ),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(
                    if (isAligned) R.drawable.ic_vakit_check else R.drawable.ic_vakit_nav_qibla
                ),
                contentDescription = null,
                tint = if (isAligned) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(if (elderlyMode) 24.dp else 18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            val absRounded = abs(signedDiff).roundToInt()
            val statusText = when {
                !reading.isSensorAvailable -> stringResource(R.string.qibla_sensor_unavailable_status)
                isAligned -> stringResource(R.string.qibla_aligned_status)
                proximityZone == QiblaProximityZone.VERY_CLOSE && signedDiff > 0 ->
                    "Çok yakın · ${absRounded}° ${stringResource(R.string.qibla_turn_right)}"
                proximityZone == QiblaProximityZone.VERY_CLOSE ->
                    "Çok yakın · ${absRounded}° ${stringResource(R.string.qibla_turn_left)}"
                signedDiff > 0 -> "${absRounded}° ${stringResource(R.string.qibla_turn_right)}"
                else -> "${absRounded}° ${stringResource(R.string.qibla_turn_left)}"
            }
            Text(
                text = statusText,
                style = if (elderlyMode) {
                    MaterialTheme.typography.titleMedium.copy(
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                } else {
                    MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                },
                color = if (isAligned) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}

@Composable
private fun QiblaCompassDial(
    dialAngleProvider: () -> Float,
    qiblaBearing: Float,
    proximityZone: QiblaProximityZone,
    isAligned: Boolean,
    ringAccent: Color
) {
    Box(
        modifier = Modifier
            .widthIn(max = 316.dp)
            .fillMaxWidth(0.86f)
            .aspectRatio(1f),
        contentAlignment = Alignment.Center
    ) {
        val surfaceColor = MaterialTheme.colorScheme.surfaceContainer
        val surfaceElevated = MaterialTheme.colorScheme.surfaceContainerHigh
        val outlineColor = MaterialTheme.colorScheme.outlineVariant
        val primaryColor = MaterialTheme.colorScheme.primary
        val goldColor = MaterialTheme.colorScheme.secondary
        val northColor = MaterialTheme.colorScheme.tertiary
        val topPointerPath = remember { Path() }
        val needlePath = remember { Path() }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f - 10.dp.toPx()
            if (radius <= 1f) return@Canvas
            val center = Offset(size.width / 2f, size.height / 2f)

            // Outer alignment or proximity atmospheric glow
            if (isAligned || proximityZone == QiblaProximityZone.VERY_CLOSE) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = if (isAligned) 0.24f else 0.12f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius + 12.dp.toPx()
                    ),
                    radius = radius + 12.dp.toPx(),
                    center = center
                )
            }

            // Dial body with gentle depth gradient
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(surfaceElevated, surfaceColor),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
            drawCircle(
                color = ringAccent,
                radius = radius,
                center = center,
                style = Stroke(width = if (isAligned) 3.2.dp.toPx() else 1.8.dp.toPx())
            )

            // Top fixed reference indicator (phone heading)
            topPointerPath.reset()
            topPointerPath.moveTo(center.x, center.y - radius - 8.dp.toPx())
            topPointerPath.lineTo(center.x - 6.dp.toPx(), center.y - radius + 4.dp.toPx())
            topPointerPath.lineTo(center.x + 6.dp.toPx(), center.y - radius + 4.dp.toPx())
            topPointerPath.close()
            drawPath(topPointerPath, color = ringAccent)

            // Rotating compass rose + Qibla needle (read inside Canvas for zero recomposition)
            rotate(degrees = dialAngleProvider(), pivot = center) {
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
                        strokeWidth = if (isMajor) 2.5.dp.toPx() else 1.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Inner ornamental ring
                drawCircle(
                    color = outlineColor.copy(alpha = 0.5f),
                    radius = radius * 0.62f,
                    center = center,
                    style = Stroke(width = 1.dp.toPx())
                )

                // Qibla directional arrow anchored at exact Qibla bearing
                rotate(degrees = qiblaBearing, pivot = center) {
                    val needleTipY = center.y - radius * 0.78f
                    val needleTailY = center.y + radius * 0.28f
                    needlePath.reset()
                    needlePath.moveTo(center.x, needleTipY)
                    needlePath.lineTo(center.x - 10.dp.toPx(), center.y)
                    needlePath.lineTo(center.x, needleTailY)
                    needlePath.lineTo(center.x + 10.dp.toPx(), center.y)
                    needlePath.close()
                    drawPath(needlePath, color = if (isAligned) primaryColor else goldColor)

                    val kaabaCenter = Offset(center.x, center.y - radius + 28.dp.toPx())
                    drawCircle(
                        color = if (isAligned) primaryColor else goldColor,
                        radius = 12.dp.toPx(),
                        center = kaabaCenter
                    )
                    drawRect(
                        color = VakitBrandColors.GunInk,
                        topLeft = Offset(kaabaCenter.x - 5.dp.toPx(), kaabaCenter.y - 5.dp.toPx()),
                        size = androidx.compose.ui.geometry.Size(10.dp.toPx(), 10.dp.toPx())
                    )
                    drawLine(
                        color = VakitBrandColors.GoldStart,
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
}

@Composable
private fun SensorPrecisionCard(
    reading: CompassReading,
    needsCalibration: Boolean,
    onOpenCalibration: () -> Unit
) {
    val elderlyMode = LocalElderlyReadingMode.current

    val signalLevel = when {
        !reading.isSensorAvailable -> 0
        reading.accuracy >= SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> 3
        reading.accuracy == SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> 2
        else -> 1
    }

    val accentColor by animateColorAsState(
        targetValue = when (signalLevel) {
            3 -> MaterialTheme.colorScheme.primary
            2 -> MaterialTheme.colorScheme.secondary
            1 -> MaterialTheme.colorScheme.tertiary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "sensor_accent"
    )

    val cardBg by animateColorAsState(
        targetValue = if (needsCalibration) {
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.24f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        label = "sensor_card_bg"
    )

    val cardBorder by animateColorAsState(
        targetValue = if (needsCalibration) {
            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
        },
        label = "sensor_card_border"
    )

    Surface(
        onClick = { if (reading.isSensorAvailable) onOpenCalibration() },
        enabled = reading.isSensorAvailable,
        shape = RoundedCornerShape(20.dp),
        color = cardBg,
        border = BorderStroke(if (elderlyMode) 1.4.dp else 1.dp, cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .testTag("qibla_calibrate_button")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Circular tinted sensor badge
            Surface(
                shape = CircleShape,
                color = accentColor.copy(alpha = 0.13f),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
                modifier = Modifier.size(if (elderlyMode) 46.dp else 40.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        painter = painterResource(
                            when {
                                !reading.isSensorAvailable -> R.drawable.ic_vakit_info
                                signalLevel == 3 -> R.drawable.ic_vakit_check
                                else -> R.drawable.ic_vakit_nav_qibla
                            }
                        ),
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(if (elderlyMode) 22.dp else 18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                if (!reading.isSensorAvailable) {
                    Text(
                        text = stringResource(R.string.qibla_sensor_unavailable_title),
                        style = if (elderlyMode) {
                            MaterialTheme.typography.titleMedium.copy(
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        },
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.qibla_sensor_unavailable_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.qibla_sensor_precision_title),
                            style = if (elderlyMode) {
                                MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            },
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        SensorSignalBars(
                            level = signalLevel,
                            activeColor = accentColor
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    val detailHint = when (signalLevel) {
                        3 -> stringResource(R.string.qibla_accuracy_high_hint)
                        2 -> stringResource(R.string.qibla_accuracy_medium_hint)
                        else -> stringResource(R.string.qibla_accuracy_low_hint)
                    }
                    Text(
                        text = detailHint,
                        style = if (elderlyMode) {
                            MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp)
                        } else {
                            MaterialTheme.typography.bodySmall
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (reading.isSensorAvailable) {
                Spacer(modifier = Modifier.width(10.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (needsCalibration) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        accentColor.copy(alpha = 0.14f)
                    },
                    border = if (needsCalibration) {
                        null
                    } else {
                        BorderStroke(1.dp, accentColor.copy(alpha = 0.28f))
                    }
                ) {
                    Text(
                        text = stringResource(R.string.qibla_calibrate_action),
                        style = if (elderlyMode) {
                            MaterialTheme.typography.labelLarge.copy(
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                        },
                        color = if (needsCalibration) {
                            MaterialTheme.colorScheme.onTertiary
                        } else {
                            accentColor
                        },
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SensorSignalBars(
    level: Int,
    activeColor: Color
) {
    val inactiveColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        modifier = Modifier.testTag("qibla_sensor_signal_bars")
    ) {
        val barHeights = listOf(6.dp, 10.dp, 14.dp)
        barHeights.forEachIndexed { idx, h ->
            val barColor by animateColorAsState(
                targetValue = if (idx < level) activeColor else inactiveColor,
                label = "signal_bar_$idx"
            )
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height(h)
                    .clip(RoundedCornerShape(50))
                    .background(barColor)
            )
        }
    }
}
