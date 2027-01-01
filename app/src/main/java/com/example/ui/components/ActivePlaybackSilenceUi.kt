package com.example.ui.components

import android.graphics.drawable.ColorDrawable
import android.view.KeyEvent as AndroidKeyEvent
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.example.R
import com.example.audio.ActiveEzanPlayback
import com.example.audio.EzanAudioFocusPlayer
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.LocalElderlyReadingMode
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.TabularTimeStyle
import com.example.ui.util.AppBrightnessController
import com.example.ui.util.LocalAppBrightnessOverride

/**
 * Seamless in-app full-focus "Sustur" overlay displayed inside a full-screen [Dialog] window
 * whenever a prayer/chime/test alert plays while the user is actively inside the app.
 *
 * Using a dedicated full-screen Dialog window guarantees the silence UI renders ABOVE every
 * open ModalBottomSheet, AlertDialog, Splash overlay, and Onboarding step.
 */
@Composable
fun ActivePlaybackSilenceOverlay(
    activePlayback: ActiveEzanPlayback?,
    onSilence: () -> Unit,
    modifier: Modifier = Modifier
) {
    val playback = activePlayback ?: return
    val animLevel = LocalAnimationLevel.current
    val appBrightness = LocalAppBrightnessOverride.current

    Dialog(
        onDismissRequest = onSilence,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(dialogWindow, appBrightness) {
            dialogWindow?.let { win ->
                win.setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT
                )
                win.setDimAmount(0f)
                win.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                win.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                AppBrightnessController.applyRawToWindow(
                    window = win,
                    targetBrightness = appBrightness,
                    force = true
                )
            }
            onDispose {
                dialogWindow?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }

        val visibleState = remember(animLevel) {
            MutableTransitionState(!animLevel.allowsMotion).apply { targetState = true }
        }

        AnimatedVisibility(
            visibleState = visibleState,
            enter = if (animLevel.allowsRichMotion) {
                fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                    scaleIn(initialScale = 0.96f, animationSpec = tween(260, easing = VakitMotionEase))
            } else if (animLevel.allowsMotion) {
                fadeIn(tween(120))
            } else {
                EnterTransition.None
            },
            exit = ExitTransition.None,
            modifier = modifier
                .fillMaxSize()
                .onPreviewKeyEvent { keyEvent ->
                    val native = keyEvent.nativeKeyEvent
                    if (native.action == AndroidKeyEvent.ACTION_DOWN &&
                        (native.keyCode == AndroidKeyEvent.KEYCODE_VOLUME_DOWN ||
                            native.keyCode == AndroidKeyEvent.KEYCODE_VOLUME_UP) &&
                        EzanAudioFocusPlayer.handleForegroundVolumeKeyPress()
                    ) {
                        true
                    } else {
                        false
                    }
                }
        ) {
            GiantSilenceScreenContent(
                playback = playback,
                isCompletedNaturally = false,
                onSilence = onSilence
            )
        }
    }
}

/**
 * Ultra-minimal, WCAG-AAA high-contrast, elderly-friendly Giant Silence screen.
 * Shared verbatim by [com.example.alarm.PrayerAlertActivity] (lock screen / notification tap)
 * and [ActivePlaybackSilenceOverlay] (in-app foreground playback).
 */
@Composable
fun GiantSilenceScreenContent(
    playback: ActiveEzanPlayback,
    isCompletedNaturally: Boolean,
    onSilence: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val isElderly = LocalElderlyReadingMode.current
    val animLevel = LocalAnimationLevel.current
    val green = vakitSuccessGreen()

    val surfaceBg = if (isDark) VakitBrandColors.GunInk else VakitBrandColors.GunPaper
    val primaryInk = if (isDark) VakitBrandColors.GunPaper else VakitBrandColors.GunInk
    val mutedInk = primaryInk.copy(alpha = 0.62f)

    val buttonContainer = if (isCompletedNaturally) green else primaryInk
    val buttonContent = if (isCompletedNaturally) Color.White else surfaceBg

    val gestureHint = remember(
        playback.silenceOnVolumeKeyEnabled,
        playback.silenceOnPowerKeyEnabled,
        playback.silenceOnFlipEnabled
    ) {
        val methods = buildList {
            if (playback.silenceOnVolumeKeyEnabled) add("Ses tuşu")
            if (playback.silenceOnPowerKeyEnabled) add("güç tuşu")
            if (playback.silenceOnFlipEnabled) add("ters çevirme")
        }
        when (methods.size) {
            0 -> null
            1 -> "${methods[0].replaceFirstChar { it.uppercase() }} de susturur"
            2 -> "${methods[0].replaceFirstChar { it.uppercase() }} veya ${methods[1]} de susturur"
            else -> "${methods[0].replaceFirstChar { it.uppercase() }}, ${methods[1]} veya ${methods[2]} de susturur"
        }
    }

    val iconRes = if (playback.isSahurAlarm) {
        R.drawable.ic_vakit_moon
    } else {
        prayerIconRes(playback.prayerType)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(surfaceBg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp, vertical = 20.dp)
            .testTag("giant_silence_screen")
    ) {
        val isWideLandscape = maxWidth > maxHeight && maxWidth >= 560.dp

        if (isWideLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 880.dp)
                    .align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(36.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    SilencePulseEmblem(
                        iconRes = iconRes,
                        accentColor = green,
                        iconTint = primaryInk,
                        isPlaying = !isCompletedNaturally,
                        allowsRichMotion = animLevel.allowsRichMotion,
                        allowsMotion = animLevel.allowsMotion
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    SilenceHeaderTextBlock(
                        playback = playback,
                        primaryInk = primaryInk,
                        mutedInk = mutedInk,
                        isElderly = isElderly
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    GiantSilenceActionButton(
                        isCompletedNaturally = isCompletedNaturally,
                        containerColor = buttonContainer,
                        contentColor = buttonContent,
                        isElderly = isElderly,
                        onSilence = onSilence
                    )
                    if (!isCompletedNaturally && gestureHint != null) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = gestureHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = primaryInk.copy(alpha = 0.50f),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 460.dp)
                    .align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top subtle brand lockup
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = GunWordmarkFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.4.sp
                    ),
                    color = primaryInk.copy(alpha = 0.45f),
                    modifier = Modifier.padding(top = 6.dp)
                )

                // Center calm prayer info + gentle pulse ring
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SilencePulseEmblem(
                        iconRes = iconRes,
                        accentColor = green,
                        iconTint = primaryInk,
                        isPlaying = !isCompletedNaturally,
                        allowsRichMotion = animLevel.allowsRichMotion,
                        allowsMotion = animLevel.allowsMotion
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    SilenceHeaderTextBlock(
                        playback = playback,
                        primaryInk = primaryInk,
                        mutedInk = mutedInk,
                        isElderly = isElderly
                    )
                }

                // Bottom impossible-to-miss 1-tap giant "Sustur" button
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    GiantSilenceActionButton(
                        isCompletedNaturally = isCompletedNaturally,
                        containerColor = buttonContainer,
                        contentColor = buttonContent,
                        isElderly = isElderly,
                        onSilence = onSilence
                    )
                    if (!isCompletedNaturally && gestureHint != null) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = gestureHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = primaryInk.copy(alpha = 0.50f),
                            textAlign = TextAlign.Center
                        )
                    } else {
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SilencePulseEmblem(
    iconRes: Int,
    accentColor: Color,
    iconTint: Color,
    isPlaying: Boolean,
    allowsRichMotion: Boolean,
    allowsMotion: Boolean
) {
    val ring1Progress: Float
    val ring2Progress: Float
    if (isPlaying && allowsRichMotion) {
        val infinite = rememberInfiniteTransition(label = "silence_pulse")
        val p1 by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "silence_ring_1"
        )
        ring1Progress = p1
        ring2Progress = (p1 + 0.5f) % 1f
    } else {
        ring1Progress = 0.42f
        ring2Progress = -1f
    }

    Box(
        modifier = Modifier.size(136.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (size.minDimension <= 1f) return@Canvas
            val maxRadius = size.minDimension * 0.49f
            val baseRadius = size.minDimension * 0.28f

            if (isPlaying && allowsRichMotion) {
                val r1 = baseRadius + (maxRadius - baseRadius) * ring1Progress
                val a1 = (1f - ring1Progress).coerceIn(0f, 1f) * 0.34f
                drawCircle(
                    color = accentColor.copy(alpha = a1),
                    radius = r1,
                    style = Stroke(width = 2.dp.toPx())
                )
                val r2 = baseRadius + (maxRadius - baseRadius) * ring2Progress
                val a2 = (1f - ring2Progress).coerceIn(0f, 1f) * 0.34f
                drawCircle(
                    color = accentColor.copy(alpha = a2),
                    radius = r2,
                    style = Stroke(width = 2.dp.toPx())
                )
            } else if (isPlaying && allowsMotion) {
                drawCircle(
                    color = accentColor.copy(alpha = 0.22f),
                    radius = baseRadius + (maxRadius - baseRadius) * 0.45f,
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }
        }

        Surface(
            shape = CircleShape,
            color = accentColor.copy(alpha = 0.14f),
            modifier = Modifier.size(76.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = if (isPlaying) accentColor else iconTint.copy(alpha = 0.7f),
                    modifier = Modifier.size(34.dp)
                )
            }
        }
    }
}

@Composable
private fun SilenceHeaderTextBlock(
    playback: ActiveEzanPlayback,
    primaryInk: Color,
    mutedInk: Color,
    isElderly: Boolean
) {
    Text(
        text = playback.title,
        style = MaterialTheme.typography.headlineMedium.copy(
            fontSize = if (isElderly) 32.sp else 28.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp
        ),
        color = primaryInk,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag("giant_silence_title")
    )

    if (playback.timeDisplay.isNotBlank()) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = playback.timeDisplay,
            style = TabularTimeStyle.copy(
                fontSize = if (isElderly) 58.sp else 50.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1.0).sp
            ),
            color = primaryInk,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("giant_silence_time")
        )
    }

    val metaLine = buildString {
        if (playback.subtitle.isNotBlank()) append(playback.subtitle)
        if (playback.soundLabel.isNotBlank()) {
            if (isNotEmpty()) append(" · ")
            append(playback.soundLabel)
        }
    }
    if (metaLine.isNotBlank()) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = metaLine,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = if (isElderly) 17.sp else 15.sp,
                fontWeight = FontWeight.Medium
            ),
            color = mutedInk,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun GiantSilenceActionButton(
    isCompletedNaturally: Boolean,
    containerColor: Color,
    contentColor: Color,
    isElderly: Boolean,
    onSilence: () -> Unit
) {
    val animLevel = LocalAnimationLevel.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && animLevel.allowsRichMotion) 0.965f else 1f,
        animationSpec = if (animLevel.allowsRichMotion) {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
        } else {
            snap()
        },
        label = "giant_silence_btn_scale"
    )

    val labelText = if (isCompletedNaturally) {
        stringResource(R.string.silence_screen_completed)
    } else {
        stringResource(R.string.silence_screen_button)
    }
    val cdText = stringResource(R.string.silence_screen_button_cd)

    Surface(
        shape = RoundedCornerShape(30.dp),
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp)
            .height(if (isElderly) 104.dp else 94.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(30.dp))
            .semantics { contentDescription = cdText }
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                role = Role.Button,
                onClick = onSilence
            )
            .testTag("giant_silence_button")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                painter = painterResource(
                    if (isCompletedNaturally) R.drawable.ic_vakit_check else R.drawable.ic_vakit_bell_off
                ),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(if (isElderly) 32.dp else 28.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = labelText,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = if (isElderly) 28.sp else 24.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.2.sp
                ),
                color = contentColor,
                maxLines = 1
            )
        }
    }
}
