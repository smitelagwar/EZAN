package com.example.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.model.PrayerType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class EzanPlaybackStartResult {
    STARTED,
    SUPPRESSED_FOR_CALL,
    SUPPRESSED_NO_FOCUS,
    SUPPRESSED_RINGER_SILENT,
    FAILED
}

enum class EzanStopReason {
    USER_BUTTON,
    VOLUME_KEY,
    POWER_KEY,
    FLIP_FACE_DOWN,
    PHONE_CALL_OR_FOCUS_LOSS,
    COMPLETED_NATURALLY,
    REPLACED_OR_RESET
}

data class ActiveEzanPlayback(
    val prayerType: PrayerType,
    val title: String,
    val subtitle: String,
    val timeDisplay: String,
    val soundLabel: String,
    val notificationId: Int,
    val isSahurAlarm: Boolean = false,
    val isPreReminder: Boolean = false,
    val isFridaySpecial: Boolean = false,
    val isTest: Boolean = false,
    val silenceOnFlipEnabled: Boolean = true,
    val silenceOnVolumeKeyEnabled: Boolean = true,
    val silenceOnPowerKeyEnabled: Boolean = true,
    val fadeInDurationSeconds: Int = 0,
    val startedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Stateful hysteresis detector for face-down phone flip silencing.
 * - If the phone starts face-up or upright (z > -7.2 m/s²), flipping face-down (z <= -7.5 m/s²)
 *   for 2 consecutive sensor samples immediately triggers silence.
 * - If the phone was ALREADY lying face-down on a table when ezan began (initial z <= -7.2),
 *   it does NOT false-trigger immediately; the user must lift/tilt it (z > -3.5) and flip again.
 */
internal class FlipToSilenceDetector {
    private var hasInitialReading = false
    private var armedForFlip = false
    private var consecutiveFaceDownCount = 0

    fun reset() {
        hasInitialReading = false
        armedForFlip = false
        consecutiveFaceDownCount = 0
    }

    fun onZAxisGravity(z: Float): Boolean {
        if (!hasInitialReading) {
            hasInitialReading = true
            armedForFlip = z > INITIAL_FACE_DOWN_THRESHOLD
            consecutiveFaceDownCount = 0
            return false
        }

        if (!armedForFlip) {
            if (z > REARM_UPRIGHT_THRESHOLD) {
                armedForFlip = true
            }
            return false
        }

        if (z <= FACE_DOWN_TRIGGER_THRESHOLD) {
            consecutiveFaceDownCount += 1
            return consecutiveFaceDownCount >= REQUIRED_CONSECUTIVE_SAMPLES
        } else if (z > FACE_DOWN_RELEASE_THRESHOLD) {
            consecutiveFaceDownCount = 0
        }
        return false
    }

    companion object {
        private const val INITIAL_FACE_DOWN_THRESHOLD = -7.2f
        private const val REARM_UPRIGHT_THRESHOLD = -3.5f
        private const val FACE_DOWN_TRIGGER_THRESHOLD = -7.5f
        private const val FACE_DOWN_RELEASE_THRESHOLD = -6.0f
        private const val REQUIRED_CONSECUTIVE_SAMPLES = 2
    }
}

/**
 * Plays scheduled ezan / notification chimes with full Android AudioFocus management,
 * independent ezan volume scaling (saved & restored cleanly after playback),
 * zero-permission phone/VoIP call detection, flip-face-down silencing, and physical
 * volume-key silencing (Play Policy compliant; requires no READ_PHONE_STATE or Accessibility).
 */
object EzanAudioFocusPlayer {

    private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
    private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
    private const val EXTRA_VOLUME_STREAM_VALUE = "android.media.EXTRA_VOLUME_STREAM_VALUE"
    private const val EXTRA_PREV_VOLUME_STREAM_VALUE = "android.media.EXTRA_PREV_VOLUME_STREAM_VALUE"
    private const val MAX_PLAYBACK_WAKELOCK_MS = 360_000L
    private const val SELF_VOLUME_CHANGE_GRACE_MS = 2_200L
    private const val FLIP_SENSOR_ARM_GRACE_MS = 1_200L
    private const val POWER_KEY_ARM_GRACE_MS = 600L
    const val DEFAULT_CHIME_REPEAT_GAP_MS = 450L
    const val MIN_DURATION_ON_TIME_PRAYER_MS = 15_000L
    const val MIN_DURATION_PRE_REMINDER_MS = 12_000L
    const val MIN_DURATION_SAHUR_ALARM_MS = 25_000L
    const val MIN_DURATION_TEST_PREVIEW_MS = 12_000L
    private const val MAX_CHIME_REPEAT_CYCLES = 20

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate + kotlinx.coroutines.CoroutineExceptionHandler { _, _ -> }
    )
    private val lock = Any()

    private var appContextRef: Context? = null
    private var mediaPlayer: MediaPlayer? = null
    private var playbackWakeLock: PowerManager.WakeLock? = null
    private var audioManagerRef: AudioManager? = null
    private var sensorManagerRef: SensorManager? = null
    private var flipSensorListener: SensorEventListener? = null
    private var volumeChangedReceiver: BroadcastReceiver? = null
    private var powerKeyReceiver: BroadcastReceiver? = null
    private var focusRequest: AudioFocusRequest? = null
    private var modeChangedListener: Any? = null
    private var watchdogJob: Job? = null
    private var fadeInJob: Job? = null
    private var repeatGapJob: Job? = null

    private var activePauseDuringCall: Boolean = true
    private var activeSilenceOnFlip: Boolean = true
    private var activeSilenceOnVolumeKey: Boolean = true
    private var activeSilenceOnPowerKey: Boolean = true
    private var powerKeyMonitorArmedAtElapsedMs: Long = 0L
    private var powerKeyForceArmedForTest: Boolean = false
    private var screenWasInteractiveAtStart: Boolean = true
    @Volatile
    private var suppressScreenOffUntilElapsedMs: Long = 0L
    @Volatile
    var isAlertActivityKeepingScreenOn: Boolean = false
    private var pausedByTransientFocus: Boolean = false
    private var transientResumeFallbackJob: Job? = null
    private var playbackStartedElapsedMs: Long = 0L
    private var activeMinimumDurationMs: Long = 0L
    private var activeRepeatGapMs: Long = DEFAULT_CHIME_REPEAT_GAP_MS
    private var activeFadeInDurationMs: Long = 0L
    private var activeTargetFineGain: Float = 1.0f
    private var completedRepeatCycles: Int = 0
    private var initialStreamVolumes: Map<Int, Int> = emptyMap()
    private var volumeMonitorArmedAtElapsedMs: Long = 0L
    private var volumeBaselineResnapshotted: Boolean = false
    private var expectedOverriddenStreamVolume: Pair<Int, Int>? = null
    private var flipSensorArmedAtElapsedMs: Long = 0L
    private var savedVolumeStreamType: Int? = null
    private var savedStreamVolumeIndex: Int? = null
    private val flipDetector = FlipToSilenceDetector()

    /**
     * Marks a temporary OS screen-wake timeout (e.g. 4s wakeScreenBrieflyIfOff) so its natural
     * expiration ACTION_SCREEN_OFF broadcast is never misread as a deliberate Power Key press.
     */
    fun notifyBriefScreenWake(durationMs: Long) {
        suppressScreenOffUntilElapsedMs = SystemClock.elapsedRealtime() + durationMs + 1_500L
    }

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _activePlayback = MutableStateFlow<ActiveEzanPlayback?>(null)
    val activePlayback: StateFlow<ActiveEzanPlayback?> = _activePlayback.asStateFlow()

    private val _lastStopReason = MutableStateFlow<EzanStopReason?>(null)
    val lastStopReason: StateFlow<EzanStopReason?> = _lastStopReason.asStateFlow()

    @Volatile
    private var lastCompletedNaturallyElapsedMs: Long = 0L

    fun wasCompletedNaturallyWithin(windowMs: Long): Boolean {
        val stamped = lastCompletedNaturallyElapsedMs
        if (stamped <= 0L || _lastStopReason.value != EzanStopReason.COMPLETED_NATURALLY) return false
        return (SystemClock.elapsedRealtime() - stamped) in 0L..windowMs
    }

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                val am = audioManagerRef
                val callActive = am != null && isCallAudioMode(am.mode)
                if (activePauseDuringCall || callActive) {
                    stop(EzanStopReason.PHONE_CALL_OR_FOCUS_LOSS)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                val am = audioManagerRef
                val callActive = am != null && isCallAudioMode(am.mode)
                // Stop immediately on real phone/VoIP calls (or unit tests with null AudioManager).
                // On real devices when no phone call is active (e.g. Maps voice prompt or short alert),
                // pause cleanly and resume on AUDIOFOCUS_GAIN instead of killing the ezan permanently.
                if (am == null || callActive) {
                    if (activePauseDuringCall || callActive) {
                        stop(EzanStopReason.PHONE_CALL_OR_FOCUS_LOSS)
                    }
                } else {
                    synchronized(lock) {
                        val mp = mediaPlayer
                        if (mp != null && _isPlaying.value && !pausedByTransientFocus) {
                            runCatching {
                                if (mp.isPlaying) {
                                    mp.pause()
                                }
                            }
                            pausedByTransientFocus = true
                            _isPlaying.value = false
                            transientResumeFallbackJob?.cancel()
                            transientResumeFallbackJob = scope.launch {
                                delay(12_000L)
                                resumeFromTransientFocus()
                            }
                        }
                    }
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                resumeFromTransientFocus()
            }
            // Ignore AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK (e.g., incoming message notification ping)
            // so a brief system chime never aborts an active prayer alert.
        }
    }

    private fun resumeFromTransientFocus() {
        synchronized(lock) {
            if (!pausedByTransientFocus) return
            pausedByTransientFocus = false
            transientResumeFallbackJob?.cancel()
            transientResumeFallbackJob = null
            val am = audioManagerRef
            if (am != null && activePauseDuringCall && isCallAudioMode(am.mode)) {
                stopLocked(EzanStopReason.PHONE_CALL_OR_FOCUS_LOSS)
                return
            }
            val mp = mediaPlayer
            if (mp != null && _activePlayback.value != null) {
                runCatching {
                    mp.start()
                    _isPlaying.value = true
                }.onFailure {
                    stopLocked(EzanStopReason.COMPLETED_NATURALLY)
                }
            }
        }
    }

    private const val FALLBACK_HARDWARE_VOLUME_STEPS = 7

    /**
     * Queries the device's real Android hardware volume step count for the active alert stream
     * (e.g., 7 steps on Pixel/Xiaomi, 15 steps on Samsung, 10 or 3 steps on other devices).
     */
    fun getHardwareVolumeStepCount(context: Context, useAlarmStream: Boolean): Int {
        val am = context.getSystemService(AudioManager::class.java)
            ?: return FALLBACK_HARDWARE_VOLUME_STEPS
        val stream = if (useAlarmStream) AudioManager.STREAM_ALARM else AudioManager.STREAM_NOTIFICATION
        val maxVol = runCatching { am.getStreamMaxVolume(stream) }.getOrDefault(0)
        return if (maxVol > 0) maxVol else FALLBACK_HARDWARE_VOLUME_STEPS
    }

    /**
     * Converts a user-selected percentage (1..100) to the nearest audible Android hardware stream step (1..maxVolume).
     */
    fun computeTargetStreamVolumeIndex(maxVolume: Int, volumePercent: Int): Int {
        if (maxVolume <= 0) return 0
        val clampedPct = volumePercent.coerceIn(1, 100)
        return ((clampedPct / 100.0) * maxVolume).roundToInt().coerceIn(1, maxVolume)
    }

    /**
     * Maps a stored percentage (1..100) to the device's discrete audible hardware step (1..maxSteps).
     */
    fun percentToHardwareStep(volumePercent: Int, maxSteps: Int): Int {
        val safeMax = maxSteps.coerceAtLeast(1)
        return computeTargetStreamVolumeIndex(safeMax, volumePercent)
    }

    /**
     * Maps a discrete audible hardware step (1..maxSteps) cleanly back to a portable percentage (1..100)
     * with exact 1-to-1 round-trip fidelity for every hardware step count.
     */
    fun hardwareStepToPercent(step: Int, maxSteps: Int): Int {
        val safeMax = maxSteps.coerceAtLeast(1)
        val clampedStep = step.coerceIn(1, safeMax)
        return ((clampedStep.toDouble() / safeMax.toDouble()) * 100.0).roundToInt().coerceIn(1, 100)
    }

    /**
     * Computes a smooth perceptual (ease-in) MediaPlayer gain for gradual ezan fade-in.
     * Starts softly at 10% of [targetGain] so the user isn't startled (especially at İmsak/Sabah)
     * and smoothly rises to 100% of [targetGain] over [totalDurationMs].
     */
    fun computeFadeInGain(
        elapsedMs: Long,
        totalDurationMs: Long,
        targetGain: Float = 1.0f
    ): Float {
        val safeTarget = targetGain.coerceIn(0.05f, 1.0f)
        if (totalDurationMs <= 0L) return safeTarget
        val progress = (elapsedMs.coerceAtLeast(0L).toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
        // Smooth perceptual curve: gentle start (0.10x) -> quadratic/smooth ramp -> 1.0x
        val curved = progress * progress * (2f - progress) // blend of quadratic & smoothstep
        val factor = 0.10f + 0.90f * curved
        return (safeTarget * factor).coerceIn(0.02f, safeTarget)
    }

    /**
     * Determines the ideal minimum audible duration for an alert so short notification chimes
     * (2–4 s) repeat smoothly with a natural breathing gap instead of stopping before the user can
     * hear or silence them, while longer full ezan recordings simply play through once naturally.
     */
    fun resolveMinimumAlarmDurationMs(
        isPreReminder: Boolean = false,
        isFridaySpecial: Boolean = false,
        isSahurAlarm: Boolean = false,
        isTest: Boolean = false
    ): Long = when {
        isSahurAlarm -> MIN_DURATION_SAHUR_ALARM_MS
        isTest -> MIN_DURATION_TEST_PREVIEW_MS
        isPreReminder || isFridaySpecial -> MIN_DURATION_PRE_REMINDER_MS
        else -> MIN_DURATION_ON_TIME_PRAYER_MS
    }

    /**
     * Returns true when a completed audio cycle has not yet satisfied the alert's minimum ring
     * duration and should smoothly repeat after a gentle breathing pause.
     */
    fun shouldRepeatAfterCompletion(
        elapsedMs: Long,
        minimumDurationMs: Long,
        completedCycles: Int = 0
    ): Boolean {
        if (minimumDurationMs <= 0L) return false
        if (completedCycles >= MAX_CHIME_REPEAT_CYCLES) return false
        return elapsedMs.coerceAtLeast(0L) < minimumDurationMs
    }

    /**
     * Returns true if the device is currently ringing or in a cellular/VoIP phone call.
     * Uses AudioManager.mode (zero dangerous permissions required; works across API 24-37+).
     */
    fun isCallInProgress(context: Context): Boolean {
        val am = context.getSystemService(AudioManager::class.java) ?: return false
        return isCallAudioMode(am.mode)
    }

    fun isCallAudioMode(audioMode: Int): Boolean {
        if (audioMode == AudioManager.MODE_RINGTONE ||
            audioMode == AudioManager.MODE_IN_CALL ||
            audioMode == AudioManager.MODE_IN_COMMUNICATION
        ) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            audioMode == AudioManager.MODE_CALL_SCREENING
        ) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            audioMode == AudioManager.MODE_CALL_REDIRECT
        ) {
            return true
        }
        return false
    }

    fun play(
        context: Context,
        soundUri: Uri,
        useAlarmStream: Boolean,
        pauseDuringCall: Boolean = true,
        silenceOnFlip: Boolean = true,
        silenceOnVolumeKey: Boolean = true,
        silenceOnPowerKey: Boolean = true,
        volumePercent: Int = 85,
        playbackInfo: ActiveEzanPlayback? = null,
        bypassRingerSilent: Boolean = false,
        fadeInDurationSeconds: Int = 0,
        minimumDurationMs: Long = 0L,
        repeatGapMs: Long = DEFAULT_CHIME_REPEAT_GAP_MS
    ): EzanPlaybackStartResult {
        val appContext = context.applicationContext
        val am = appContext.getSystemService(AudioManager::class.java)
            ?: return EzanPlaybackStartResult.FAILED

        if (pauseDuringCall && isCallAudioMode(am.mode)) {
            stop(EzanStopReason.PHONE_CALL_OR_FOCUS_LOSS)
            return EzanPlaybackStartResult.SUPPRESSED_FOR_CALL
        }

        // If the phone is on Silent or Vibrate and the user has NOT enabled Alarm Stream override
        // (and this is not an explicit user-tapped UI preview), do not play audio or wake lock screen.
        val allowOverSilentRinger = useAlarmStream || bypassRingerSilent
        if (!allowOverSilentRinger && am.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
            return EzanPlaybackStartResult.SUPPRESSED_RINGER_SILENT
        }

        synchronized(lock) {
            stopLocked(EzanStopReason.REPLACED_OR_RESET)

            var effectiveStream = if (allowOverSilentRinger) {
                AudioManager.STREAM_ALARM
            } else {
                AudioManager.STREAM_NOTIFICATION
            }
            var attrs = AudioAttributes.Builder()
                .setUsage(
                    if (allowOverSilentRinger) AudioAttributes.USAGE_ALARM
                    else AudioAttributes.USAGE_NOTIFICATION
                )
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            appContextRef = appContext
            audioManagerRef = am
            activePauseDuringCall = pauseDuringCall
            activeSilenceOnFlip = silenceOnFlip
            activeSilenceOnVolumeKey = silenceOnVolumeKey
            activeSilenceOnPowerKey = silenceOnPowerKey
            screenWasInteractiveAtStart = runCatching {
                appContext.getSystemService(PowerManager::class.java)?.isInteractive ?: true
            }.getOrDefault(true)

            val clampedPercent = volumePercent.coerceIn(1, 100)
            var playerFineGain = applyIndependentEzanVolumeLocked(
                am = am,
                streamType = effectiveStream,
                volumePercent = clampedPercent,
                bypassRingerSilent = allowOverSilentRinger
            )
            // If DND blocked setStreamVolume on STREAM_NOTIFICATION while hardware volume is 0,
            // fall back to STREAM_ALARM so the ezan is not silently lost.
            if (effectiveStream == AudioManager.STREAM_NOTIFICATION &&
                runCatching { am.getStreamVolume(effectiveStream) }.getOrDefault(1) == 0
            ) {
                effectiveStream = AudioManager.STREAM_ALARM
                attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                playerFineGain = applyIndependentEzanVolumeLocked(
                    am = am,
                    streamType = effectiveStream,
                    volumePercent = clampedPercent,
                    bypassRingerSilent = true
                )
            }

            // Request transient audio focus as a best-effort pause hint to music/video apps.
            // NEVER treat a denied/delayed focus request from a background BroadcastReceiver
            // (common on Android 12+ / MIUI / HyperOS) as an active phone call — real call state
            // is strictly determined by isCallAudioMode(am.mode).
            runCatching { requestTransientFocusLocked(am, attrs, effectiveStream == AudioManager.STREAM_ALARM) }
            val safeFadeInSec = fadeInDurationSeconds.coerceIn(0, 20)
            val fadeInDurationMs = safeFadeInSec * 1_000L
            val initialGain = if (fadeInDurationMs > 0L) {
                computeFadeInGain(0L, fadeInDurationMs, playerFineGain)
            } else {
                playerFineGain
            }
            val safeMinimumDurationMs = minimumDurationMs.coerceIn(0L, MAX_PLAYBACK_WAKELOCK_MS)
            val safeRepeatGapMs = repeatGapMs.coerceIn(150L, 2_000L)

            var pendingPlayer: MediaPlayer? = null
            val started = runCatching {
                val startedAtElapsed = SystemClock.elapsedRealtime()
                val player = MediaPlayer()
                pendingPlayer = player
                player.apply {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                        @Suppress("DEPRECATION")
                        setAudioStreamType(effectiveStream)
                    }
                    setAudioAttributes(attrs)
                    setDataSource(appContext, soundUri)
                    setVolume(initialGain, initialGain)
                    setOnCompletionListener { completed ->
                        handlePlayerCompletion(completed)
                    }
                    setOnErrorListener { mp, _, _ ->
                        synchronized(lock) {
                            if (mediaPlayer === mp) {
                                stopLocked(EzanStopReason.COMPLETED_NATURALLY)
                            } else {
                                runCatching { mp.release() }
                            }
                        }
                        true
                    }
                    prepare()
                    start()
                }
                mediaPlayer = player
                pendingPlayer = null
                playbackStartedElapsedMs = startedAtElapsed
                activeMinimumDurationMs = safeMinimumDurationMs
                activeRepeatGapMs = safeRepeatGapMs
                activeFadeInDurationMs = fadeInDurationMs
                activeTargetFineGain = playerFineGain
                completedRepeatCycles = 0
                lastCompletedNaturallyElapsedMs = 0L
                _lastStopReason.value = null
                _activePlayback.value = playbackInfo?.copy(fadeInDurationSeconds = safeFadeInSec)
                _isPlaying.value = true
                acquirePlaybackWakeLockLocked(appContext)

                if (fadeInDurationMs > 0L) {
                    startFadeInRampLocked(
                        targetPlayer = player,
                        startedAtElapsedMs = startedAtElapsed,
                        totalDurationMs = fadeInDurationMs,
                        targetGain = playerFineGain
                    )
                }

                if (silenceOnFlip) {
                    registerFlipToSilenceSensorLocked(appContext)
                }
                if (silenceOnVolumeKey) {
                    registerVolumeKeyMonitorLocked(appContext, am, effectiveStream)
                }
                if (silenceOnPowerKey) {
                    registerPowerKeyMonitorLocked(appContext)
                }
                registerActiveWatchdogLocked(
                    context = appContext,
                    am = am,
                    watchCalls = pauseDuringCall,
                    watchVolumeKeys = silenceOnVolumeKey
                )
                true
            }.getOrDefault(false)

            if (!started) {
                pendingPlayer?.let { leaked ->
                    runCatching { if (leaked.isPlaying) leaked.stop() }
                    runCatching { leaked.release() }
                }
                stopLocked(EzanStopReason.REPLACED_OR_RESET)
                return EzanPlaybackStartResult.FAILED
            }
            return EzanPlaybackStartResult.STARTED
        }
    }

    private fun handlePlayerCompletion(completedPlayer: MediaPlayer) {
        synchronized(lock) {
            if (mediaPlayer !== completedPlayer || !_isPlaying.value) return
            val elapsedMs = (SystemClock.elapsedRealtime() - playbackStartedElapsedMs).coerceAtLeast(0L)
            if (!shouldRepeatAfterCompletion(elapsedMs, activeMinimumDurationMs, completedRepeatCycles)) {
                stopLocked(EzanStopReason.COMPLETED_NATURALLY)
                return
            }
            completedRepeatCycles += 1
            val gapMs = activeRepeatGapMs
            repeatGapJob?.cancel()
            repeatGapJob = scope.launch {
                delay(gapMs)
                synchronized(lock) {
                    if (!isActive || !_isPlaying.value || mediaPlayer !== completedPlayer) return@launch
                    val nowElapsed = (SystemClock.elapsedRealtime() - playbackStartedElapsedMs).coerceAtLeast(0L)
                    val currentGain = if (activeFadeInDurationMs > 0L) {
                        computeFadeInGain(nowElapsed, activeFadeInDurationMs, activeTargetFineGain)
                    } else {
                        activeTargetFineGain
                    }
                    val restarted = runCatching {
                        completedPlayer.seekTo(0)
                        completedPlayer.setVolume(currentGain, currentGain)
                        completedPlayer.start()
                        true
                    }.getOrDefault(false)
                    if (!restarted) {
                        stopLocked(EzanStopReason.COMPLETED_NATURALLY)
                    }
                }
            }
        }
    }

    private fun startFadeInRampLocked(
        targetPlayer: MediaPlayer,
        startedAtElapsedMs: Long,
        totalDurationMs: Long,
        targetGain: Float
    ) {
        fadeInJob?.cancel()
        fadeInJob = scope.launch {
            while (isActive && _isPlaying.value) {
                val elapsed = (SystemClock.elapsedRealtime() - startedAtElapsedMs).coerceAtLeast(0L)
                val gain = computeFadeInGain(elapsed, totalDurationMs, targetGain)
                val stillActive = synchronized(lock) {
                    val activePlayer = mediaPlayer
                    if (activePlayer === targetPlayer && _isPlaying.value) {
                        runCatching { activePlayer.setVolume(gain, gain) }
                        true
                    } else {
                        false
                    }
                }
                if (!stillActive || elapsed >= totalDurationMs) break
                delay(80L)
            }
        }
    }

    /**
     * Called from foreground Activity.onKeyDown when Volume Down/Up is pressed.
     * Immediately silences active ezan playback if volume-key silencing is enabled.
     * Returns true if ezan was actively playing and silenced (key event should be consumed).
     */
    fun handleForegroundVolumeKeyPress(): Boolean {
        synchronized(lock) {
            if (_isPlaying.value && activeSilenceOnVolumeKey) {
                stopLocked(EzanStopReason.VOLUME_KEY)
                return true
            }
            return false
        }
    }

    fun stop(reason: EzanStopReason = EzanStopReason.USER_BUTTON) {
        synchronized(lock) {
            stopLocked(reason)
        }
    }

    /**
     * Exposed for deterministic JVM / Robolectric unit tests verifying AudioFocus loss stops playback.
     */
    internal fun onAudioFocusChangeForTest(focusChange: Int) {
        focusChangeListener.onAudioFocusChange(focusChange)
    }

    /**
     * Exposed for deterministic JVM / Robolectric unit tests verifying flip-to-silence & volume-key silence.
     */
    internal fun simulatePlaybackForTest(
        silenceOnFlip: Boolean = true,
        silenceOnVolumeKey: Boolean = true,
        silenceOnPowerKey: Boolean = true,
        playbackInfo: ActiveEzanPlayback? = null,
        context: Context? = null
    ) {
        synchronized(lock) {
            stopLocked(EzanStopReason.REPLACED_OR_RESET)
            if (context != null) appContextRef = context.applicationContext
            activeSilenceOnFlip = silenceOnFlip
            activeSilenceOnVolumeKey = silenceOnVolumeKey
            activeSilenceOnPowerKey = silenceOnPowerKey
            flipDetector.reset()
            lastCompletedNaturallyElapsedMs = 0L
            _lastStopReason.value = null
            _activePlayback.value = playbackInfo
            _isPlaying.value = true
            if (silenceOnPowerKey && context != null) {
                registerPowerKeyMonitorLocked(context.applicationContext, armImmediately = true)
            }
        }
    }

    internal fun onFlipSensorReadingForTest(zMetersPerSec2: Float) {
        synchronized(lock) {
            if (_isPlaying.value && activeSilenceOnFlip && flipDetector.onZAxisGravity(zMetersPerSec2)) {
                stopLocked(EzanStopReason.FLIP_FACE_DOWN)
            }
        }
    }

    internal fun onVolumeKeyChangedForTest() {
        synchronized(lock) {
            if (_isPlaying.value && activeSilenceOnVolumeKey) {
                stopLocked(EzanStopReason.VOLUME_KEY)
            }
        }
    }

    internal fun onPowerKeyPressedForTest() {
        synchronized(lock) {
            if (_isPlaying.value && activeSilenceOnPowerKey) {
                stopLocked(EzanStopReason.POWER_KEY)
            }
        }
    }

    private fun registerFlipToSilenceSensorLocked(context: Context) {
        flipDetector.reset()
        flipSensorArmedAtElapsedMs = SystemClock.elapsedRealtime() + FLIP_SENSOR_ARM_GRACE_MS
        val sm = context.getSystemService(SensorManager::class.java) ?: return
        val sensor = sm.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            ?: return

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.values.size < 3) return
                // Ignore initial vibration-motor burst right as alarm starts so phone vibration
                // on a desk cannot false-trigger flip-to-silence before the user touches the device.
                if (SystemClock.elapsedRealtime() < flipSensorArmedAtElapsedMs) return
                val z = event.values[2]
                if (flipDetector.onZAxisGravity(z)) {
                    stop(EzanStopReason.FLIP_FACE_DOWN)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        val registered = runCatching {
            sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        }.getOrDefault(false)
        if (registered) {
            sensorManagerRef = sm
            flipSensorListener = listener
        }
    }

    private fun unregisterFlipToSilenceSensorLocked() {
        val sm = sensorManagerRef
        val listener = flipSensorListener
        if (sm != null && listener != null) {
            runCatching { sm.unregisterListener(listener) }
        }
        flipSensorListener = null
        sensorManagerRef = null
        flipSensorArmedAtElapsedMs = 0L
        flipDetector.reset()
    }

    private fun registerVolumeKeyMonitorLocked(
        context: Context,
        am: AudioManager,
        activeStreamType: Int
    ) {
        // When playing on STREAM_ALARM, watch ONLY STREAM_ALARM so DND/auto-silent/profile
        // transitions on STREAM_RING never falsely trigger VOLUME_KEY and kill the ezan.
        val watchedStreams = if (activeStreamType == AudioManager.STREAM_ALARM) {
            linkedSetOf(AudioManager.STREAM_ALARM)
        } else if (am.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
            linkedSetOf(activeStreamType, AudioManager.STREAM_RING)
        } else {
            linkedSetOf(activeStreamType)
        }
        val expectedOverride = expectedOverriddenStreamVolume
        initialStreamVolumes = watchedStreams.associateWith { stream ->
            if (expectedOverride != null && expectedOverride.first == stream) {
                expectedOverride.second
            } else {
                runCatching { am.getStreamVolume(stream) }.getOrDefault(-1)
            }
        }
        volumeBaselineResnapshotted = false
        volumeMonitorArmedAtElapsedMs = SystemClock.elapsedRealtime() + SELF_VOLUME_CHANGE_GRACE_MS

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != ACTION_VOLUME_CHANGED) return
                if (SystemClock.elapsedRealtime() < volumeMonitorArmedAtElapsedMs) return
                val changedStream = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1)
                if (changedStream != -1 && changedStream !in initialStreamVolumes) return
                val newVal = intent.getIntExtra(EXTRA_VOLUME_STREAM_VALUE, -1)
                val prevVal = intent.getIntExtra(EXTRA_PREV_VOLUME_STREAM_VALUE, -1)
                val baseline = initialStreamVolumes[changedStream]
                // Ignore sticky/stale/unchanged broadcasts (e.g., delayed echo of our own setStreamVolume)
                val trulyChanged = when {
                    newVal >= 0 && prevVal >= 0 -> newVal != prevVal && (baseline == null || newVal != baseline)
                    else -> hasAnyWatchedVolumeChanged(am)
                }
                if (trulyChanged && _isPlaying.value && activeSilenceOnVolumeKey) {
                    stop(EzanStopReason.VOLUME_KEY)
                }
            }
        }
        runCatching {
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(ACTION_VOLUME_CHANGED),
                ContextCompat.RECEIVER_EXPORTED
            )
            volumeChangedReceiver = receiver
        }
    }

    private fun unregisterVolumeKeyMonitorLocked() {
        val receiver = volumeChangedReceiver
        val ctx = appContextRef
        if (receiver != null && ctx != null) {
            runCatching { ctx.unregisterReceiver(receiver) }
        }
        volumeChangedReceiver = null
        initialStreamVolumes = emptyMap()
        volumeBaselineResnapshotted = false
        expectedOverriddenStreamVolume = null
        volumeMonitorArmedAtElapsedMs = 0L
    }

    private fun registerPowerKeyMonitorLocked(context: Context, armImmediately: Boolean = false) {
        unregisterPowerKeyMonitorLocked()
        powerKeyForceArmedForTest = armImmediately
        powerKeyMonitorArmedAtElapsedMs = if (armImmediately) {
            0L
        } else {
            SystemClock.elapsedRealtime() + POWER_KEY_ARM_GRACE_MS
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != Intent.ACTION_SCREEN_OFF) return
                val nowElapsed = SystemClock.elapsedRealtime()
                if (nowElapsed < powerKeyMonitorArmedAtElapsedMs) return
                // Only treat ACTION_SCREEN_OFF as a deliberate Power Key silence when our alarm
                // Activity or app is actively holding the screen on; otherwise normal OS display
                // timeout (15-30s) in another app would falsely kill the ezan & delete its notification.
                if (!powerKeyForceArmedForTest) {
                    if (nowElapsed < suppressScreenOffUntilElapsedMs) return
                    if (!isAlertActivityKeepingScreenOn && !com.example.alarm.AlertPresentationPolicy.isAppInForeground) {
                        return
                    }
                }
                if (_isPlaying.value && activeSilenceOnPowerKey) {
                    stop(EzanStopReason.POWER_KEY)
                }
            }
        }
        runCatching {
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_EXPORTED
            )
            powerKeyReceiver = receiver
        }
    }

    private fun unregisterPowerKeyMonitorLocked() {
        val receiver = powerKeyReceiver
        val ctx = appContextRef
        if (receiver != null && ctx != null) {
            runCatching { ctx.unregisterReceiver(receiver) }
        }
        powerKeyReceiver = null
        powerKeyMonitorArmedAtElapsedMs = 0L
        powerKeyForceArmedForTest = false
    }

    private fun hasAnyWatchedVolumeChanged(am: AudioManager): Boolean {
        if (initialStreamVolumes.isEmpty()) return false
        if (SystemClock.elapsedRealtime() < volumeMonitorArmedAtElapsedMs) return false
        return initialStreamVolumes.any { (stream, initialVol) ->
            initialVol >= 0 && runCatching { am.getStreamVolume(stream) }.getOrDefault(initialVol) != initialVol
        }
    }

    private fun applyIndependentEzanVolumeLocked(
        am: AudioManager,
        streamType: Int,
        volumePercent: Int,
        bypassRingerSilent: Boolean
    ): Float {
        // Respect silent/vibrate ringer mode unless the user enabled Alarm Stream override
        if (!bypassRingerSilent && am.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
            return (volumePercent / 100f).coerceIn(0.08f, 1.0f)
        }
        val maxVol = runCatching { am.getStreamMaxVolume(streamType) }.getOrDefault(0)
        if (maxVol <= 0) return (volumePercent / 100f).coerceIn(0.08f, 1.0f)

        val currentVol = runCatching { am.getStreamVolume(streamType) }.getOrDefault(-1)
        val targetIndex = computeTargetStreamVolumeIndex(maxVol, volumePercent)
        val applied = runCatching {
            if (currentVol >= 0 && currentVol != targetIndex) {
                savedVolumeStreamType = streamType
                savedStreamVolumeIndex = currentVol
                appContextRef?.let { ctx ->
                    SystemAudioVolumeGuard.recordBeforeOverride(ctx, streamType, currentVol)
                }
                am.setStreamVolume(streamType, targetIndex, 0)
                expectedOverriddenStreamVolume = streamType to targetIndex
            } else {
                expectedOverriddenStreamVolume = null
            }
            true
        }.getOrDefault(false)

        if (!applied) {
            expectedOverriddenStreamVolume = null
            appContextRef?.let { SystemAudioVolumeGuard.clearAfterRestore(it) }
            return (targetIndex.toFloat() / maxVol.toFloat()).coerceIn(0.08f, 1.0f)
        }
        // Hardware stream is already at the exact discrete device step — keep MediaPlayer gain pure
        return 1.0f
    }

    private fun restoreIndependentEzanVolumeLocked() {
        val am = audioManagerRef
        val stream = savedVolumeStreamType
        val prevVol = savedStreamVolumeIndex
        val ctx = appContextRef
        savedVolumeStreamType = null
        savedStreamVolumeIndex = null
        if (am != null && stream != null && prevVol != null) {
            runCatching { am.setStreamVolume(stream, prevVol, 0) }
        }
        if (ctx != null) {
            SystemAudioVolumeGuard.clearAfterRestore(ctx)
        }
    }

    private fun requestTransientFocusLocked(
        am: AudioManager,
        attrs: AudioAttributes,
        useAlarmStream: Boolean
    ): Boolean {
        val focusGain = if (useAlarmStream) {
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
        } else {
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(focusGain)
                .setAudioAttributes(attrs)
                .setWillPauseWhenDucked(!useAlarmStream)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
            focusRequest = req
            am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            val stream = if (useAlarmStream) AudioManager.STREAM_ALARM else AudioManager.STREAM_NOTIFICATION
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                focusChangeListener,
                stream,
                focusGain
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abandonFocusLocked() {
        val am = audioManagerRef ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(focusChangeListener)
            }
        }
        focusRequest = null
    }

    private fun registerActiveWatchdogLocked(
        context: Context,
        am: AudioManager,
        watchCalls: Boolean,
        watchVolumeKeys: Boolean
    ) {
        if (watchCalls && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val listener = AudioManager.OnModeChangedListener { mode ->
                if (isCallAudioMode(mode)) {
                    stop(EzanStopReason.PHONE_CALL_OR_FOCUS_LOSS)
                }
            }
            runCatching {
                am.addOnModeChangedListener(context.mainExecutor, listener)
                modeChangedListener = listener
            }
        }
        if (!watchCalls && !watchVolumeKeys) return

        // Lightweight watchdog ONLY while ezan audio is actively playing (0% standby battery impact)
        watchdogJob?.cancel()
        watchdogJob = scope.launch {
            while (isActive && _isPlaying.value) {
                val audioMode = runCatching { am.mode }.getOrDefault(AudioManager.MODE_NORMAL)
                if (watchCalls && isCallAudioMode(audioMode)) {
                    stop(EzanStopReason.PHONE_CALL_OR_FOCUS_LOSS)
                    break
                }
                if (watchVolumeKeys && SystemClock.elapsedRealtime() >= volumeMonitorArmedAtElapsedMs) {
                    // Re-snapshot settled AudioFlinger stream levels once after the grace window so
                    // asynchronous HyperOS setStreamVolume commits never false-trigger VOLUME_KEY.
                    if (!volumeBaselineResnapshotted && initialStreamVolumes.isNotEmpty()) {
                        initialStreamVolumes = initialStreamVolumes.keys.associateWith { stream ->
                            runCatching { am.getStreamVolume(stream) }.getOrDefault(-1)
                        }
                        volumeBaselineResnapshotted = true
                    } else if (runCatching { hasAnyWatchedVolumeChanged(am) }.getOrDefault(false)) {
                        stop(EzanStopReason.VOLUME_KEY)
                        break
                    }
                }
                delay(220L)
            }
        }
    }

    private fun unregisterActiveWatchdogLocked() {
        watchdogJob?.cancel()
        watchdogJob = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val listener = modeChangedListener as? AudioManager.OnModeChangedListener
            if (listener != null) {
                runCatching { audioManagerRef?.removeOnModeChangedListener(listener) }
            }
        }
        modeChangedListener = null
    }

    private fun acquirePlaybackWakeLockLocked(context: Context) {
        releasePlaybackWakeLockLocked()
        runCatching {
            val pm = context.getSystemService(PowerManager::class.java) ?: return
            val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "vakit:ezan_playback").apply {
                setReferenceCounted(false)
                acquire(MAX_PLAYBACK_WAKELOCK_MS)
            }
            playbackWakeLock = wl
        }
    }

    private fun releasePlaybackWakeLockLocked() {
        runCatching {
            playbackWakeLock?.let { wl ->
                if (wl.isHeld) wl.release()
            }
        }
        playbackWakeLock = null
    }

    private fun stopLocked(reason: EzanStopReason) {
        val previousPlayback = _activePlayback.value
        val ctx = appContextRef
        val wasPlaying = _isPlaying.value || previousPlayback != null

        fadeInJob?.cancel()
        fadeInJob = null
        repeatGapJob?.cancel()
        repeatGapJob = null
        transientResumeFallbackJob?.cancel()
        transientResumeFallbackJob = null
        pausedByTransientFocus = false
        playbackStartedElapsedMs = 0L
        activeMinimumDurationMs = 0L
        activeFadeInDurationMs = 0L
        activeTargetFineGain = 1.0f
        completedRepeatCycles = 0
        unregisterActiveWatchdogLocked()
        unregisterFlipToSilenceSensorLocked()
        unregisterVolumeKeyMonitorLocked()
        unregisterPowerKeyMonitorLocked()
        val existingPlayer = mediaPlayer
        mediaPlayer = null
        if (existingPlayer != null) {
            runCatching {
                if (existingPlayer.isPlaying) {
                    existingPlayer.stop()
                }
            }
            runCatching { existingPlayer.release() }
        }
        restoreIndependentEzanVolumeLocked()
        releasePlaybackWakeLockLocked()
        abandonFocusLocked()

        // Cancel the active ringing notification immediately when explicitly silenced by the user
        // (Sustur button, Volume key, Power key, or Flip face-down) so no stale action remains in the shade.
        // When COMPLETED_NATURALLY or PHONE_CALL_OR_FOCUS_LOSS, preserve the silent notification
        // so the user still sees that the prayer entered when they pick up their phone.
        if (ctx != null) {
            com.example.alarm.EzanPlaybackService.onPlaybackStopped(ctx, reason)
            if (previousPlayback != null && previousPlayback.notificationId >= 0) {
                val shouldCancelNotification = reason == EzanStopReason.USER_BUTTON ||
                    reason == EzanStopReason.VOLUME_KEY ||
                    reason == EzanStopReason.POWER_KEY ||
                    reason == EzanStopReason.FLIP_FACE_DOWN
                if (shouldCancelNotification) {
                    runCatching {
                        NotificationManagerCompat.from(ctx).cancel(previousPlayback.notificationId)
                    }
                }
            }
        }

        audioManagerRef = null
        appContextRef = null
        // Emit stop reason FIRST, then isPlaying=false, and activePlayback=null LAST so
        // Dispatchers.Main.immediate collectors (EzanPlaybackService) always observe the final
        // stop reason & stopped state atomically without missing the stop event.
        if (wasPlaying) {
            lastCompletedNaturallyElapsedMs = if (reason == EzanStopReason.COMPLETED_NATURALLY) {
                SystemClock.elapsedRealtime()
            } else {
                0L
            }
            _lastStopReason.value = reason
        }
        _isPlaying.value = false
        _activePlayback.value = null
    }
}
