package com.example.alarm

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.VakitApplication
import com.example.audio.ActiveEzanPlayback
import com.example.audio.EzanAudioFocusPlayer
import com.example.audio.EzanStopReason
import com.example.model.PrayerType
import com.example.model.ThemeMode
import com.example.model.UserPreferences
import com.example.ui.components.GiantSilenceScreenContent
import com.example.ui.theme.VakitTheme
import com.example.ui.util.AppBrightnessController
import kotlinx.coroutines.delay

/**
 * Dedicated lock-screen / notification-tap full-screen "Sustur" Activity.
 *
 * Designed for zero friction & zero battery waste across every scenario:
 * - Shows cleanly over the lock screen without requiring unlock (setShowWhenLocked + setTurnScreenOn).
 * - Keeps screen awake ONLY while sound is actively playing; drops FLAG_KEEP_SCREEN_ON immediately on stop.
 * - Single tap on the giant "Sustur" button, Volume Up/Down key, Back key, phone flip, or incoming call
 *   immediately silences audio and closes cleanly via finishAndRemoveTask() without stranding in Recents.
 * - If a short chime finishes naturally while the user is away, auto-closes after 1.6s so the screen sleeps.
 */
class PrayerAlertActivity : ComponentActivity() {

    private val intentFallbackPlayback = mutableStateOf<ActiveEzanPlayback?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyLockScreenWindowFlags()
        AppBrightnessController.applyCachedToWindow(this, window, force = true)
        enableEdgeToEdge()
        val fallbackOnCreate = parseFallbackPlayback(intent)
        intentFallbackPlayback.value = fallbackOnCreate

        // If the user taps a lingering notification after playback already ended,
        // open MainActivity instead of stranding them on a silence screen for silence.
        val liveNow = EzanAudioFocusPlayer.activePlayback.value
        val recentlyCompleted = EzanAudioFocusPlayer.wasCompletedNaturallyWithin(2_500L)
        if (liveNow == null && !recentlyCompleted) {
            isActivityResumed = false
            if (fallbackOnCreate != null) {
                if (fallbackOnCreate.notificationId >= 0) {
                    runCatching {
                        NotificationManagerCompat.from(this).cancel(fallbackOnCreate.notificationId)
                    }
                }
                runCatching {
                    val launchMain = Intent(this, com.example.MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    startActivity(launchMain)
                }
            }
            finishSilently()
            return
        }
        isActivityResumed = true

        val app = application as? VakitApplication
        val prefsFlow = app?.container?.preferencesRepository?.preferencesFlow

        setContent {
            val prefs by if (prefsFlow != null) {
                prefsFlow.collectAsStateWithLifecycle(initialValue = UserPreferences())
            } else {
                remember { mutableStateOf(UserPreferences()) }
            }
            val livePlayback by EzanAudioFocusPlayer.activePlayback.collectAsStateWithLifecycle()
            val lastStopReason by EzanAudioFocusPlayer.lastStopReason.collectAsStateWithLifecycle()
            val fallback by intentFallbackPlayback

            var displayedPlayback by remember { mutableStateOf(livePlayback ?: fallback) }
            var hadLiveSession by remember { mutableStateOf(livePlayback != null) }

            if (livePlayback != null) {
                displayedPlayback = livePlayback
                hadLiveSession = true
            } else if (displayedPlayback == null && fallback != null) {
                displayedPlayback = fallback
            }

            val isPlayingNow = livePlayback != null
            val completedNaturally = !isPlayingNow && lastStopReason == EzanStopReason.COMPLETED_NATURALLY

            // Manage FLAG_KEEP_SCREEN_ON strictly while audio is playing + auto-close when finished/silenced
            LaunchedEffect(isPlayingNow, lastStopReason, hadLiveSession) {
                if (isPlayingNow) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    EzanAudioFocusPlayer.isAlertActivityKeepingScreenOn = true
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    EzanAudioFocusPlayer.isAlertActivityKeepingScreenOn = false
                    if (lastStopReason == EzanStopReason.COMPLETED_NATURALLY) {
                        delay(NATURAL_COMPLETE_DISMISS_MS)
                        finishSilently()
                    } else if (hadLiveSession && lastStopReason != null) {
                        finishSilently()
                    } else if (displayedPlayback == null) {
                        finishSilently()
                    }
                }
            }

            val darkTheme = prefs.themeMode.resolveDarkTheme(isSystemInDarkTheme())

            BackHandler {
                silenceAndFinish(EzanStopReason.USER_BUTTON)
            }

            VakitTheme(
                darkTheme = darkTheme,
                elderlyReadingMode = prefs.elderlyReadingMode,
                animationLevel = prefs.animationLevel
            ) {
                val info = displayedPlayback
                if (info != null) {
                    GiantSilenceScreenContent(
                        playback = info,
                        isCompletedNaturally = completedNaturally,
                        onSilence = { silenceAndFinish(EzanStopReason.USER_BUTTON) }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intentFallbackPlayback.value = parseFallbackPlayback(intent)
    }

    override fun onResume() {
        super.onResume()
        val liveNow = EzanAudioFocusPlayer.activePlayback.value
        val recentlyCompleted = EzanAudioFocusPlayer.wasCompletedNaturallyWithin(2_500L)
        if (liveNow == null && !recentlyCompleted) {
            isActivityResumed = false
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            EzanAudioFocusPlayer.isAlertActivityKeepingScreenOn = false
            finishSilently()
        } else {
            isActivityResumed = true
            if (liveNow != null) {
                EzanAudioFocusPlayer.isAlertActivityKeepingScreenOn = true
            }
        }
    }

    override fun onPause() {
        isActivityResumed = false
        EzanAudioFocusPlayer.isAlertActivityKeepingScreenOn = false
        super.onPause()
    }

    override fun onDestroy() {
        isActivityResumed = false
        EzanAudioFocusPlayer.isAlertActivityKeepingScreenOn = false
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            AppBrightnessController.applyCachedToWindow(this, window, force = true)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            val volumeSilenceEnabled = EzanAudioFocusPlayer.activePlayback.value?.silenceOnVolumeKeyEnabled
                ?: intentFallbackPlayback.value?.silenceOnVolumeKeyEnabled
                ?: true
            if (volumeSilenceEnabled) {
                silenceAndFinish(EzanStopReason.VOLUME_KEY)
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun silenceAndFinish(reason: EzanStopReason) {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val notifId = EzanAudioFocusPlayer.activePlayback.value?.notificationId
            ?: intentFallbackPlayback.value?.notificationId
            ?: -1
        EzanAudioFocusPlayer.stop(reason)
        if (notifId >= 0) {
            runCatching { NotificationManagerCompat.from(this).cancel(notifId) }
        }
        finishSilently()
    }

    private fun finishSilently() {
        if (!isFinishing && !isDestroyed) {
            runCatching { finishAndRemoveTask() }.onFailure { finish() }
        }
    }

    private fun applyLockScreenWindowFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        // Always apply legacy window flags as well: Xiaomi MIUI / HyperOS and several OEM
        // PhoneWindowManager forks check FLAG_SHOW_WHEN_LOCKED & FLAG_TURN_SCREEN_ON directly.
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON
        )
    }

    companion object {
        private const val NATURAL_COMPLETE_DISMISS_MS = 1_600L

        @Volatile
        var isActivityResumed: Boolean = false
            private set

        const val EXTRA_PRAYER_KEY = "extra_alert_prayer_key"
        const val EXTRA_TITLE = "extra_alert_title"
        const val EXTRA_SUBTITLE = "extra_alert_subtitle"
        const val EXTRA_TIME_DISPLAY = "extra_alert_time_display"
        const val EXTRA_SOUND_LABEL = "extra_alert_sound_label"
        const val EXTRA_NOTIFICATION_ID = "extra_alert_notification_id"
        const val EXTRA_IS_SAHUR = "extra_alert_is_sahur"
        const val EXTRA_IS_PRE_REMINDER = "extra_alert_is_pre_reminder"
        const val EXTRA_IS_FRIDAY = "extra_alert_is_friday"
        const val EXTRA_IS_TEST = "extra_alert_is_test"
        const val EXTRA_SILENCE_FLIP = "extra_alert_silence_flip"
        const val EXTRA_SILENCE_VOLUME = "extra_alert_silence_volume"
        const val EXTRA_SILENCE_POWER = "extra_alert_silence_power"

        fun buildLaunchIntent(
            context: Context,
            playback: ActiveEzanPlayback
        ): Intent = Intent(context, PrayerAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                Intent.FLAG_ACTIVITY_NO_USER_ACTION
            putExtra(EXTRA_PRAYER_KEY, playback.prayerType.key)
            putExtra(EXTRA_TITLE, playback.title)
            putExtra(EXTRA_SUBTITLE, playback.subtitle)
            putExtra(EXTRA_TIME_DISPLAY, playback.timeDisplay)
            putExtra(EXTRA_SOUND_LABEL, playback.soundLabel)
            putExtra(EXTRA_NOTIFICATION_ID, playback.notificationId)
            putExtra(EXTRA_IS_SAHUR, playback.isSahurAlarm)
            putExtra(EXTRA_IS_PRE_REMINDER, playback.isPreReminder)
            putExtra(EXTRA_IS_FRIDAY, playback.isFridaySpecial)
            putExtra(EXTRA_IS_TEST, playback.isTest)
            putExtra(EXTRA_SILENCE_FLIP, playback.silenceOnFlipEnabled)
            putExtra(EXTRA_SILENCE_VOLUME, playback.silenceOnVolumeKeyEnabled)
            putExtra(EXTRA_SILENCE_POWER, playback.silenceOnPowerKeyEnabled)
        }

        internal fun parseFallbackPlayback(intent: Intent?): ActiveEzanPlayback? {
            if (intent == null) return null
            val title = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: return null
            return ActiveEzanPlayback(
                prayerType = PrayerType.fromKey(intent.getStringExtra(EXTRA_PRAYER_KEY)),
                title = title,
                subtitle = intent.getStringExtra(EXTRA_SUBTITLE).orEmpty(),
                timeDisplay = intent.getStringExtra(EXTRA_TIME_DISPLAY).orEmpty(),
                soundLabel = intent.getStringExtra(EXTRA_SOUND_LABEL).orEmpty(),
                notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1),
                isSahurAlarm = intent.getBooleanExtra(EXTRA_IS_SAHUR, false),
                isPreReminder = intent.getBooleanExtra(EXTRA_IS_PRE_REMINDER, false),
                isFridaySpecial = intent.getBooleanExtra(EXTRA_IS_FRIDAY, false),
                isTest = intent.getBooleanExtra(EXTRA_IS_TEST, false),
                silenceOnFlipEnabled = intent.getBooleanExtra(EXTRA_SILENCE_FLIP, true),
                silenceOnVolumeKeyEnabled = intent.getBooleanExtra(EXTRA_SILENCE_VOLUME, true),
                silenceOnPowerKeyEnabled = intent.getBooleanExtra(EXTRA_SILENCE_POWER, true)
            )
        }
    }
}
