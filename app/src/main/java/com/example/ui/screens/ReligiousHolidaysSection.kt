package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ReligiousHoliday
import com.example.ui.branding.logo_morph.isSystemReduceMotionEnabled
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.LocalElderlyReadingMode
import com.example.ui.theme.LocalIsDarkTheme
import kotlin.math.PI
import kotlin.math.sin

private val HOLIDAY_SHORT_MONTHS_TR = arrayOf(
    "OCA", "ŞUB", "MAR", "NİS", "MAY", "HAZ",
    "TEM", "AĞU", "EYL", "EKİ", "KAS", "ARA"
)

private enum class HolidayCategory {
    KANDIL,
    RAMAZAN_BAYRAM,
    SACRED_DAY
}

private fun classifyHoliday(name: String): HolidayCategory {
    val lower = name.lowercase(java.util.Locale.forLanguageTag("tr-TR"))
    return when {
        "kandil" in lower || "kadir" in lower -> HolidayCategory.KANDIL
        "ramazan" in lower || "bayram" in lower -> HolidayCategory.RAMAZAN_BAYRAM
        else -> HolidayCategory.SACRED_DAY
    }
}

@Composable
internal fun ReligiousHolidaysView(holidays: List<ReligiousHoliday>) {
    val upcoming = remember(holidays) { holidays.filter { it.daysRemaining >= 0 } }
    val nextHoliday = upcoming.firstOrNull()
    val remainingHolidays = remember(upcoming) {
        if (upcoming.size > 1) upcoming.drop(1) else emptyList()
    }
    var expandedKey by remember { mutableStateOf<String?>(null) }

    if (upcoming.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("holidays_list"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.holidays_empty_title),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("holidays_list"),
        contentPadding = PaddingValues(top = 2.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Distinct Luminous Warm-Gold Spotlight Hero for the Nearest Upcoming Religious Day
        if (nextHoliday != null) {
            item(key = "hero_${nextHoliday.name}_${nextHoliday.gregorianIso}") {
                NextHolidaySpotlightCard(holiday = nextHoliday)
            }
        }

        // 2. Quiet Editorial Timeline for the Remaining Religious Days
        if (remainingHolidays.isNotEmpty()) {
            item(key = "timeline_container") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.holidays_upcoming_section),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.0.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                        modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
                    )

                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            0.9.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            remainingHolidays.forEachIndexed { idx, item ->
                                val rowKey = "${item.name}_${item.gregorianIso}"
                                HolidayTimelineRow(
                                    holiday = item,
                                    expanded = expandedKey == rowKey,
                                    onToggleExpand = {
                                        expandedKey = if (expandedKey == rowKey) null else rowKey
                                    }
                                )
                                if (idx < remainingHolidays.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 74.dp, end = 16.dp),
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f)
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

/**
 * Minimalist yet unmistakable warm-gold sanctuary spotlight card for the nearest religious day
 * (e.g., Miraç Kandili). Uses a dedicated luminous amber/gold palette distinct from the app's
 * emerald chrome, accompanied by a serene breathing golden halo, gentle crescent-star float,
 * pulsing indicator beacon, and subtle top-edge light sheen.
 */
@Composable
private fun NextHolidaySpotlightCard(holiday: ReligiousHoliday) {
    val isDark = LocalIsDarkTheme.current
    val elderly = LocalElderlyReadingMode.current
    val animLevel = LocalAnimationLevel.current
    val context = LocalContext.current
    val isLightweight = com.example.ui.theme.LocalLightweightMode.current
    val reduceMotion = remember(context) { isSystemReduceMotionEnabled(context) }
    val allowMotion = !reduceMotion && animLevel.allowsMotion
    val allowRichMotion = !reduceMotion && animLevel.allowsRichMotion && !isLightweight

    // Entrance reveal (smooth rise + fade)
    val entranceProgress = remember { Animatable(if (allowMotion) 0f else 1f) }
    LaunchedEffect(holiday.gregorianIso, allowMotion) {
        if (!allowMotion) {
            entranceProgress.snapTo(1f)
        } else {
            entranceProgress.snapTo(0f)
            entranceProgress.animateTo(
                targetValue = 1f,
                animationSpec = if (isLightweight) {
                    tween(durationMillis = 160, easing = FastOutSlowInEasing)
                } else {
                    spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                }
            )
        }
    }

    // Serene continuous ambient motion kept strictly as State<Float> and read ONLY in drawBehind/Canvas
    // so NextHolidaySpotlightCard incurs ZERO per-frame recompositions (0 vs 60–120/sec).
    val breathState: androidx.compose.runtime.State<Float>?
    val beaconState: androidx.compose.runtime.State<Float>?
    val sheenState: androidx.compose.runtime.State<Float>?
    if (allowRichMotion) {
        val infinite = rememberInfiniteTransition(label = "nearest_holiday_ambient")
        breathState = infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "holiday_breath"
        )
        beaconState = infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2100, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "holiday_beacon"
        )
        sheenState = infinite.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.65f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "holiday_sheen"
        )
    } else {
        breathState = null
        beaconState = null
        sheenState = null
    }

    // Distinct Warm Amber / Champagne Gold signature palette (intentionally separate from emerald chrome)
    val goldAccent = if (isDark) Color(0xFFF6C453) else Color(0xFFB37408)
    val goldBright = if (isDark) Color(0xFFFFDF8E) else Color(0xFFD9951C)
    val titleColor = if (isDark) Color(0xFFFFF8E8) else Color(0xFF2B1D06)
    val dateColor = if (isDark) Color(0xFFE7D0A1) else Color(0xFF70511C)
    val descColor = if (isDark) Color(0xFFCBBBA0) else Color(0xFF6B5836)
    val cardGradientColors = remember(isDark) {
        if (isDark) {
            listOf(
                Color(0xFF251D0F),
                Color(0xFF1A140B),
                Color(0xFF13100A)
            )
        } else {
            listOf(
                Color(0xFFFFFCF3),
                Color(0xFFFAF0D8),
                Color(0xFFF4E4BE)
            )
        }
    }
    val staticBorderAlpha = if (isDark) 0.46f else 0.48f
    val medallionBg = remember(isDark, goldAccent) {
        goldAccent.copy(alpha = if (isDark) 0.15f else 0.125f)
    }
    val medallionBorder = remember(isDark, goldAccent) {
        goldAccent.copy(alpha = if (isDark) 0.42f else 0.34f)
    }

    val statusBadgeText = when (holiday.daysRemaining) {
        0 -> stringResource(R.string.holidays_today_badge)
        1 -> stringResource(R.string.holidays_tomorrow_badge)
        else -> stringResource(R.string.holidays_nearest_badge)
    }

    val showProximityBar = holiday.daysRemaining in 0..45
    val targetProximity = remember(holiday.daysRemaining) {
        if (holiday.daysRemaining <= 0) {
            1f
        } else {
            (1f - (holiday.daysRemaining.toFloat() / 45f)).coerceIn(0.14f, 0.96f)
        }
    }
    val animatedProximity by animateFloatAsState(
        targetValue = targetProximity,
        animationSpec = tween(durationMillis = if (allowMotion) 750 else 0, easing = FastOutSlowInEasing),
        label = "holiday_proximity_bar"
    )

    val cardShape = RoundedCornerShape(24.dp)
    val crescentOuter = remember { Path() }
    val crescentInner = remember { Path() }
    val crescentPath = remember { Path() }
    val starPath = remember { Path() }

    Surface(
        shape = cardShape,
        color = Color.Transparent,
        border = BorderStroke(1.15.dp, goldAccent.copy(alpha = staticBorderAlpha)),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val p = entranceProgress.value.coerceIn(0f, 1f)
                alpha = p
                translationY = (1f - p) * 14.dp.toPx()
                val scale = 0.975f + 0.025f * p
                scaleX = scale
                scaleY = scale
            }
            .testTag("nearest_holiday_spotlight")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(Brush.linearGradient(colors = cardGradientColors))
                .drawBehind {
                    val w = size.width
                    val h = size.height
                    if (w <= 1f || h <= 1f) return@drawBehind

                    val effectiveBreath = breathState?.value ?: 0.55f
                    val effectiveSheen = sheenState?.value ?: -1f

                    // 1) Breathing warm golden sanctuary halo emanating softly from top-right
                    val haloCenter = Offset(w * 0.86f, h * 0.22f)
                    val haloRadius = (maxOf(w, h) * (0.58f + effectiveBreath * 0.14f)).coerceAtLeast(1f)
                    val haloPeakAlpha = if (isDark) {
                        0.15f + effectiveBreath * 0.11f
                    } else {
                        0.12f + effectiveBreath * 0.08f
                    }
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                goldBright.copy(alpha = haloPeakAlpha),
                                goldAccent.copy(alpha = haloPeakAlpha * 0.35f),
                                Color.Transparent
                            ),
                            center = haloCenter,
                            radius = haloRadius
                        ),
                        radius = haloRadius,
                        center = haloCenter
                    )

                    // 2) Minimalist geometric crescent & single twinkling star watermark (cached PathOp + GPU translate)
                    val floatOffsetY = if (allowMotion) {
                        (sin(effectiveBreath * PI).toFloat() - 0.5f) * 3.dp.toPx()
                    } else {
                        0f
                    }
                    val crescentCenter = Offset(w - 28.dp.toPx(), 27.dp.toPx() + floatOffsetY)
                    val crescentR = 12.dp.toPx()
                    if (crescentPath.isEmpty) {
                        crescentOuter.reset()
                        crescentOuter.addOval(
                            androidx.compose.ui.geometry.Rect(
                                center = Offset.Zero,
                                radius = crescentR
                            )
                        )
                        crescentInner.reset()
                        crescentInner.addOval(
                            androidx.compose.ui.geometry.Rect(
                                center = Offset(crescentR * 0.42f, -crescentR * 0.18f),
                                radius = crescentR * 0.86f
                            )
                        )
                        crescentPath.op(crescentOuter, crescentInner, PathOperation.Difference)
                    }
                    val crescentAlpha = if (isDark) {
                        0.22f + effectiveBreath * 0.15f
                    } else {
                        0.24f + effectiveBreath * 0.13f
                    }
                    translate(
                        left = crescentCenter.x,
                        top = crescentCenter.y
                    ) {
                        drawPath(path = crescentPath, color = goldBright.copy(alpha = crescentAlpha))
                    }

                    // Delicate 4-point star tucked beside the crescent
                    val starCenter = Offset(
                        crescentCenter.x + crescentR * 0.62f,
                        crescentCenter.y - crescentR * 0.30f
                    )
                    val starR = (2.8f + effectiveBreath * 1.1f).dp.toPx()
                    starPath.reset()
                    starPath.moveTo(starCenter.x, starCenter.y - starR)
                    starPath.quadraticTo(starCenter.x, starCenter.y, starCenter.x + starR, starCenter.y)
                    starPath.quadraticTo(starCenter.x, starCenter.y, starCenter.x, starCenter.y + starR)
                    starPath.quadraticTo(starCenter.x, starCenter.y, starCenter.x - starR, starCenter.y)
                    starPath.quadraticTo(starCenter.x, starCenter.y, starCenter.x, starCenter.y - starR)
                    starPath.close()
                    drawPath(
                        path = starPath,
                        color = goldBright.copy(alpha = (crescentAlpha + 0.16f).coerceAtMost(0.60f))
                    )

                    // 3) Quiet luxury golden light sheen gliding across the card surface
                    if (effectiveSheen in -0.25f..1.25f) {
                        val bandW = w * 0.42f
                        val cx = w * effectiveSheen
                        val sheenAlpha = if (isDark) 0.10f else 0.24f
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    goldBright.copy(alpha = sheenAlpha),
                                    Color.Transparent
                                ),
                                start = Offset(cx - bandW * 0.5f, 0f),
                                end = Offset(cx + bandW * 0.5f, h * 0.65f)
                            )
                        )
                    }
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = if (elderly) 22.dp else 19.dp)
            ) {
                // Top Row: Pulsing Warm-Gold Live Pill + Hijri Date
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = CircleShape,
                        color = goldAccent.copy(alpha = if (isDark) 0.16f else 0.14f),
                        border = BorderStroke(0.75.dp, goldAccent.copy(alpha = 0.42f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            // Pulsing Golden Beacon Dot (state read strictly inside Canvas draw phase)
                            Canvas(modifier = Modifier.size(10.dp)) {
                                val c = Offset(size.width * 0.5f, size.height * 0.5f)
                                val baseR = 3.dp.toPx()
                                if (allowMotion) {
                                    val effectiveBeacon = beaconState?.value ?: 0f
                                    val pulseR = baseR + 4.5.dp.toPx() * effectiveBeacon
                                    val pulseA = (1f - effectiveBeacon).coerceIn(0f, 1f) * 0.68f
                                    drawCircle(
                                        color = goldAccent.copy(alpha = pulseA),
                                        radius = pulseR,
                                        center = c
                                    )
                                }
                                drawCircle(
                                    color = goldAccent,
                                    radius = baseR,
                                    center = c
                                )
                            }
                            Text(
                                text = statusBadgeText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = if (elderly) 12.sp else 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.25.sp
                                ),
                                color = goldAccent
                            )
                        }
                    }

                    Text(
                        text = holiday.hijriDisplay,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = if (elderly) 14.sp else 12.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = dateColor.copy(alpha = 0.88f),
                        modifier = Modifier.padding(end = 34.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Main Focal Row: Holiday Name + Gregorian Date + Poetic Meaning | Sculptural Countdown Medallion
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = holiday.name,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = if (elderly) 26.sp else 23.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp,
                                lineHeight = if (elderly) 31.sp else 28.sp
                            ),
                            color = titleColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = holiday.gregorianDisplay,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = if (elderly) 16.sp else 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = goldAccent
                        )
                        if (holiday.description.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = holiday.description,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = if (elderly) 14.5.sp else 12.5.sp,
                                    lineHeight = if (elderly) 20.sp else 17.sp
                                ),
                                color = descColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    // Sculptural Warm-Gold Countdown Medallion
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = medallionBg,
                        border = BorderStroke(1.dp, medallionBorder),
                        modifier = Modifier.widthIn(min = if (elderly) 88.dp else 78.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(
                                horizontal = if (elderly) 16.dp else 14.dp,
                                vertical = if (elderly) 13.dp else 11.dp
                            ),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            when (holiday.daysRemaining) {
                                0 -> {
                                    Text(
                                        text = stringResource(R.string.holidays_today),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = if (elderly) 18.sp else 16.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = goldAccent
                                    )
                                }
                                1 -> {
                                    Text(
                                        text = stringResource(R.string.holidays_tomorrow),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = if (elderly) 18.sp else 16.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = goldAccent
                                    )
                                }
                                else -> {
                                    Text(
                                        text = "${holiday.daysRemaining}",
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = if (elderly) 34.sp else 30.sp,
                                            lineHeight = if (elderly) 36.sp else 32.sp
                                        ),
                                        color = titleColor
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(R.string.holidays_days_unit),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = if (elderly) 12.sp else 10.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = goldAccent,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // Minimalist Golden Proximity Line (visualizes closeness within 45 days)
                if (showProximityBar) {
                    Spacer(modifier = Modifier.height(15.dp))
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                    ) {
                        val h = size.height
                        val trackH = 2.6.dp.toPx()
                        val trackTop = (h - trackH) * 0.5f
                        val radius = CornerRadius(trackH * 0.5f, trackH * 0.5f)
                        drawRoundRect(
                            color = goldAccent.copy(alpha = if (isDark) 0.16f else 0.18f),
                            topLeft = Offset(0f, trackTop),
                            size = Size(size.width, trackH),
                            cornerRadius = radius
                        )
                        val fillW = (size.width * animatedProximity).coerceIn(trackH, size.width)
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    goldAccent.copy(alpha = 0.55f),
                                    goldBright
                                ),
                                startX = 0f,
                                endX = fillW
                            ),
                            topLeft = Offset(0f, trackTop),
                            size = Size(fillW, trackH),
                            cornerRadius = radius
                        )
                        // Subtle glowing tip dot at the leading edge
                        val tipBreath = breathState?.value ?: 0.5f
                        drawCircle(
                            color = goldBright,
                            radius = (2.1f + tipBreath * 0.5f).dp.toPx(),
                            center = Offset(fillW.coerceAtMost(size.width - 2.dp.toPx()), h * 0.5f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HolidayTimelineRow(
    holiday: ReligiousHoliday,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val elderly = LocalElderlyReadingMode.current
    val isDark = LocalIsDarkTheme.current
    val (dayNum, monthShort) = remember(holiday.gregorianIso) {
        parseIsoDayMonthBadge(holiday.gregorianIso)
    }
    val category = remember(holiday.name) { classifyHoliday(holiday.name) }
    val isSoon = holiday.daysRemaining in 0..30

    val categoryDotColor = when (category) {
        HolidayCategory.KANDIL -> if (isDark) Color(0xFFE6B555) else Color(0xFFB37408)
        HolidayCategory.RAMAZAN_BAYRAM -> MaterialTheme.colorScheme.primary
        HolidayCategory.SACRED_DAY -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleExpand)
            .padding(horizontal = 14.dp, vertical = if (elderly) 15.dp else 13.dp)
            .heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Clean Tabular Date Tile
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isSoon) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                modifier = Modifier.size(if (elderly) 56.dp else 48.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = dayNum,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = if (elderly) 18.sp else 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = if (elderly) 20.sp else 16.sp
                        ),
                        color = if (isSoon) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    Text(
                        text = monthShort,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = if (elderly) 11.5.sp else 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = if (elderly) 13.sp else 11.sp
                        ),
                        color = if (isSoon) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Holiday Name + Quiet Category Dot + Hijri Date
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = holiday.name,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = if (elderly) 18.sp else 14.5.sp,
                        fontWeight = if (elderly) FontWeight.Bold else FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (elderly) 2 else 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .background(categoryDotColor, CircleShape)
                    )
                    Text(
                        text = holiday.hijriDisplay,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = if (elderly) 14.5.sp else 12.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Minimal Countdown Pill
            val countdownLabel = when {
                holiday.daysRemaining == 0 -> stringResource(R.string.holidays_today)
                holiday.daysRemaining == 1 -> stringResource(R.string.holidays_tomorrow)
                holiday.daysRemaining > 1 -> stringResource(R.string.holidays_days_short, holiday.daysRemaining)
                else -> stringResource(R.string.holidays_passed)
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isSoon) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.58f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
                }
            ) {
                Text(
                    text = countdownLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isSoon) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = if (isSoon) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        // Subtle expandable description on tap — hidden by default for pure minimalism
        AnimatedVisibility(
            visible = expanded && holiday.description.isNotBlank(),
            enter = fadeIn(tween(180)) + expandVertically(tween(220)),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
        ) {
            Text(
                text = holiday.description,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = if (elderly) 14.5.sp else 12.5.sp,
                    lineHeight = if (elderly) 20.sp else 17.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.88f),
                modifier = Modifier.padding(start = if (elderly) 68.dp else 60.dp, top = 8.dp, end = 4.dp)
            )
        }
    }
}

private fun parseIsoDayMonthBadge(dateIso: String): Pair<String, String> {
    val parts = dateIso.split("-")
    val m = parts.getOrNull(1)?.toIntOrNull() ?: 1
    val d = parts.getOrNull(2)?.toIntOrNull() ?: 1
    val monthShort = HOLIDAY_SHORT_MONTHS_TR.getOrElse((m - 1).coerceIn(0, 11)) { "" }
    return d.toString() to monthShort
}
