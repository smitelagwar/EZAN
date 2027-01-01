package com.example.ui.components

import android.hardware.SensorManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.LocalElderlyReadingMode
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Interactive Figure-8 (∞) compass calibration bottom sheet.
 * Animates a phone tracing a smooth lemniscate loop while showing real-time magnetometer accuracy.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QiblaCalibrationSheet(
    accuracy: Int,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val elderlyMode = LocalElderlyReadingMode.current
    val animLevel = LocalAnimationLevel.current

    val isHighAccuracy = accuracy >= SensorManager.SENSOR_STATUS_ACCURACY_HIGH
    val isMediumAccuracy = accuracy == SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM
    val accuracyLabel = when {
        isHighAccuracy -> "Hassasiyet: Yüksek · Kalibre Edildi"
        isMediumAccuracy -> "Hassasiyet: Orta · 1-2 tur daha çevirin"
        else -> "Hassasiyet: Düşük · Havada 8 çizin"
    }
    val accuracyColor = when {
        isHighAccuracy -> MaterialTheme.colorScheme.primary
        isMediumAccuracy -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.tertiary
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 20.dp)
                .testTag("qibla_calibration_sheet"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Subtle iOS handle bar
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier
                    .width(40.dp)
                    .height(4.dp)
            ) {}

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Pusula Kalibrasyonu",
                style = if (elderlyMode) {
                    MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                } else {
                    MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                },
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Live accuracy pill
            Surface(
                shape = RoundedCornerShape(50),
                color = accuracyColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, accuracyColor.copy(alpha = 0.4f)),
                modifier = Modifier.testTag("qibla_calibration_accuracy_badge")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        painter = painterResource(
                            if (isHighAccuracy) R.drawable.ic_vakit_check else R.drawable.ic_vakit_nav_qibla
                        ),
                        contentDescription = null,
                        tint = accuracyColor,
                        modifier = Modifier.size(if (elderlyMode) 18.dp else 15.dp)
                    )
                    Text(
                        text = accuracyLabel,
                        style = if (elderlyMode) {
                            MaterialTheme.typography.labelLarge.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                        },
                        color = accuracyColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Animated Figure-8 Lemniscate Stage
            FigureEightCalibrationCanvas(
                animateMotion = animLevel.allowsMotion,
                isCalibrated = isHighAccuracy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Telefonu bileğinizden nazikçe çevirerek havada yatay 8 (∞) şeklini 2-3 kez çizin. Metal eşya, mıknatıslı kılıf ve hoparlörlerden uzak durun.",
                style = if (elderlyMode) {
                    MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 24.sp)
                } else {
                    MaterialTheme.typography.bodyMedium
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("qibla_calibration_done_button")
            ) {
                Text(
                    text = if (isHighAccuracy) "Harika, Tamam" else "Anladım",
                    style = if (elderlyMode) {
                        MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    }
                )
            }
        }
    }
}

@Composable
private fun FigureEightCalibrationCanvas(
    animateMotion: Boolean,
    isCalibrated: Boolean,
    modifier: Modifier = Modifier
) {
    val phaseState: State<Float>? = if (animateMotion) {
        val infinite = rememberInfiniteTransition(label = "figure_eight_loop")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "figure_eight_phase"
        )
    } else {
        null
    }

    val primary = MaterialTheme.colorScheme.primary
    val gold = MaterialTheme.colorScheme.secondary
    val trackBg = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val onSurface = MaterialTheme.colorScheme.onSurface

    val fullPath = remember { Path() }
    val trailPath = remember { Path() }
    val cachedSize = remember { FloatArray(2) }
    val trailBrush = remember(isCalibrated, primary, gold) {
        Brush.horizontalGradient(
            colors = if (isCalibrated) {
                listOf(primary.copy(alpha = 0.25f), primary)
            } else {
                listOf(gold.copy(alpha = 0.25f), primary)
            }
        )
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val phase = phaseState?.value ?: (PI / 4.0).toFloat()
                val cx = size.width / 2f
                val cy = size.height / 2f
                val rx = size.width * 0.34f
                val ry = size.height * 0.34f

                // Parametric Gerono lemniscate: x = rx * sin(t), y = ry * sin(2t) * 0.86
                fun pointAt(t: Float): Offset {
                    val x = cx + rx * sin(t)
                    val y = cy + ry * sin(2f * t) * 0.86f
                    return Offset(x, y)
                }

                // Rebuild static 96-segment figure-8 track only when canvas size changes
                if (cachedSize[0] != size.width || cachedSize[1] != size.height) {
                    cachedSize[0] = size.width
                    cachedSize[1] = size.height
                    fullPath.reset()
                    val steps = 96
                    for (i in 0..steps) {
                        val a = (i.toFloat() / steps) * (2.0 * PI).toFloat()
                        val pt = pointAt(a)
                        if (i == 0) fullPath.moveTo(pt.x, pt.y) else fullPath.lineTo(pt.x, pt.y)
                    }
                    fullPath.close()
                }

                drawPath(
                    path = fullPath,
                    color = trackBg,
                    style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                )

                // Illuminated motion trail behind the phone (reuses pre-allocated Path)
                trailPath.reset()
                val trailSteps = 28
                val trailArc = 1.45f
                for (i in 0..trailSteps) {
                    val frac = i.toFloat() / trailSteps
                    val t = phase - trailArc * (1f - frac)
                    val pt = pointAt(t)
                    if (i == 0) trailPath.moveTo(pt.x, pt.y) else trailPath.lineTo(pt.x, pt.y)
                }
                drawPath(
                    path = trailPath,
                    brush = trailBrush,
                    style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                )

                // Current phone position & tangent tilt
                val cur = pointAt(phase)
                val ahead = pointAt(phase + 0.08f)
                val tangentDeg = Math.toDegrees(
                    atan2((ahead.y - cur.y).toDouble(), (ahead.x - cur.x).toDouble())
                ).toFloat()

                // Outer halo
                drawCircle(
                    color = (if (isCalibrated) primary else gold).copy(alpha = 0.22f),
                    radius = 24.dp.toPx(),
                    center = cur
                )

                // Miniature rotating phone silhouette tracing the ∞ path
                rotate(degrees = tangentDeg + 90f, pivot = cur) {
                    val pw = 22.dp.toPx()
                    val ph = 36.dp.toPx()
                    val topLeft = Offset(cur.x - pw / 2f, cur.y - ph / 2f)

                    drawRoundRect(
                        color = onSurface,
                        topLeft = topLeft,
                        size = Size(pw, ph),
                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                    )
                    drawRoundRect(
                        color = surfaceColor,
                        topLeft = Offset(topLeft.x + 2.5.dp.toPx(), topLeft.y + 4.dp.toPx()),
                        size = Size(pw - 5.dp.toPx(), ph - 8.dp.toPx()),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    )
                    // Small compass arrow inside mini phone screen
                    drawCircle(
                        color = primary,
                        radius = 4.dp.toPx(),
                        center = cur
                    )
                }
            }
        }
    }
}
