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

    fun triggerAnimatedDismiss(throwDirX: Float, throwDirY: Float) {
        if (isDismissing) return
        isDismissing = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            if (!animLevel.allowsMotion) {
                onDismiss()
                return@launch
            }
            val len = hypot(throwDirX, throwDirY).coerceAtLeast(1f)
            val targetX = offsetX.value + (throwDirX / len) * flingThrowDistancePx
            val targetY = offsetY.value + (throwDirY / len) * flingThrowDistancePx
            launch { offsetX.animateTo(targetX, tween(260, easing = FastOutSlowInEasing)) }
            launch { offsetY.animateTo(targetY, tween(260, easing = FastOutSlowInEasing)) }
            launch { entranceScale.animateTo(0.72f, tween(240, easing = FastOutSlowInEasing)) }
            entranceAlpha.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
            onDismiss()
        }
    }

    // Idle holographic shimmer (modern devices with animations enabled only)
    val idleSheen: Float
    val idleFloat: Float
    if (animLevel.allowsRichMotion && !isLightweight) {
        val infinite = rememberInfiniteTransition(label = "collector_card_holo")
        val sheen by infinite.animateFloat(
            initialValue = -0.4f,
            targetValue = 1.6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "collector_sheen"
        )
        val floatPhase by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "collector_float"
        )
        idleSheen = sheen
        idleFloat = floatPhase
    } else {
        idleSheen = 0.55f
        idleFloat = 0.5f
    }

    val dragDistance = hypot(offsetX.value, offsetY.value)
    val isPastThrowThreshold = dragDistance >= dismissDistancePx
    val dragProgress = (dragDistance / dismissDistancePx).coerceIn(0f, 1.6f)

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
                .background(Color.Black.copy(alpha = 0.78f * entranceAlpha.value))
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
                        color = card.rarity.frameAccent.copy(alpha = 0.20f),
                        border = BorderStroke(1.dp, card.rarity.frameAccent.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = "Önizleme · Herhangi bir yöne fırlatıp deneyin",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = card.rarity.primaryFoil,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }

                // 3D Swipeable Collectible Trading Card
                val rarity = card.rarity
                val cardShape = RoundedCornerShape(28.dp)
                val velocityTracker = remember(card.holiday.cardId) { VelocityTracker() }

                val tiltYDeg = ((offsetX.value / dismissDistancePx) * 16f).coerceIn(-24f, 24f)
                val tiltXDeg = ((-offsetY.value / dismissDistancePx) * 14f).coerceIn(-22f, 22f)
                val spinZDeg = ((offsetX.value / dismissDistancePx) * 11f).coerceIn(-22f, 22f)
                val dynamicScale = (entranceScale.value * (1f - (dragProgress * 0.08f).coerceAtMost(0.18f)))
                    .coerceAtLeast(0.65f)
                val idleBobPx = if (!isDragging && animLevel.allowsRichMotion && !isLightweight) {
                    with(density) { ((idleFloat - 0.5f) * 6.dp.toPx()) }
                } else {
                    0f
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(if (elderly) 0.68f else 0.72f)
                        .graphicsLayer {
                            translationX = offsetX.value
                            translationY = offsetY.value + idleBobPx
                            scaleX = dynamicScale
                            scaleY = dynamicScale
                            rotationZ = spinZDeg
                            if (!isLightweight) {
                                rotationY = tiltYDeg
                                rotationX = tiltXDeg
                                cameraDistance = 14f * density.density
                            }
                            alpha = (entranceAlpha.value * (1f - ((dragProgress - 0.9f).coerceAtLeast(0f) * 0.45f)))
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
                                    scope.launch {
                                        offsetX.snapTo(offsetX.value + dragAmount.x)
                                        offsetY.snapTo(offsetY.value + dragAmount.y)
                                    }
                                },
                                onDragEnd = {
                                    isDragging = false
                                    if (isDismissing) return@detectDragGestures
                                    val velocity = velocityTracker.calculateVelocity()
                                    val speed = hypot(velocity.x, velocity.y)
                                    val dist = hypot(offsetX.value, offsetY.value)
                                    if (dist >= dismissDistancePx || speed >= 580f) {
                                        val dirX = if (speed >= 580f && hypot(velocity.x, velocity.y) > 1f) {
                                            velocity.x
                                        } else {
                                            offsetX.value
                                        }
                                        val dirY = if (speed >= 580f && hypot(velocity.x, velocity.y) > 1f) {
                                            velocity.y
                                        } else {
                                            offsetY.value
                                        }
                                        triggerAnimatedDismiss(
                                            throwDirX = if (hypot(dirX, dirY) < 1f) 1f else dirX,
                                            throwDirY = dirY
                                        )
                                    } else {
                                        // Satisfying rubber-band spring back to center
                                        scope.launch {
                                            if (animLevel.allowsMotion && !isLightweight) {
                                                launch {
                                                    offsetX.animateTo(
                                                        0f,
                                                        spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium)
                                                    )
                                                }
                                                offsetY.animateTo(
                                                    0f,
                                                    spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium)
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
                        border = BorderStroke(
                            width = 3.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    rarity.primaryFoil,
                                    rarity.secondaryFoil,
                                    Color.White.copy(alpha = 0.92f),
                                    rarity.primaryFoil,
                                    rarity.secondaryFoil
                                )
                            )
                        ),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(cardShape)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            rarity.deepBgTop,
                                            rarity.deepBgMid,
                                            rarity.deepBgBottom
                                        )
                                    )
                                )
                                // Dynamic holographic prismatic glare reacting to touch tilt & idle shimmer
                                .drawWithContent {
                                    drawContent()
                                    val w = size.width
                                    val h = size.height
                                    if (w > 1f && h > 1f) {
                                        val foilShift = if (isDragging) {
                                            0.5f + (offsetX.value / (dismissDistancePx * 1.8f))
                                        } else {
                                            idleSheen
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
                                        onClick = { triggerAnimatedDismiss(1f, -0.4f) },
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
                                        phase = idleFloat,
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
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.34f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .clickable { triggerAnimatedDismiss(0f, 1f) }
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

@Composable
private fun CollectorSacredArtCanvas(
    rarity: CollectorCardRarity,
    phase: Float,
    modifier: Modifier = Modifier
) {
    val outerCrescent = remember { Path() }
    val innerCrescent = remember { Path() }
    val crescent = remember { Path() }
    val starPath = remember { Path() }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val cx = w * 0.5f
        val cy = h * 0.5f
        val minDim = minOf(w, h)

        // Deep celestial aura
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    rarity.frameAccent.copy(alpha = 0.34f + phase * 0.12f),
                    rarity.deepBgTop.copy(alpha = 0.92f),
                    rarity.deepBgBottom
                ),
                center = Offset(cx, cy),
                radius = (minDim * 0.88f).coerceAtLeast(1f)
            )
        )

        // Ornamental 8-pointed Seljuk sacred geometric halo
        val starRadius = minDim * 0.37f
        val rotationAngle = (phase - 0.5f) * 8f
        rotate(degrees = rotationAngle, pivot = Offset(cx, cy)) {
            drawSeljukOctagram(
                center = Offset(cx, cy),
                radius = starRadius,
                color = rarity.primaryFoil.copy(alpha = 0.34f),
                strokeWidth = 1.6.dp.toPx()
            )
        }
        rotate(degrees = -rotationAngle + 22.5f, pivot = Offset(cx, cy)) {
            drawSeljukOctagram(
                center = Offset(cx, cy),
                radius = starRadius * 0.78f,
                color = rarity.secondaryFoil.copy(alpha = 0.25f),
                strokeWidth = 1.1.dp.toPx()
            )
        }

        // Outer concentric celestial halo rings
        drawCircle(
            color = rarity.primaryFoil.copy(alpha = 0.24f),
            radius = starRadius * 1.12f,
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx())
        )

        // Luminous Crescent Moon centerpiece
        val moonR = minDim * 0.21f
        val moonCenter = Offset(cx - moonR * 0.12f, cy)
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
        val sparkles = listOf(
            Triple(0.16f, 0.24f, 0.028f),
            Triple(0.84f, 0.22f, 0.032f),
            Triple(0.22f, 0.78f, 0.024f),
            Triple(0.81f, 0.76f, 0.028f),
            Triple(0.12f, 0.52f, 0.018f),
            Triple(0.88f, 0.48f, 0.020f)
        )
        sparkles.forEachIndexed { idx, (fx, fy, fr) ->
            val twinkle = if (idx % 2 == 0) 0.55f + phase * 0.45f else 1f - phase * 0.45f
            drawFourPointStar(
                path = starPath,
                center = Offset(w * fx, h * fy),
                radius = minDim * fr,
                color = rarity.primaryFoil.copy(alpha = twinkle.coerceIn(0.25f, 0.95f))
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSeljukOctagram(
    center: Offset,
    radius: Float,
    color: Color,
    strokeWidth: Float
) {
    // Two overlapping rotated squares form the classic 8-pointed Anatolian Seljuk star
    for (squareIdx in 0..1) {
        val baseAngle = squareIdx * (PI / 4.0)
        val p = Path()
        for (i in 0..3) {
            val angle = baseAngle + i * (PI / 2.0)
            val x = center.x + (cos(angle) * radius).toFloat()
            val y = center.y + (sin(angle) * radius).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        drawPath(
            path = p,
            color = color,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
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
