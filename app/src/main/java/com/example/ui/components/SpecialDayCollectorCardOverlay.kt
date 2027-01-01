package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.ReligiousHoliday
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.LocalElderlyReadingMode
import com.example.ui.theme.LocalLightweightMode
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class CollectorCardRarity(
    val badgeLabel: String,
    val primaryFoil: Color,
    val secondaryFoil: Color,
    val deepBgTop: Color,
    val deepBgMid: Color,
    val deepBgBottom: Color,
    val frameAccent: Color
) {
    KANDIL_GOLD(
        badgeLabel = "MÜBAREK KANDİL",
        primaryFoil = Color(0xFFFFDF86),
        secondaryFoil = Color(0xFFE09F24),
        deepBgTop = Color(0xFF1D1736),
        deepBgMid = Color(0xFF141129),
        deepBgBottom = Color(0xFF0B0A17),
        frameAccent = Color(0xFFF6C453)
    ),
    KADIR_MYTHIC(
        badgeLabel = "BİN AYDAN HAYIRLI",
        primaryFoil = Color(0xFF9DF7E7),
        secondaryFoil = Color(0xFFF7C95C),
        deepBgTop = Color(0xFF11263B),
        deepBgMid = Color(0xFF0C1A2D),
        deepBgBottom = Color(0xFF070F1B),
        frameAccent = Color(0xFF66E2CC)
    ),
    BAYRAM_EMERALD(
        badgeLabel = "MÜBAREK BAYRAM",
        primaryFoil = Color(0xFF7AE8D2),
        secondaryFoil = Color(0xFFFFD87D),
        deepBgTop = Color(0xFF0D352E),
        deepBgMid = Color(0xFF0A2621),
        deepBgBottom = Color(0xFF061714),
        frameAccent = Color(0xFF4FD1BC)
    ),
    SACRED_CELESTIAL(
        badgeLabel = "MÜBAREK GÜN",
        primaryFoil = Color(0xFFFFD29E),
        secondaryFoil = Color(0xFFD68D45),
        deepBgTop = Color(0xFF281B18),
        deepBgMid = Color(0xFF1A1311),
        deepBgBottom = Color(0xFF100C0B),
        frameAccent = Color(0xFFE8A964)
    )
}

data class SpecialDayCardContent(
    val holiday: ReligiousHoliday,
    val rarity: CollectorCardRarity,
    val greetingTitle: String,
    val duaMessage: String,
    val isPreview: Boolean = false
)

object SpecialDayCardCatalog {

    fun toCardContent(holiday: ReligiousHoliday, isPreview: Boolean = false): SpecialDayCardContent {
        val lower = holiday.name.lowercase(Locale.forLanguageTag("tr-TR"))
        val rarity = when {
            "kadir" in lower -> CollectorCardRarity.KADIR_MYTHIC
            "kandil" in lower -> CollectorCardRarity.KANDIL_GOLD
            "bayram" in lower || "ramazan" in lower || "arefe" in lower -> CollectorCardRarity.BAYRAM_EMERALD
            else -> CollectorCardRarity.SACRED_CELESTIAL
        }
        val greeting = when {
            "miraç" in lower -> "Miraç Kandiliniz Mübarek Olsun"
            "regaip" in lower || "regaib" in lower -> "Regaip Kandiliniz Mübarek Olsun"
            "berat" in lower -> "Berat Kandiliniz Mübarek Olsun"
            "mevlid" in lower || "mevlit" in lower -> "Mevlid Kandiliniz Mübarek Olsun"
            "kadir" in lower -> "Kadir Geceniz Mübarek Olsun"
            "ramazan bayram" in lower -> "Ramazan Bayramınız Mübarek Olsun"
            "kurban bayram" in lower -> "Kurban Bayramınız Mübarek Olsun"
            "ramazan" in lower -> "Hoş Geldin Ya Şehr-i Ramazan"
            else -> "${holiday.name} Mübarek Olsun"
        }
        val dua = holiday.description.takeIf { it.isNotBlank() }
            ?: "Bu mübarek zaman diliminin gönlünüze huzur, evinize bereket ve dualarınıza kabul getirmesini dileriz."
        return SpecialDayCardContent(
            holiday = holiday,
            rarity = rarity,
            greetingTitle = greeting,
            duaMessage = dua,
            isPreview = isPreview
        )
    }

    val testPresets: List<ReligiousHoliday> = listOf(
        ReligiousHoliday(
            name = "Miraç Kandili",
            hijriDisplay = "27 Recep",
            gregorianIso = "test-mirac",
            gregorianDisplay = "Mübarek Gece",
            daysRemaining = 0,
            description = "Peygamber Efendimizin (s.a.v.) Mescid-i Haram'dan Mescid-i Aksa'ya ve semaya yükseldiği, beş vakit namazın hediye edildiği mübarek gece."
        ),
        ReligiousHoliday(
            name = "Kadir Gecesi",
            hijriDisplay = "27 Ramazan",
            gregorianIso = "test-kadir",
            gregorianDisplay = "Bin Aydan Hayırlı Gece",
            daysRemaining = 0,
            description = "Kur'an-ı Kerim'in indirilmeye başlandığı, esenlik ve rahmetle dolu, bin aydan daha hayırlı mübarek gece."
        ),
        ReligiousHoliday(
            name = "Berat Kandili",
            hijriDisplay = "15 Şaban",
            gregorianIso = "test-berat",
            gregorianDisplay = "Bağışlanma Gecesi",
            daysRemaining = 0,
            description = "Rahmet, mağfiret ve arınma kapılarının sonuna kadar açıldığı, Ramazan'ın müjdecisi mübarek gece."
        ),
        ReligiousHoliday(
            name = "Ramazan Bayramı",
            hijriDisplay = "1 Şevval",
            gregorianIso = "test-ramazan-bayrami",
            gregorianDisplay = "Bayramın 1. Günü",
            daysRemaining = 0,
            description = "Oruç ve ibadetle geçen mübarek Ramazan ayının ardından gelen sevinç, kardeşlik ve şükür bayramı."
        ),
        ReligiousHoliday(
            name = "Mevlid Kandili",
            hijriDisplay = "12 Rebiülevvel",
            gregorianIso = "test-mevlid",
            gregorianDisplay = "Veladet Gecesi",
            daysRemaining = 0,
            description = "Alemlere rahmet olarak gönderilen Sevgili Peygamberimizin (s.a.v.) dünyayı teşrif ettiği mübarek gece."
        )
    )
}

/**
 * Full-screen collectible 3D holographic card overlay (Pokémon / Brawl Stars collector-card feel)
 * for Kandil & Special Religious Days.
 *
 * - Supports 360° omnidirectional swipe/throw (left, right, up, down, diagonal) with 3D perspective tilt.
 * - Features a clear 48dp top-right × close button and accessible bottom "Gördüm · Kaldır" button
 *   so elderly users and power users alike can dismiss effortlessly after viewing once.
 */
@Composable
fun SpecialDayCollectorCardOverlay(
    card: SpecialDayCardContent,
    onDismiss: () -> Unit
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val animLevel = LocalAnimationLevel.current
    val isLightweight = LocalLightweightMode.current
    val elderly = LocalElderlyReadingMode.current
    val scope = rememberCoroutineScope()

    val offsetX = remember(card.holiday.cardId) { Animatable(0f) }
    val offsetY = remember(card.holiday.cardId) { Animatable(0f) }
    val entranceScale = remember(card.holiday.cardId) {
        Animatable(if (animLevel.allowsMotion) 0.82f else 1f)
    }
    val entranceAlpha = remember(card.holiday.cardId) {
        Animatable(if (animLevel.allowsMotion) 0f else 1f)
    }
    var isDismissing by remember(card.holiday.cardId) { mutableStateOf(false) }
    var isDragging by remember(card.holiday.cardId) { mutableStateOf(false) }

    val dismissDistancePx = with(density) { 94.dp.toPx() }
    val flingThrowDistancePx = with(density) { 640.dp.toPx() }

    LaunchedEffect(card.holiday.cardId, animLevel) {
        if (!animLevel.allowsMotion) {
            entranceScale.snapTo(1f)
            entranceAlpha.snapTo(1f)
        } else {
            launch {
                entranceAlpha.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
            }
            launch {
                entranceScale.animateTo(
                    targetValue = 1f,
                    animationSpec = if (isLightweight) {
                        tween(200, easing = FastOutSlowInEasing)
                    } else {
                        spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    }
                )
            }
        }
    }

    fun triggerAnimatedDismiss(
        throwDirX: Float,
        throwDirY: Float,
        throwSpeedPxPerSec: Float = 0f
    ) {
        if (isDismissing) return
        isDismissing = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            if (!animLevel.allowsMotion) {
                onDismiss()
                return@launch
            }
            val len = hypot(throwDirX, throwDirY).coerceAtLeast(1f)
            // Faster flicks launch the card off-screen snappier (165ms..240ms) for authentic card-throw feel
            val speedFactor = (throwSpeedPxPerSec / 2600f).coerceIn(0f, 1f)
            val throwDurationMs = (240 - (75 * speedFactor)).toInt().coerceIn(165, 240)
            val targetX = offsetX.value + (throwDirX / len) * flingThrowDistancePx
            val targetY = offsetY.value + (throwDirY / len) * flingThrowDistancePx
            launch { offsetX.animateTo(targetX, tween(throwDurationMs, easing = FastOutSlowInEasing)) }
            launch { offsetY.animateTo(targetY, tween(throwDurationMs, easing = FastOutSlowInEasing)) }
            launch { entranceScale.animateTo(0.76f, tween(throwDurationMs - 15, easing = FastOutSlowInEasing)) }
            entranceAlpha.animateTo(0f, tween(throwDurationMs - 25, easing = FastOutSlowInEasing))
            onDismiss()
        }
    }

    // Idle holographic shimmer held as State<Float>? so reads stay strictly in GPU/Draw phases (ZERO recompositions!)
    val idleSheenState: androidx.compose.runtime.State<Float>?
    val idleFloatState: androidx.compose.runtime.State<Float>?
    if (animLevel.allowsRichMotion && !isLightweight) {
        val infinite = rememberInfiniteTransition(label = "collector_card_holo")
        idleSheenState = infinite.animateFloat(
            initialValue = -0.4f,
            targetValue = 1.6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "collector_sheen"
        )
        idleFloatState = infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "collector_float"
        )
    } else {
        idleSheenState = null
        idleFloatState = null
    }

    // Only flip Composition ONCE when user crosses the throw threshold — NOT on every drag pixel!
    val isPastThrowThreshold by remember(card.holiday.cardId, dismissDistancePx) {
        androidx.compose.runtime.derivedStateOf {
            hypot(offsetX.value, offsetY.value) >= dismissDistancePx
        }
    }
    var thresholdHapticFired by remember(card.holiday.cardId) { mutableStateOf(false) }
    LaunchedEffect(isPastThrowThreshold, isDragging) {
        if (isDragging && isPastThrowThreshold && !thresholdHapticFired) {
            thresholdHapticFired = true
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else if (!isPastThrowThreshold) {
            thresholdHapticFired = false
        }
    }

    val bobAmplitudePx = with(density) { 6.dp.toPx() }
    val cameraDistancePx = 14f * density.density
    val rarity = card.rarity
    val cardShape = remember { RoundedCornerShape(28.dp) }
    val foilBorderBrush = remember(rarity) {
        Brush.linearGradient(
            colors = listOf(
                rarity.primaryFoil,
                rarity.secondaryFoil,
                Color.White.copy(alpha = 0.92f),
                rarity.primaryFoil,
                rarity.secondaryFoil
            )
        )
    }
    val cardBgBrush = remember(rarity) {
        Brush.verticalGradient(
            colors = listOf(
                rarity.deepBgTop,
                rarity.deepBgMid,
                rarity.deepBgBottom
            )
        )
    }

    Dialog(
        onDismissRequest = { triggerAnimatedDismiss(0f, 1f) },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        BackHandler(enabled = !isDismissing) {
            triggerAnimatedDismiss(0f, 1f)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                // Draw-phase scrim fade reacting smoothly to entrance AND card drag-away distance
                .drawBehind {
                    val dist = hypot(offsetX.value, offsetY.value)
                    val dragFade = (1f - (dist / (dismissDistancePx * 3.2f)).coerceIn(0f, 0.55f))
                    drawRect(Color.Black.copy(alpha = 0.78f * entranceAlpha.value * dragFade))
                }
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .testTag("special_day_collector_overlay"),
            contentAlignment = Alignment.Center
        ) {
            // Subtle backdrop click area to dismiss if user taps outside card
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { triggerAnimatedDismiss(0f, 1f) }
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 390.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (card.isPreview) {
                    Surface(
                        shape = CircleShape,
                        color = rarity.frameAccent.copy(alpha = 0.20f),
                        border = BorderStroke(1.dp, rarity.frameAccent.copy(alpha = 0.55f)),
                        modifier = Modifier.graphicsLayer { alpha = entranceAlpha.value }
                    ) {
                        Text(
                            text = "Önizleme · Herhangi bir yöne fırlatıp deneyin",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = rarity.primaryFoil,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }

                // 3D Swipeable Collectible Trading Card (100% GPU graphicsLayer — zero recompositions per drag frame!)
                val velocityTracker = remember(card.holiday.cardId) { VelocityTracker() }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(if (elderly) 0.68f else 0.72f)
                        .graphicsLayer {
                            val ox = offsetX.value
                            val oy = offsetY.value
                            val dragDist = hypot(ox, oy)
                            val dragProg = (dragDist / dismissDistancePx).coerceIn(0f, 1.8f)
                            val idleBobPx = if (!isDragging && idleFloatState != null) {
                                (idleFloatState.value - 0.5f) * bobAmplitudePx
                            } else {
                                0f
                            }
                            val dynScale = (entranceScale.value * (1f - (dragProg * 0.075f).coerceAtMost(0.18f)))
                                .coerceAtLeast(0.65f)
                            translationX = ox
                            translationY = oy + idleBobPx
                            scaleX = dynScale
                            scaleY = dynScale
                            rotationZ = ((ox / dismissDistancePx) * 11f).coerceIn(-24f, 24f)
                            if (!isLightweight) {
                                rotationY = ((ox / dismissDistancePx) * 16f).coerceIn(-24f, 24f)
                                rotationX = ((-oy / dismissDistancePx) * 14f).coerceIn(-22f, 22f)
                                cameraDistance = cameraDistancePx
                            }
                            alpha = (entranceAlpha.value * (1f - ((dragProg - 0.9f).coerceAtLeast(0f) * 0.45f)))
                                .coerceIn(0f, 1f)
                        }
                        .pointerInput(card.holiday.cardId) {
                            detectDragGestures(
                                onDragStart = {
                                    isDragging = true
                                    velocityTracker.resetTracking()
                                },
                                onDrag = { change, dragAmount ->
                                    if (isDismissing) return@detectDragGestures
                                    change.consume()
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    val nextX = offsetX.value + dragAmount.x
                                    val nextY = offsetY.value + dragAmount.y
                                    scope.launch {
                                        offsetX.snapTo(nextX)
                                        offsetY.snapTo(nextY)
                                    }
                                },
                                onDragEnd = {
                                    isDragging = false
                                    if (isDismissing) return@detectDragGestures
                                    val velocity = velocityTracker.calculateVelocity()
                                    val speed = hypot(velocity.x, velocity.y)
                                    val dist = hypot(offsetX.value, offsetY.value)
                                    if (dist >= dismissDistancePx || speed >= 540f) {
                                        val dirX = if (speed >= 540f && hypot(velocity.x, velocity.y) > 1f) {
                                            velocity.x
                                        } else {
                                            offsetX.value
                                        }
                                        val dirY = if (speed >= 540f && hypot(velocity.x, velocity.y) > 1f) {
                                            velocity.y
                                        } else {
                                            offsetY.value
                                        }
                                        triggerAnimatedDismiss(
                                            throwDirX = if (hypot(dirX, dirY) < 1f) 1f else dirX,
                                            throwDirY = dirY,
                                            throwSpeedPxPerSec = speed
                                        )
                                    } else {
                                        // Crisp, elastic Pokémon-card spring back to center
                                        scope.launch {
                                            if (animLevel.allowsMotion && !isLightweight) {
                                                launch {
                                                    offsetX.animateTo(
                                                        0f,
                                                        spring(dampingRatio = 0.64f, stiffness = 460f)
                                                    )
                                                }
                                                offsetY.animateTo(
                                                    0f,
                                                    spring(dampingRatio = 0.64f, stiffness = 460f)
                                                )
                                            } else {
                                                offsetX.snapTo(0f)
                                                offsetY.snapTo(0f)
                                            }
                                        }
                                    }
                                },
                                onDragCancel = {
                                    isDragging = false
                                    scope.launch {
                                        offsetX.snapTo(0f)
                                        offsetY.snapTo(0f)
                                    }
                                }
                            )
                        }
                        .testTag("special_day_collector_card")
                ) {
                    // Outer Metallic Holographic Foil Rim
                    Surface(
                        shape = cardShape,
                        color = Color.Transparent,
                        border = BorderStroke(width = 3.dp, brush = foilBorderBrush),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(cardShape)
                                .background(cardBgBrush)
                                // Dynamic holographic prismatic glare reacting 1:1 in DrawScope
                                .drawWithContent {
                                    drawContent()
                                    val w = size.width
                                    val h = size.height
                                    if (w > 1f && h > 1f) {
                                        val foilShift = if (isDragging) {
                                            0.5f + (offsetX.value / (dismissDistancePx * 1.8f))
                                        } else {
                                            idleSheenState?.value ?: 0.55f
                                        }
                                        if (foilShift in -0.35f..1.45f) {
                                            val bandW = w * 0.55f
                                            val cx = w * foilShift
                                            drawRect(
                                                brush = Brush.linearGradient(
                                                    colors = listOf(
                                                        Color.Transparent,
                                                        rarity.primaryFoil.copy(alpha = if (isDragging) 0.22f else 0.14f),
                                                        Color.White.copy(alpha = if (isDragging) 0.18f else 0.10f),
                                                        rarity.frameAccent.copy(alpha = 0.12f),
                                                        Color.Transparent
                                                    ),
                                                    start = Offset(cx - bandW, 0f),
                                                    end = Offset(cx + bandW * 0.4f, h)
                                                )
                                            )
                                        }
                                    }
                                }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                // Top Bar: Rarity Crest Pill + Prominent Top-Right Close (×) Button
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = rarity.frameAccent.copy(alpha = 0.18f),
                                        border = BorderStroke(1.dp, rarity.primaryFoil.copy(alpha = 0.55f))
                                    ) {
                                        Text(
                                            text = "✦ ${rarity.badgeLabel}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = if (elderly) 12.sp else 10.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = 1.1.sp
                                            ),
                                            color = rarity.primaryFoil,
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                        )
                                    }

                                    // Accessible 48dp touch target Close button (×) at top-right
                                    IconButton(
                                        onClick = { triggerAnimatedDismiss(1f, -0.4f, 1600f) },
                                        modifier = Modifier.testTag("special_day_card_close_btn")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .background(
                                                    Color.White.copy(alpha = 0.16f),
                                                    CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_vakit_clear),
                                                contentDescription = stringResource(R.string.close_cd),
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                // Collectible Art Frame (Celestial Seljuk Star + Glowing Crescent & Stars)
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = Color.Black.copy(alpha = 0.25f),
                                    border = BorderStroke(1.4.dp, rarity.primaryFoil.copy(alpha = 0.48f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(0.46f)
                                ) {
                                    CollectorSacredArtCanvas(
                                        rarity = rarity,
                                        phaseProvider = { idleFloatState?.value ?: 0.5f },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                // Holiday Name & Date Crest
                                Text(
                                    text = card.holiday.name,
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontSize = if (elderly) 29.sp else 25.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = (-0.4).sp
                                    ),
                                    color = Color(0xFFFFFCF2),
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("special_day_card_title")
                                )

                                Spacer(modifier = Modifier.height(4.dp))

                                Text(
                                    text = "${card.holiday.hijriDisplay} · ${card.holiday.gregorianDisplay}",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = if (elderly) 15.sp else 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = rarity.primaryFoil,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                // Warm Greeting & Meaning Plaque
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.White.copy(alpha = 0.08f),
                                    border = BorderStroke(0.75.dp, rarity.primaryFoil.copy(alpha = 0.26f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = card.greetingTitle,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontSize = if (elderly) 16.5.sp else 14.5.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = Color.White,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = card.duaMessage,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontSize = if (elderly) 14.5.sp else 12.5.sp,
                                                lineHeight = if (elderly) 20.sp else 18.sp
                                            ),
                                            color = Color(0xFFE7DFCF),
                                            textAlign = TextAlign.Center,
                                            maxLines = 4,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.weight(0.08f))

                                // Bottom Collector Stamp + Gesture Hint
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "✦ ✦ ✦",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = rarity.primaryFoil
                                    )
                                    Text(
                                        text = if (isPastThrowThreshold) {
                                            "Bırakın, kart kaldırılsın"
                                        } else {
                                            "Herhangi bir yöne kaydırın"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = if (elderly) 12.5.sp else 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = if (isPastThrowThreshold) Color.White else rarity.primaryFoil.copy(alpha = 0.85f)
                                    )
                                    Text(
                                        text = "✦ ✦ ✦",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = rarity.primaryFoil
                                    )
                                }
                            }
                        }
                    }
                }

                // Elderly-friendly large accessible dismiss button below card
                val dismissBtnInteraction = remember { MutableInteractionSource() }
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.34f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .graphicsLayer { alpha = entranceAlpha.value }
                        .vakitPressScale(dismissBtnInteraction, pressedScale = 0.95f)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = dismissBtnInteraction,
                            indication = androidx.compose.material3.ripple(color = Color.White),
                            onClick = { triggerAnimatedDismiss(0f, 1f, 1400f) }
                        )
                        .testTag("special_day_card_dismiss_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_vakit_check),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Gördüm · Kaldır",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = if (elderly) 16.sp else 14.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

private val COLLECTOR_SPARKLE_SEEDS = arrayOf(
    floatArrayOf(0.16f, 0.24f, 0.028f),
    floatArrayOf(0.84f, 0.22f, 0.032f),
    floatArrayOf(0.22f, 0.78f, 0.024f),
    floatArrayOf(0.81f, 0.76f, 0.028f),
    floatArrayOf(0.12f, 0.52f, 0.018f),
    floatArrayOf(0.88f, 0.48f, 0.020f)
)

@Composable
private fun CollectorSacredArtCanvas(
    rarity: CollectorCardRarity,
    phaseProvider: () -> Float,
    modifier: Modifier = Modifier
) {
    val outerCrescent = remember { Path() }
    val innerCrescent = remember { Path() }
    val crescent = remember { Path() }
    val cachedCrescentSize = remember { FloatArray(2) }
    val starPath = remember { Path() }
    val octagramPath = remember { Path() }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val phase = phaseProvider()
        val cx = w * 0.5f
        val cy = h * 0.5f
        val minDim = minOf(w, h)
        val center = Offset(cx, cy)

        // Deep celestial aura
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    rarity.frameAccent.copy(alpha = 0.34f + phase * 0.12f),
                    rarity.deepBgTop.copy(alpha = 0.92f),
                    rarity.deepBgBottom
                ),
                center = center,
                radius = (minDim * 0.88f).coerceAtLeast(1f)
            )
        )

        // Ornamental 8-pointed Seljuk sacred geometric halo (strictly zero Path allocations per frame!)
        val starRadius = minDim * 0.37f
        val rotationAngle = (phase - 0.5f) * 8f
        rotate(degrees = rotationAngle, pivot = center) {
            drawSeljukOctagram(
                path = octagramPath,
                center = center,
                radius = starRadius,
                color = rarity.primaryFoil.copy(alpha = 0.34f),
                strokeWidth = 1.6.dp.toPx()
            )
        }
        rotate(degrees = -rotationAngle + 22.5f, pivot = center) {
            drawSeljukOctagram(
                path = octagramPath,
                center = center,
                radius = starRadius * 0.78f,
                color = rarity.secondaryFoil.copy(alpha = 0.25f),
                strokeWidth = 1.1.dp.toPx()
            )
        }

        // Outer concentric celestial halo rings
        drawCircle(
            color = rarity.primaryFoil.copy(alpha = 0.24f),
            radius = starRadius * 1.12f,
            center = center,
            style = Stroke(width = 1.dp.toPx())
        )

        // Luminous Crescent Moon centerpiece (compute PathOperation.Difference once per size!)
        val moonR = minDim * 0.21f
        val moonCenter = Offset(cx - moonR * 0.12f, cy)
        if (cachedCrescentSize[0] != w || cachedCrescentSize[1] != h) {
            outerCrescent.reset()
            outerCrescent.addOval(Rect(center = moonCenter, radius = moonR))
            innerCrescent.reset()
            innerCrescent.addOval(
                Rect(
                    center = Offset(moonCenter.x + moonR * 0.44f, moonCenter.y - moonR * 0.14f),
                    radius = moonR * 0.84f
                )
            )
            crescent.reset()
            crescent.op(outerCrescent, innerCrescent, PathOperation.Difference)
            cachedCrescentSize[0] = w
            cachedCrescentSize[1] = h
        }
        drawPath(
            path = crescent,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFFFCF0), rarity.primaryFoil, rarity.secondaryFoil),
                start = Offset(moonCenter.x - moonR, moonCenter.y - moonR),
                end = Offset(moonCenter.x + moonR, moonCenter.y + moonR)
            )
        )

        // Four-point sparkling star tucked beside the crescent
        val mainStarCenter = Offset(cx + moonR * 0.56f, cy - moonR * 0.24f)
        val mainStarR = minDim * (0.065f + phase * 0.015f)
        drawFourPointStar(starPath, mainStarCenter, mainStarR, Color(0xFFFFFDF4))

        // Scattered ambient constellation sparkles
        for (idx in COLLECTOR_SPARKLE_SEEDS.indices) {
            val seed = COLLECTOR_SPARKLE_SEEDS[idx]
            val twinkle = if (idx % 2 == 0) 0.55f + phase * 0.45f else 1f - phase * 0.45f
            drawFourPointStar(
                path = starPath,
                center = Offset(w * seed[0], h * seed[1]),
                radius = minDim * seed[2],
                color = rarity.primaryFoil.copy(alpha = twinkle.coerceIn(0.25f, 0.95f))
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSeljukOctagram(
    path: Path,
    center: Offset,
    radius: Float,
    color: Color,
    strokeWidth: Float
) {
    val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    // Two overlapping rotated squares form the classic 8-pointed Anatolian Seljuk star
    for (squareIdx in 0..1) {
        val baseAngle = squareIdx * (PI / 4.0)
        path.reset()
        for (i in 0..3) {
            val angle = baseAngle + i * (PI / 2.0)
            val x = center.x + (cos(angle) * radius).toFloat()
            val y = center.y + (sin(angle) * radius).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(
            path = path,
            color = color,
            style = stroke
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFourPointStar(
    path: Path,
    center: Offset,
    radius: Float,
    color: Color
) {
    path.reset()
    path.moveTo(center.x, center.y - radius)
    path.quadraticTo(center.x, center.y, center.x + radius, center.y)
    path.quadraticTo(center.x, center.y, center.x, center.y + radius)
    path.quadraticTo(center.x, center.y, center.x - radius, center.y)
    path.quadraticTo(center.x, center.y, center.x, center.y - radius)
    path.close()
    drawPath(path = path, color = color)
}
