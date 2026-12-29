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
import androidx.core.content.ContextCompat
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
    FAILED
}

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
    private const val MAX_PLAYBACK_WAKELOCK_MS = 90_000L
    private const val SELF_VOLUME_CHANGE_GRACE_MS = 450L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lock = Any()

    private var appContextRef: Context? = null
    private var mediaPlayer: MediaPlayer? = null
    private var playbackWakeLock: PowerManager.WakeLock? = null
    private var audioManagerRef: AudioManager? = null
    private var sensorManagerRef: SensorManager? = null
    private var flipSensorListener: SensorEventListener? = null
    private var volumeChangedReceiver: BroadcastReceiver? = null
    private var focusRequest: AudioFocusRequest? = null
    private var modeChangedListener: Any? = null
    private var watchdogJob: Job? = null

    private var activeSilenceOnFlip: Boolean = true
    private var activeSilenceOnVolumeKey: Boolean = true
    private var initialStreamVolumes: Map<Int, Int> = emptyMap()
    private var volumeMonitorArmedAtElapsedMs: Long = 0L
    private var savedVolumeStreamType: Int? = null
    private var savedStreamVolumeIndex: Int? = null
    private val flipDetector = FlipToSilenceDetector()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                stop()
            }
        }
    }

    /**
     * Converts a user-selected percentage (15..100) to the nearest non-zero Android stream step.
     */
    fun computeTargetStreamVolumeIndex(maxVolume: Int, volumePercent: Int): Int {
        if (maxVolume <= 0) return 0
        val clampedPct = volumePercent.coerceIn(1, 100)
        return ((clampedPct / 100.0) * maxVolume).roundToInt().coerceIn(1, maxVolume)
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
            (audioMode == AudioManager.MODE_CALL_REDIRECT ||
                audioMode == AudioManager.MODE_COMMUNICATION_REDIRECT)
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
        volumePercent: Int = 85
    ): EzanPlaybackStartResult {
        val appContext = context.applicationContext
        val am = appContext.getSystemService(AudioManager::class.java)
            ?: return EzanPlaybackStartResult.FAILED

        if (pauseDuringCall && isCallAudioMode(am.mode)) {
            stop()
            return EzanPlaybackStartResult.SUPPRESSED_FOR_CALL
        }

        synchronized(lock) {
            stopLocked()

            val effectiveStream = if (useAlarmStream) {
                AudioManager.STREAM_ALARM
            } else {
                AudioManager.STREAM_NOTIFICATION
            }
            val attrs = AudioAttributes.Builder()
                .setUsage(
                    if (useAlarmStream) AudioAttributes.USAGE_ALARM
                    else AudioAttributes.USAGE_NOTIFICATION
                )
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val focusGranted = requestTransientFocusLocked(am, attrs, useAlarmStream)
            if (pauseDuringCall && !focusGranted) {
                return EzanPlaybackStartResult.SUPPRESSED_NO_FOCUS
            }

            appContextRef = appContext
            audioManagerRef = am
            activeSilenceOnFlip = silenceOnFlip
            activeSilenceOnVolumeKey = silenceOnVolumeKey

            val clampedPercent = volumePercent.coerceIn(15, 100)
            val playerFineGain = applyIndependentEzanVolumeLocked(
                am = am,
                streamType = effectiveStream,
                volumePercent = clampedPercent,
                bypassRingerSilent = useAlarmStream
            )

            val started = runCatching {
                val player = MediaPlayer().apply {
                    setAudioAttributes(attrs)
                    setDataSource(appContext, soundUri)
                    setVolume(playerFineGain, playerFineGain)
                    setOnCompletionListener { stop() }
                    setOnErrorListener { _, _, _ ->
                        stop()
                        true
                    }
                    prepare()
                    start()
                }
                mediaPlayer = player
                _isPlaying.value = true
                acquirePlaybackWakeLockLocked(appContext)

                if (silenceOnFlip) {
                    registerFlipToSilenceSensorLocked(appContext)
                }
                if (silenceOnVolumeKey) {
                    registerVolumeKeyMonitorLocked(appContext, am)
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
                stopLocked()
                return EzanPlaybackStartResult.FAILED
            }
            return EzanPlaybackStartResult.STARTED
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
                stopLocked()
                return true
            }
            return false
        }
    }

    fun stop() {
        synchronized(lock) {
            stopLocked()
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
        silenceOnVolumeKey: Boolean = true
    ) {
        synchronized(lock) {
            stopLocked()
            activeSilenceOnFlip = silenceOnFlip
            activeSilenceOnVolumeKey = silenceOnVolumeKey
            flipDetector.reset()
            _isPlaying.value = true
        }
    }

    internal fun onFlipSensorReadingForTest(zMetersPerSec2: Float) {
        synchronized(lock) {
            if (_isPlaying.value && activeSilenceOnFlip && flipDetector.onZAxisGravity(zMetersPerSec2)) {
                stopLocked()
            }
        }
    }

    internal fun onVolumeKeyChangedForTest() {
        synchronized(lock) {
            if (_isPlaying.value && activeSilenceOnVolumeKey) {
                stopLocked()
            }
        }
    }

    private fun registerFlipToSilenceSensorLocked(context: Context) {
        flipDetector.reset()
        val sm = context.getSystemService(SensorManager::class.java) ?: return
        val sensor = sm.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            ?: return

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.values.size < 3) return
                val z = event.values[2]
                if (flipDetector.onZAxisGravity(z)) {
                    stop()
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
        flipDetector.reset()
    }

    private fun registerVolumeKeyMonitorLocked(context: Context, am: AudioManager) {
        val watchedStreams = listOf(
            AudioManager.STREAM_ALARM,
            AudioManager.STREAM_NOTIFICATION,
            AudioManager.STREAM_RING,
            AudioManager.STREAM_MUSIC
        )
        initialStreamVolumes = watchedStreams.associateWith { stream ->
            runCatching { am.getStreamVolume(stream) }.getOrDefault(-1)
        }
        volumeMonitorArmedAtElapsedMs = SystemClock.elapsedRealtime() + SELF_VOLUME_CHANGE_GRACE_MS

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != ACTION_VOLUME_CHANGED) return
                if (SystemClock.elapsedRealtime() < volumeMonitorArmedAtElapsedMs) return
                if (_isPlaying.value && activeSilenceOnVolumeKey) {
                    stop()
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
        volumeMonitorArmedAtElapsedMs = 0L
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
            return (volumePercent / 100f).coerceIn(0.15f, 1.0f)
        }
        val maxVol = runCatching { am.getStreamMaxVolume(streamType) }.getOrDefault(0)
        if (maxVol <= 0) return (volumePercent / 100f).coerceIn(0.15f, 1.0f)

        val currentVol = runCatching { am.getStreamVolume(streamType) }.getOrDefault(-1)
        val targetIndex = computeTargetStreamVolumeIndex(maxVol, volumePercent)
        val applied = runCatching {
            if (currentVol >= 0 && currentVol != targetIndex) {
                savedVolumeStreamType = streamType
                savedStreamVolumeIndex = currentVol
                am.setStreamVolume(streamType, targetIndex, 0)
            }
            true
        }.getOrDefault(false)

        if (!applied) {
            return (volumePercent / 100f).coerceIn(0.15f, 1.0f)
        }
        val achievedFraction = targetIndex.toFloat() / maxVol.toFloat()
        val desiredFraction = volumePercent / 100f
        return if (achievedFraction > 0f) {
            (desiredFraction / achievedFraction).coerceIn(0.35f, 1.0f)
        } else {
            1.0f
        }
    }

    private fun restoreIndependentEzanVolumeLocked() {
        val am = audioManagerRef
        val stream = savedVolumeStreamType
        val prevVol = savedStreamVolumeIndex
        savedVolumeStreamType = null
        savedStreamVolumeIndex = null
        if (am != null && stream != null && prevVol != null) {
            runCatching { am.setStreamVolume(stream, prevVol, 0) }
        }
    }

    private fun requestTransientFocusLocked(
        am: AudioManager,
        attrs: AudioAttributes,
        useAlarmStream: Boolean
    ): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attrs)
                .setWillPauseWhenDucked(true)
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
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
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
                    stop()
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
                if (watchCalls && isCallAudioMode(am.mode)) {
                    stop()
                    break
                }
                if (watchVolumeKeys && hasAnyWatchedVolumeChanged(am)) {
                    stop()
                    break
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

    private fun stopLocked() {
        unregisterActiveWatchdogLocked()
        unregisterFlipToSilenceSensorLocked()
        unregisterVolumeKeyMonitorLocked()
        runCatching {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                release()
            }
        }
        mediaPlayer = null
        restoreIndependentEzanVolumeLocked()
        releasePlaybackWakeLockLocked()
        abandonFocusLocked()
        audioManagerRef = null
        appContextRef = null
        _isPlaying.value = false
    }
}
