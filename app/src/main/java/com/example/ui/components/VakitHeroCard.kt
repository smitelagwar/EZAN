package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.DailyPrayerTimes
import com.example.model.FastingCountdown
import com.example.model.NextPrayerCountdown
import com.example.model.PrayerType
import com.example.model.TurkishCity
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.PrayerAtmospheres
import com.example.ui.theme.SkyAtmosphere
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
    onSyncClick: () -> Unit = {},
    isMutedToday: Boolean = false,
    activeMuteBadgeLabel: String? = null,
    onToggleMuteToday: () -> Unit = {},
    displayedTimes: DailyPrayerTimes = todayTimes,
    selectedDayOffset: Int = 0,
    onSelectDayOffset: (Int) -> Unit = {},
    isRamadanToday: Boolean = false,
    isFastingViewActive: Boolean = false,
    fastingCountdown: FastingCountdown? = null,
    onToggleFastingQuickView: () -> Unit = {},
    density: HeroDensity = HeroDensity.STANDARD,
    fillHeight: Boolean = false,
    modifier: Modifier = Modifier
) {
    val animLevel = LocalAnimationLevel.current
    val targetAtmo = atmosphereForPeriod(countdown.currentPeriod)
    val colorDur = animLevel.duration(700, 260)
    val topColor by animateColorAsState(
        targetValue = targetAtmo.topColor,
        animationSpec = tween(colorDur, easing = FastOutSlowInEasing),
        label = "hero_top"
    )
    val midColor by animateColorAsState(
        targetValue = targetAtmo.midColor,
        animationSpec = tween(colorDur, easing = FastOutSlowInEasing),
        label = "hero_mid"
    )
    val bottomColor by animateColorAsState(
        targetValue = targetAtmo.bottomColor,
        animationSpec = tween(colorDur, easing = FastOutSlowInEasing),
        label = "hero_bottom"
    )
    val accentGlow by animateColorAsState(
        targetValue = targetAtmo.accentGlow,
        animationSpec = tween(colorDur, easing = FastOutSlowInEasing),
        label = "hero_glow"
    )

    val useFastingDisplay = isFastingViewActive && fastingCountdown != null
    val rawProgress = if (useFastingDisplay) {
        fastingCountdown!!.periodProgress
    } else {
        countdown.periodProgress
    }.coerceIn(0.03f, 0.98f)
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(animLevel.duration(450, 180), easing = FastOutSlowInEasing),
        label = "celestial_progress"
    )

    val effectiveMuteLabel = activeMuteBadgeLabel ?: if (isMutedToday) "Bugün sessiz" else null

    val cardRadius = when (density) {
        HeroDensity.COMPACT -> 24.dp
        HeroDensity.STANDARD -> 26.dp
        HeroDensity.SPACIOUS -> 28.dp
    }
    val verticalPadding = when (density) {
        HeroDensity.COMPACT -> 12.dp
        HeroDensity.STANDARD -> 16.dp
        HeroDensity.SPACIOUS -> 18.dp
    }
    val horizontalPadding = when (density) {
        HeroDensity.COMPACT -> 14.dp
        HeroDensity.STANDARD -> 16.dp
        HeroDensity.SPACIOUS -> 20.dp
    }
    val countdownFontSize = when (density) {
        HeroDensity.COMPACT -> 36.sp
        HeroDensity.STANDARD -> 44.sp
        HeroDensity.SPACIOUS -> 50.sp
    }
    val arcHeight = when (density) {
        HeroDensity.COMPACT -> 13.dp
        HeroDensity.STANDARD -> 20.dp
        HeroDensity.SPACIOUS -> 24.dp
    }

    val cityInteraction = remember { MutableInteractionSource() }
    val cityPressed by cityInteraction.collectIsPressedAsState()
    val cityScale by animateFloatAsState(
        targetValue = if (cityPressed && animLevel.allowsRichMotion) 0.96f else 1f,
        animationSpec = if (animLevel.allowsRichMotion) {
            spring(stiffness = Spring.StiffnessMedium)
        } else {
            tween(0)
        },
        label = "hero_city_scale"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cardRadius)),
        shape = RoundedCornerShape(cardRadius),
        color = topColor,
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.08f))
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
            // Whisper-subtle atmospheric glow + architectural Gün watermark (cached across frames)
            Spacer(
                modifier = Modifier
                    .matchParentSize()
                    .drawWithCache {
                        val w = size.width
                        val h = size.height
                        if (w <= 1f || h <= 1f) {
                            onDrawBehind {}
                        } else {
                            val glowRadius = (w * 0.56f).coerceAtLeast(1f)
                            val glowCenter = Offset(w * 0.5f, h * 0.42f)
                            val glowBrush = Brush.radialGradient(
                                colors = listOf(accentGlow.copy(alpha = 0.14f), Color.Transparent),
                                center = glowCenter,
                                radius = glowRadius
                            )

                            val markSize = minOf(w, h) * 0.80f
                            val ox = w - markSize * 0.68f
                            val oy = -markSize * 0.10f
                            val u = markSize / 100f
                            val watermarkColor = VakitBrandColors.WarmSand.copy(alpha = 0.035f)

                            val minaretPath = Path().apply {
                                moveTo(ox + 19f * u, oy + 16f * u)
                                lineTo(ox + 33f * u, oy + 16f * u)
                                lineTo(ox + 33f * u, oy + 84f * u)
                                lineTo(ox + 19f * u, oy + 84f * u)
                                close()
                            }
                            val domePath = Path().apply {
                                moveTo(ox + 39f * u, oy + 36f * u)
                                cubicTo(
                                    ox + 64f * u, oy + 36f * u,
                                    ox + 81f * u, oy + 54f * u,
                                    ox + 81f * u, oy + 84f * u
                                )
                                lineTo(ox + 39f * u, oy + 84f * u)
                                close()
                            }

                            onDrawBehind {
                                drawCircle(
                                    brush = glowBrush,
                                    radius = glowRadius,
                                    center = glowCenter
                                )
                                drawPath(minaretPath, color = watermarkColor)
                                drawPath(domePath, color = watermarkColor)
                            }
                        }
                    }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (fillHeight) Modifier.fillMaxHeight() else Modifier)
                    .padding(horizontal = horizontalPadding, vertical = verticalPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (fillHeight) Arrangement.SpaceBetween else Arrangement.Top
            ) {
                // iPhone-minimal Top Row: ONLY City Pill (left) + Smart Mute Pill/Button (right)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.09f),
                        shape = CircleShape,
                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.10f)),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .minimumInteractiveComponentSize()
                            .graphicsLayer {
                                scaleX = cityScale
                                scaleY = cityScale
                            }
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = cityInteraction,
                                indication = androidx.compose.material3.ripple(color = VakitBrandColors.GunPaper),
                                onClick = onSelectCityClick
                            )
                            .testTag("city_selector_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = 13.dp,
                                vertical = if (density == HeroDensity.COMPACT) 7.dp else 9.dp
                            ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 1.8.dp,
                                    color = accentGlow
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.ic_vakit_pin),
                                    contentDescription = stringResource(R.string.select_city_cd),
                                    tint = accentGlow,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = city.displayName,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = (-0.1).sp
                                ),
                                color = targetAtmo.onSkyPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                painter = painterResource(R.drawable.ic_vakit_chevron_down),
                                contentDescription = null,
                                tint = targetAtmo.onSkyMuted,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    if (effectiveMuteLabel != null) {
                        Surface(
                            color = VakitBrandColors.CoralStart.copy(alpha = 0.22f),
                            shape = CircleShape,
                            border = BorderStroke(0.85.dp, VakitBrandColors.CoralEnd.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable(onClick = onToggleMuteToday)
                                .testTag("hero_mute_today_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_vakit_bell_off),
                                    contentDescription = stringResource(R.string.unmute_today_cd),
                                    tint = VakitBrandColors.CoralEnd,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = effectiveMuteLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.5.sp
                                    ),
                                    color = VakitBrandColors.CoralEnd,
                                    maxLines = 1
                                )
                            }
                        }
                    } else {
                        IconButton(
                            onClick = onToggleMuteToday,
                            modifier = Modifier.testTag("hero_mute_today_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .background(Color.White.copy(alpha = 0.08f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_vakit_bell_off),
                                    contentDescription = stringResource(R.string.mute_today_cd),
                                    tint = targetAtmo.onSkyMuted,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(if (density == HeroDensity.COMPACT) 4.dp else 8.dp))

                // Center Focus Area: Live Countdown (Today) vs Serene Day Focus (Yesterday / Tomorrow)
                AnimatedContent(
                    targetState = selectedDayOffset,
                    transitionSpec = {
                        if (!animLevel.allowsMotion) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            fadeIn(tween(animLevel.duration(200, 100))) togetherWith
                                fadeOut(tween(animLevel.duration(150, 80)))
                        }
                    },
                    label = "hero_day_content"
                ) { offset ->
                    if (offset == 0) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val showViewSwitch = useFastingDisplay || isRamadanToday
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = accentGlow.copy(alpha = 0.14f),
                                    shape = CircleShape
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .background(accentGlow, CircleShape)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (useFastingDisplay) {
                                                "${fastingCountdown!!.targetTitle} · ${fastingCountdown.targetTime}"
                                            } else {
                                                "${countdown.nextPrayer.turkishName} · ${countdown.nextPrayerTime}"
                                            },
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = targetAtmo.onSkyPrimary,
                                            maxLines = 1,
                                            modifier = Modifier.testTag("hero_target_label")
                                        )
                                    }
                                }

                                if (showViewSwitch) {
                                    Surface(
                                        color = Color.White.copy(alpha = 0.10f),
                                        shape = CircleShape,
                                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.14f)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(CircleShape)
                                            .clickable(onClick = onToggleFastingQuickView)
                                            .testTag("hero_fasting_switch_button")
                                    ) {
                                        Text(
                                            text = if (useFastingDisplay) "Normal" else "İftar · Sahur",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                            color = targetAtmo.onSkyPrimary,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(if (density == HeroDensity.COMPACT) 4.dp else 6.dp))

                            Text(
                                text = if (useFastingDisplay) {
                                    fastingCountdown!!.formattedCountdown
                                } else {
                                    countdown.formattedCountdown
                                },
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontSize = countdownFontSize,
                                    lineHeight = (countdownFontSize.value * 1.04f).sp,
                                    letterSpacing = (-0.6).sp
                                ),
                                color = targetAtmo.onSkyPrimary,
                                maxLines = 1,
                                modifier = Modifier.testTag("live_countdown_text")
                            )

                            Spacer(modifier = Modifier.height(if (density == HeroDensity.COMPACT) 4.dp else 7.dp))

                            CelestialProgressArc(
                                progress = animatedProgress,
                                accentColor = accentGlow,
                                fromLabel = if (useFastingDisplay) fastingCountdown!!.fromLabel else countdown.currentPeriod.turkishName,
                                toLabel = if (useFastingDisplay) fastingCountdown!!.toLabel else countdown.nextPrayer.turkishName,
                                textColor = targetAtmo.onSkyMuted,
                                arcHeight = arcHeight
                            )
                        }
                    } else {
                        val dayTitle = if (offset < 0) "Dün" else "Yarın"
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = if (density == HeroDensity.COMPACT) 6.dp else 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = dayTitle,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = if (density == HeroDensity.COMPACT) 26.sp else 32.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.4).sp
                                ),
                                color = targetAtmo.onSkyPrimary,
                                modifier = Modifier.testTag("hero_offset_day_title")
                            )
                            Text(
                                text = "${displayedTimes.gregorianDisplay} · ${displayedTimes.hijriDisplay}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                color = targetAtmo.onSkyMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Surface(
                                color = Color.White.copy(alpha = 0.14f),
                                shape = CircleShape,
                                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.18f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable { onSelectDayOffset(0) }
                                    .testTag("home_return_today_button")
                            ) {
                                Text(
                                    text = "Bugüne Dön",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = targetAtmo.onSkyPrimary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(if (density == HeroDensity.COMPACT) 6.dp else 10.dp))

                // Minimal iOS Date + Seamless Dün / Bugün / Yarın Strip
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (selectedDayOffset == 0) {
                        Text(
                            text = "${displayedTimes.gregorianDisplay} · ${displayedTimes.hijriDisplay}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = targetAtmo.onSkyMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Serene Glass Pill Switcher: Dün | Bugün | Yarın
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.White.copy(alpha = 0.07f), CircleShape)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val dayItems = listOf(
                            Triple(-1, "Dün", "day_switch_yesterday"),
                            Triple(0, "Bugün", "day_switch_today"),
                            Triple(1, "Yarın", "day_switch_tomorrow")
                        )
                        dayItems.forEach { (offsetVal, label, tag) ->
                            val selected = selectedDayOffset == offsetVal
                            val bgColor by animateColorAsState(
                                targetValue = if (selected) {
                                    Color.White.copy(alpha = 0.17f)
                                } else {
                                    Color.Transparent
                                },
                                animationSpec = tween(animLevel.duration(180, 90)),
                                label = "day_pill_bg_$offsetVal"
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 36.dp)
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(bgColor)
                                    .clickable { onSelectDayOffset(offsetVal) }
                                    .testTag(tag),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 12.5.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = if (selected) targetAtmo.onSkyPrimary else targetAtmo.onSkyMuted,
                                    maxLines = 1
                                )
                            }
                        }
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
    arcHeight: Dp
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
            val strokePx = 2.dp.toPx()
            val arcWidth = size.width
            val arcDrawHeight = size.height * 1.9f
            val topLeft = Offset(0f, strokePx * 2f)
            val arcSize = Size(arcWidth, arcDrawHeight)

            drawArc(
                color = Color.White.copy(alpha = 0.14f),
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
                style = Stroke(width = strokePx * 1.2f, cap = StrokeCap.Round)
            )
            val angleRad = PI * (1.0 - progress)
            val cx = topLeft.x + arcSize.width / 2f + (arcSize.width / 2f) * cos(angleRad).toFloat()
            val cy = topLeft.y + arcSize.height / 2f - (arcSize.height / 2f) * sin(angleRad).toFloat()
            drawCircle(
                color = accentColor.copy(alpha = 0.28f),
                radius = 6.5.dp.toPx(),
                center = Offset(cx, cy)
            )
            drawCircle(
                color = VakitBrandColors.GunPaper,
                radius = 3.4.dp.toPx(),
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
