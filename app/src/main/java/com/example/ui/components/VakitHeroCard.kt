package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.DailyPrayerTimes
import com.example.model.NextPrayerCountdown
import com.example.model.PrayerType
import com.example.model.TurkishCity
import com.example.ui.theme.PrayerAtmospheres
import com.example.ui.theme.SkyAtmosphere
import com.example.ui.theme.TabularCompactTimeStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class HeroDensity {
    COMPACT,
    STANDARD,
    SPACIOUS
}

fun atmosphereForPeriod(period: PrayerType): SkyAtmosphere = when (period) {
    PrayerType.IMSAK -> PrayerAtmospheres.Imsak
    PrayerType.GUNES -> PrayerAtmospheres.Gunes
    PrayerType.OGLE -> PrayerAtmospheres.Ogle
    PrayerType.IKINDI -> PrayerAtmospheres.Ikindi
    PrayerType.AKSAM -> PrayerAtmospheres.Aksam
    PrayerType.YATSI -> PrayerAtmospheres.Yatsi
}

@Composable
fun VakitHeroCard(
    city: TurkishCity,
    todayTimes: DailyPrayerTimes,
    countdown: NextPrayerCountdown,
    cachedOfflineDaysCount: Int,
    isSyncing: Boolean,
    onSelectCityClick: () -> Unit,
    onSyncClick: () -> Unit,
    density: HeroDensity = HeroDensity.STANDARD,
    fillHeight: Boolean = false,
    modifier: Modifier = Modifier
) {
    val targetAtmo = atmosphereForPeriod(countdown.currentPeriod)
    val topColor by animateColorAsState(
        targetValue = targetAtmo.topColor,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "hero_top"
    )
    val midColor by animateColorAsState(
        targetValue = targetAtmo.midColor,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "hero_mid"
    )
    val bottomColor by animateColorAsState(
        targetValue = targetAtmo.bottomColor,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "hero_bottom"
    )
    val accentGlow by animateColorAsState(
        targetValue = targetAtmo.accentGlow,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "hero_glow"
    )
    val animatedProgress by animateFloatAsState(
        targetValue = countdown.periodProgress.coerceIn(0.03f, 0.98f),
        animationSpec = tween(450, easing = FastOutSlowInEasing),
        label = "celestial_progress"
    )

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_anatolian_skyline_1798555003532)
    } else {
        null
    }

    val cardRadius = when (density) {
        HeroDensity.COMPACT -> 22.dp
        HeroDensity.STANDARD -> 26.dp
        HeroDensity.SPACIOUS -> 28.dp
    }
    val verticalPadding = when (density) {
        HeroDensity.COMPACT -> 8.dp
        HeroDensity.STANDARD -> 12.dp
        HeroDensity.SPACIOUS -> 16.dp
    }
    val horizontalPadding = when (density) {
        HeroDensity.COMPACT -> 14.dp
        HeroDensity.STANDARD -> 16.dp
        HeroDensity.SPACIOUS -> 20.dp
    }
    val countdownFontSize = when (density) {
        HeroDensity.COMPACT -> 32.sp
        HeroDensity.STANDARD -> 40.sp
        HeroDensity.SPACIOUS -> 46.sp
    }
    val arcHeight = when (density) {
        HeroDensity.COMPACT -> 15.dp
        HeroDensity.STANDARD -> 24.dp
        HeroDensity.SPACIOUS -> 30.dp
    }
    val skylineHeight = when (density) {
        HeroDensity.COMPACT -> 105.dp
        HeroDensity.STANDARD -> 140.dp
        HeroDensity.SPACIOUS -> 165.dp
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cardRadius)),
        shape = RoundedCornerShape(cardRadius),
        tonalElevation = 4.dp,
        color = topColor
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (fillHeight) Modifier.fillMaxHeight() else Modifier)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(topColor, midColor, bottomColor)
                    )
                )
        ) {
            // Subtle Anatolian mosque skyline artwork anchored at bottom horizon
            AsyncImage(
                model = R.drawable.img_anatolian_skyline_1798555003532,
                contentDescription = null,
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(skylineHeight)
                    .align(Alignment.BottomCenter)
                    .alpha(0.28f)
            )

            // Scrim for crisp text contrast across every time-of-day gradient
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.10f),
                                Color.Black.copy(alpha = 0.08f),
                                Color.Black.copy(alpha = 0.34f)
                            )
                        )
                    )
            )

            // Subtle Ottoman starlight & celestial glow canvas
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentGlow.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(w * 0.5f, h * 0.44f),
                        radius = w * 0.55f
                    ),
                    radius = w * 0.55f,
                    center = Offset(w * 0.5f, h * 0.44f)
                )
                val starPoints = listOf(
                    Offset(w * 0.12f, h * 0.24f) to 2.0f,
                    Offset(w * 0.86f, h * 0.21f) to 2.4f,
                    Offset(w * 0.78f, h * 0.32f) to 1.6f,
                    Offset(w * 0.20f, h * 0.35f) to 1.6f
                )
                for ((pos, r) in starPoints) {
                    drawCircle(
                        color = accentGlow.copy(alpha = 0.45f),
                        radius = r.dp.toPx(),
                        center = pos
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (fillHeight) Modifier.fillMaxHeight() else Modifier)
                    .padding(horizontal = horizontalPadding, vertical = verticalPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (fillHeight) Arrangement.SpaceBetween else Arrangement.Top
            ) {
                // Top Row: City selector pill + Sync button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onSelectCityClick)
                            .testTag("city_selector_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = 12.dp,
                                vertical = if (density == HeroDensity.COMPACT) 8.dp else 10.dp
                            ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = stringResource(R.string.select_city_cd),
                                tint = accentGlow,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = city.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                color = targetAtmo.onSkyPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = targetAtmo.onSkyPrimary.copy(alpha = 0.85f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onSyncClick,
                        modifier = Modifier.testTag("hero_sync_button")
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = accentGlow
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = stringResource(R.string.sync_now_cd),
                                tint = targetAtmo.onSkyPrimary.copy(alpha = 0.9f),
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(if (density == HeroDensity.COMPACT) 2.dp else 4.dp))

                // Next prayer pill
                Surface(
                    color = accentGlow.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(50)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(accentGlow, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${stringResource(R.string.next_prayer_label)}: ${countdown.nextPrayer.turkishName} · ${countdown.nextPrayerTime}",
                            style = MaterialTheme.typography.labelMedium,
                            color = targetAtmo.onSkyPrimary,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (density == HeroDensity.COMPACT) 4.dp else 6.dp))

                // Live Tabular Countdown
                Text(
                    text = countdown.formattedCountdown,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = countdownFontSize,
                        lineHeight = (countdownFontSize.value * 1.06f).sp
                    ),
                    color = targetAtmo.onSkyPrimary,
                    maxLines = 1,
                    modifier = Modifier.testTag("live_countdown_text")
                )

                Text(
                    text = "${countdown.nextPrayer.turkishName} vaktine kalan süre",
                    style = MaterialTheme.typography.bodySmall,
                    color = targetAtmo.onSkyMuted,
                    maxLines = 1
                )

                Spacer(modifier = Modifier.height(if (density == HeroDensity.COMPACT) 6.dp else 8.dp))

                // Celestial Horizon Progress Arc
                CelestialProgressArc(
                    progress = animatedProgress,
                    accentColor = accentGlow,
                    fromLabel = countdown.currentPeriod.turkishName,
                    toLabel = countdown.nextPrayer.turkishName,
                    textColor = targetAtmo.onSkyMuted,
                    arcHeight = arcHeight
                )

                Spacer(modifier = Modifier.height(if (density == HeroDensity.COMPACT) 6.dp else 9.dp))

                // Date & Calculation Source Footer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.20f), RoundedCornerShape(14.dp))
                        .padding(
                            horizontal = 12.dp,
                            vertical = if (density == HeroDensity.COMPACT) 6.dp else 8.dp
                        ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = todayTimes.gregorianDisplay,
                            style = MaterialTheme.typography.labelMedium,
                            color = targetAtmo.onSkyPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = todayTimes.hijriDisplay,
                            style = MaterialTheme.typography.bodySmall,
                            color = accentGlow,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50)
                    ) {
                        val cacheText = when {
                            cachedOfflineDaysCount > 0 -> "Diyanet · $cachedOfflineDaysCount gün"
                            todayTimes.isOnlineSynced -> "Diyanet · Çevrimdışı"
                            else -> "Çevrimdışı Yedek"
                        }
                        Text(
                            text = cacheText,
                            style = TabularCompactTimeStyle.copy(
                                fontFamily = MaterialTheme.typography.labelSmall.fontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.sp
                            ),
                            color = targetAtmo.onSkyPrimary.copy(alpha = 0.94f),
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CelestialProgressArc(
    progress: Float,
    accentColor: Color,
    fromLabel: String,
    toLabel: String,
    textColor: Color,
    arcHeight: androidx.compose.ui.unit.Dp
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .height(arcHeight)
        ) {
            val strokePx = 2.6.dp.toPx()
            val arcWidth = size.width
            val arcDrawHeight = size.height * 1.9f
            val topLeft = Offset(0f, strokePx * 2f)
            val arcSize = Size(arcWidth, arcDrawHeight)

            drawArc(
                color = Color.White.copy(alpha = 0.22f),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawArc(
                color = accentColor,
                startAngle = 180f,
                sweepAngle = 180f * progress,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx * 1.25f, cap = StrokeCap.Round)
            )
            val angleRad = PI * (1.0 - progress)
            val cx = topLeft.x + arcSize.width / 2f + (arcSize.width / 2f) * cos(angleRad).toFloat()
            val cy = topLeft.y + arcSize.height / 2f - (arcSize.height / 2f) * sin(angleRad).toFloat()
            drawCircle(
                color = accentColor.copy(alpha = 0.32f),
                radius = 7.5.dp.toPx(),
                center = Offset(cx, cy)
            )
            drawCircle(
                color = Color.White,
                radius = 4.dp.toPx(),
                center = Offset(cx, cy)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(0.80f),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = fromLabel, style = MaterialTheme.typography.labelSmall, color = textColor)
            Text(text = toLabel, style = MaterialTheme.typography.labelSmall, color = accentColor)
        }
    }
}
