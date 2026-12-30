package com.example.alarm

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Deterministic presentation strategy for active prayer/chime alerts across every device state:
 *
 * - [NONE]: No sound is playing (silent/vibrate mode, suppressed during a phone/VoIP call, or muted).
 *   Never disrupts the user with a silence screen.
 * - [IN_APP_OVERLAY]: User is actively inside `ezan vakti` (unlocked & foreground).
 *   Shows the ultra-minimal giant in-app "Sustur" overlay immediately without stacking another Activity.
 * - [LOCK_SCREEN_FULL_SCREEN]: Device screen is off or locked, full-screen silence is enabled,
 *   and system full-screen intent is allowed. Launches [PrayerAlertActivity] directly over the lock screen.
 * - [HEADS_UP_BANNER]: User is actively using another app (WhatsApp, YouTube, Maps, etc.),
 *   OR full-screen silence is disabled / not granted on Android 14+.
 *   Posts a non-intrusive high-priority heads-up banner with a clear "Sustur" action and a tap target
 *   that opens [PrayerAlertActivity] if the user taps anywhere on the banner.
 */
enum class AlertPresentationMode {
    NONE,
    IN_APP_OVERLAY,
    LOCK_SCREEN_FULL_SCREEN,
    HEADS_UP_BANNER
}

object AlertPresentationPolicy {

    private val foregroundFlag = AtomicBoolean(false)

    var isAppInForeground: Boolean
        get() = foregroundFlag.get()
        set(value) {
            foregroundFlag.set(value)
        }

    fun resolve(
        playbackStarted: Boolean,
        fullScreenSilenceEnabled: Boolean,
        isAppInForeground: Boolean,
        isDeviceLockedOrScreenOff: Boolean,
        canUseFullScreenIntent: Boolean
    ): AlertPresentationMode {
        if (!playbackStarted) return AlertPresentationMode.NONE

        // If user is currently inside our app while unlocked, show the seamless in-app overlay
        if (isAppInForeground && !isDeviceLockedOrScreenOff) {
            return AlertPresentationMode.IN_APP_OVERLAY
        }

        // If screen is off or locked, wake and show the giant lock-screen silence Activity when permitted
        if (isDeviceLockedOrScreenOff && fullScreenSilenceEnabled && canUseFullScreenIntent) {
            return AlertPresentationMode.LOCK_SCREEN_FULL_SCREEN
        }

        // Otherwise (user actively using another app, or full-screen disabled/not granted),
        // never hijack their screen — show a high-priority heads-up banner whose tap opens the giant screen.
        return AlertPresentationMode.HEADS_UP_BANNER
    }

    fun isDeviceLockedOrScreenOff(context: Context): Boolean {
        val powerManager = context.getSystemService(PowerManager::class.java)
        val isInteractive = runCatching { powerManager?.isInteractive ?: true }.getOrDefault(true)
        if (!isInteractive) return true

        val keyguardManager = context.getSystemService(KeyguardManager::class.java)
        return runCatching { keyguardManager?.isKeyguardLocked ?: false }.getOrDefault(false)
    }

    internal var canUseFullScreenIntentOverride: Boolean? = null

    fun canUseFullScreenIntent(context: Context): Boolean {
        canUseFullScreenIntentOverride?.let { return it }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(NotificationManager::class.java)
            runCatching { nm?.canUseFullScreenIntent() ?: false }.getOrDefault(false)
        } else {
            true
        }
    }

    fun openFullScreenIntentSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(intent); true }.getOrDefault(false)) {
                return
            }
        }
        val fallback = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(fallback) }
    }
}
