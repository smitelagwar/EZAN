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
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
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
    val elderlyMode = LocalElderlyReadingMode.current
    var showCalibrationSheet by rememberSaveable { mutableStateOf(false) }

    val qiblaBearing = remember(city.id, city.latitude, city.longitude) {
        val raw = DiyanetPrayerCalculator.calculateQiblaBearing(city.latitude, city.longitude).toFloat()
        if (raw.isFinite()) raw else 151.5f
    }

    // Keep live compass collection inside a State holder so the outer screen shell (Title, City
    // Pill, Disclaimer, ScrollState) never recomposes on high-frequency sensor emissions.
    val readingState = compassFlow.collectAsStateWithLifecycle(initialValue = CompassReading())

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

            // Live Compass Core: isolated so only the dial Canvas animates at sensor cadence,
            // while Status Pill & Sensor Precision Card only recompose on discrete integer/status changes.
            QiblaLiveCompassContent(
                readingState = readingState,
                qiblaBearing = qiblaBearing,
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
        val currentAccuracy by remember { derivedStateOf { readingState.value.accuracy } }
        QiblaCalibrationSheet(
            accuracy = currentAccuracy,
            onDismiss = { showCalibrationSheet = false }
        )
    }
}

private data class QiblaDiscreteStatus(
    val isSensorAvailable: Boolean,
    val signedDiffDeg: Int,
    val turnRight: Boolean,
    val proximityZone: QiblaProximityZone,
    val isAligned: Boolean
)

private data class QiblaPrecisionSnapshot(
    val isSensorAvailable: Boolean,
    val accuracy: Int,
    val needsCalibration: Boolean
)

internal fun computeSafeSignedQiblaDiff(azimuthDegrees: Float, qiblaBearing: Float): Float {
    val safeAzimuth = if (azimuthDegrees.isFinite()) azimuthDegrees else 0f
    val safeBearing = if (qiblaBearing.isFinite()) qiblaBearing else 0f
    var diff = (safeBearing - safeAzimuth) % 360f
    if (diff > 180f) diff -= 360f
    if (diff < -180f) diff += 360f
    return if (diff.isFinite()) diff else 0f
}

@Composable
private fun QiblaLiveCompassContent(
    readingState: State<CompassReading>,
    qiblaBearing: Float,
    onOpenCalibration: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val hapticEngine = remember(context) { QiblaHapticEngine(context) }

    DisposableEffect(hapticEngine) {
        onDispose { hapticEngine.reset() }
    }

    val discreteStatus by remember(qiblaBearing) {
        derivedStateOf {
            val r = readingState.value
            val signedDiff = computeSafeSignedQiblaDiff(r.azimuthDegrees, qiblaBearing)
            val absDiff = abs(signedDiff)
            val zone = QiblaHapticEngine.classifyZone(absDiff, r.isSensorAvailable)
            QiblaDiscreteStatus(
                isSensorAvailable = r.isSensorAvailable,
                signedDiffDeg = absDiff.roundToInt(),
                turnRight = signedDiff > 0f,
                proximityZone = zone,
                isAligned = zone == QiblaProximityZone.ALIGNED
            )
        }
    }

    val precisionSnapshot by remember {
        derivedStateOf {
            val r = readingState.value
            QiblaPrecisionSnapshot(
                isSensorAvailable = r.isSensorAvailable,
                accuracy = r.accuracy,
                needsCalibration = r.isSensorAvailable &&
                    r.accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW
            )
        }
    }

    var wasAligned by remember { mutableStateOf(false) }
    LaunchedEffect(discreteStatus.signedDiffDeg, discreteStatus.isSensorAvailable, discreteStatus.isAligned) {
        hapticEngine.onBearingDelta(
            absDiffDegrees = discreteStatus.signedDiffDeg.toFloat(),
            sensorAvailable = discreteStatus.isSensorAvailable,
            enabled = true
        )
        if (discreteStatus.isAligned && !wasAligned) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        wasAligned = discreteStatus.isAligned
    }

    AlignmentStatusPill(status = discreteStatus)

    Spacer(modifier = Modifier.height(24.dp))

    QiblaAnimatedDialHost(
        readingState = readingState,
        qiblaBearing = qiblaBearing,
        proximityZone = discreteStatus.proximityZone,
        isAligned = discreteStatus.isAligned
    )

    Spacer(modifier = Modifier.height(26.dp))

    SensorPrecisionCard(
        snapshot = precisionSnapshot,
        onOpenCalibration = onOpenCalibration
    )
}

@Composable
private fun QiblaAnimatedDialHost(
    readingState: State<CompassReading>,
    qiblaBearing: Float,
    proximityZone: QiblaProximityZone,
    isAligned: Boolean
) {
    val dialAnimatable = remember { androidx.compose.animation.core.Animatable(0f) }

    // Single long-lived coroutine tracking shortest-path compass angle without restarting 30x/sec
    LaunchedEffect(Unit) {
        var continuousDialAngle = 0f
        androidx.compose.runtime.snapshotFlow {
            val r = readingState.value
            if (r.isSensorAvailable && r.azimuthDegrees.isFinite()) -r.azimuthDegrees else 0f
        }.collect { targetDialAngle ->
            val currentMod = ((continuousDialAngle % 360f) + 360f) % 360f
            val targetMod = ((targetDialAngle % 360f) + 360f) % 360f
            var delta = targetMod - currentMod
            if (delta > 180f) delta -= 360f
            if (delta < -180f) delta += 360f
            if (delta.isFinite() && kotlin.math.abs(delta) > 0.12f) {
                continuousDialAngle += delta
                dialAnimatable.animateTo(
                    targetValue = continuousDialAngle,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessLow
                    )
                )
            }
        }
    }

    val ringAccent by animateColorAsState(
        targetValue = when {
            isAligned -> MaterialTheme.colorScheme.primary
            proximityZone == QiblaProximityZone.VERY_CLOSE -> MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
            else -> MaterialTheme.colorScheme.secondary
        },
        label = "qibla_ring"
    )

    QiblaCompassDial(
        dialAngleProvider = {
            val v = dialAnimatable.value
            if (v.isFinite()) v else 0f
        },
        qiblaBearing = qiblaBearing,
        proximityZone = proximityZone,
        isAligned = isAligned,
        ringAccent = ringAccent
    )
}

@Composable
private fun AlignmentStatusPill(
    status: QiblaDiscreteStatus
) {
    val isAligned = status.isAligned
    val proximityZone = status.proximityZone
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
            val absRounded = status.signedDiffDeg
            val statusText = when {
                !status.isSensorAvailable -> stringResource(R.string.qibla_sensor_unavailable_status)
                isAligned -> stringResource(R.string.qibla_aligned_status)
                proximityZone == QiblaProximityZone.VERY_CLOSE && status.turnRight ->
                    "Çok yakın · ${absRounded}° ${stringResource(R.string.qibla_turn_right)}"
                proximityZone == QiblaProximityZone.VERY_CLOSE ->
                    "Çok yakın · ${absRounded}° ${stringResource(R.string.qibla_turn_left)}"
                status.turnRight -> "${absRounded}° ${stringResource(R.string.qibla_turn_right)}"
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
        // Precompute 36 dial tick cos/sin unit vectors once (zero per-frame trig allocations)
        val tickUnitVectors = remember {
            Array(36) { idx ->
                val deg = idx * 10
                val rad = Math.toRadians((deg - 90).toDouble())
                FloatArray(2) { i -> if (i == 0) cos(rad).toFloat() else sin(rad).toFloat() }
            }
        }
        val glowColors = remember(primaryColor, isAligned) {
            listOf(primaryColor.copy(alpha = if (isAligned) 0.24f else 0.12f), Color.Transparent)
        }
        val dialBodyColors = remember(surfaceElevated, surfaceColor) {
            listOf(surfaceElevated, surfaceColor)
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f - 10.dp.toPx()
            if (radius <= 1f) return@Canvas
            val center = Offset(size.width / 2f, size.height / 2f)

            // Outer alignment or proximity atmospheric glow
            if (isAligned || proximityZone == QiblaProximityZone.VERY_CLOSE) {
                val glowR = radius + 12.dp.toPx()
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = glowColors,
                        center = center,
                        radius = glowR
                    ),
                    radius = glowR,
                    center = center
                )
            }

            // Dial body with gentle depth gradient
            drawCircle(
                brush = Brush.radialGradient(
                    colors = dialBodyColors,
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
            val outerR = radius - 8.dp.toPx()
            val majorInnerR = radius - 22.dp.toPx()
            val midInnerR = radius - 16.dp.toPx()
            val minorInnerR = radius - 12.dp.toPx()
            val majorStroke = 2.5.dp.toPx()
            val minorStroke = 1.2.dp.toPx()

            rotate(degrees = dialAngleProvider(), pivot = center) {
                for (idx in 0 until 36) {
                    val deg = idx * 10
                    val isMajor = deg % 90 == 0
                    val isMid = deg % 30 == 0
                    val innerR = when {
                        isMajor -> majorInnerR
                        isMid -> midInnerR
                        else -> minorInnerR
                    }
                    val tickColor = when {
                        deg == 0 -> northColor
                        isMajor -> primaryColor
                        else -> outlineColor
                    }
                    val vec = tickUnitVectors[idx]
                    val cx = vec[0]
                    val sy = vec[1]
                    drawLine(
                        color = tickColor,
                        start = Offset(center.x + innerR * cx, center.y + innerR * sy),
                        end = Offset(center.x + outerR * cx, center.y + outerR * sy),
                        strokeWidth = if (isMajor) majorStroke else minorStroke,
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
    snapshot: QiblaPrecisionSnapshot,
    onOpenCalibration: () -> Unit
) {
    val elderlyMode = LocalElderlyReadingMode.current
    val needsCalibration = snapshot.needsCalibration

    val signalLevel = when {
        !snapshot.isSensorAvailable -> 0
        snapshot.accuracy >= SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> 3
        snapshot.accuracy == SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> 2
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
        onClick = { if (snapshot.isSensorAvailable) onOpenCalibration() },
        enabled = snapshot.isSensorAvailable,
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
                                !snapshot.isSensorAvailable -> R.drawable.ic_vakit_info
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
                if (!snapshot.isSensorAvailable) {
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

            if (snapshot.isSensorAvailable) {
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
