package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import com.example.model.BuiltInSounds
import com.example.model.SoundCategory
import kotlinx.coroutines.CoroutineExceptionHandler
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

/**
 * In-app sound preview player with full AudioFocus support, independent ezan volume scaling
 * (automatically restoring the user's previous stream volume when stopped), and extended
 * auditioning for built-in makam motifs and user-selected MP3 ezan recordings.
 */
class PrayerAudioPreviewPlayer(private val context: Context) {

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, _ -> }
    )

    private var mediaPlayer: MediaPlayer? = null
    private var focusRequest: AudioFocusRequest? = null
    private var autoStopJob: Job? = null
    private var fadeInJob: Job? = null
    private var savedVolumeStreamType: Int? = null
    private var savedStreamVolumeIndex: Int? = null
    private var remainingBuiltInRepeats: Int = 0
    private val audioManager: AudioManager? = context.getSystemService(AudioManager::class.java)

    private val _playingSoundId = MutableStateFlow<String?>(null)
    val playingSoundId: StateFlow<String?> = _playingSoundId.asStateFlow()

    private val focusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> stop()
        }
    }

    fun toggleBuiltInPreview(
        soundId: String,
        useAlarmStream: Boolean,
        volumePercent: Int = 85,
        fadeInDurationSeconds: Int = 0
    ) {
        if (_playingSoundId.value == soundId) {
            stop()
            return
        }
        stop()
        if (EzanAudioFocusPlayer.isCallInProgress(context)) return
        val option = BuiltInSounds.findById(soundId)
        val uri = Uri.parse("android.resource://${context.packageName}/${option.rawResId}")
        // Real human ezan previews play smoothly up to 24s; chimes play cleanly once (~3-5s)
        val isRealEzan = option.category == SoundCategory.EZAN
        val effectiveMaxMs = maxOf(
            if (isRealEzan) 24_000L else 8_000L,
            if (fadeInDurationSeconds > 0) (fadeInDurationSeconds + 4) * 1_000L else 0L
        )
        startPlayback(
            uri = uri,
            idKey = soundId,
            useAlarmStream = useAlarmStream,
            volumePercent = volumePercent,
            extraRepeats = 0,
            maxDurationMs = effectiveMaxMs,
            fadeInDurationSeconds = fadeInDurationSeconds
        )
    }

    fun toggleCustomUriPreview(
        uriString: String,
        useAlarmStream: Boolean,
        volumePercent: Int = 85,
        fadeInDurationSeconds: Int = 0
    ) {
        if (_playingSoundId.value == uriString) {
            stop()
            return
        }
        stop()
        if (EzanAudioFocusPlayer.isCallInProgress(context)) return
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return
        startPlayback(
            uri = uri,
            idKey = uriString,
            useAlarmStream = useAlarmStream,
            volumePercent = volumePercent,
            extraRepeats = 0,
            maxDurationMs = 30_000L,
            fadeInDurationSeconds = fadeInDurationSeconds
        )
    }

    private fun startPlayback(
        uri: Uri,
        idKey: String,
        useAlarmStream: Boolean,
        volumePercent: Int,
        extraRepeats: Int,
        maxDurationMs: Long,
        fadeInDurationSeconds: Int = 0
    ) {
        runCatching {
            val streamType = if (useAlarmStream) {
                AudioManager.STREAM_ALARM
            } else {
                AudioManager.STREAM_MUSIC
            }
            val attrs = AudioAttributes.Builder()
                .setUsage(
                    if (useAlarmStream) AudioAttributes.USAGE_ALARM
                    else AudioAttributes.USAGE_MEDIA
                )
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()

            val granted = requestFocus(attrs, streamType)
            if (!granted) {
                stop()
                return
            }

            val fineGain = applyPreviewVolume(streamType, volumePercent.coerceIn(1, 100))
            val fadeInDurationMs = fadeInDurationSeconds.coerceIn(0, 20) * 1_000L
            val initialGain = if (fadeInDurationMs > 0L) {
                EzanAudioFocusPlayer.computeFadeInGain(0L, fadeInDurationMs, fineGain)
            } else {
                fineGain
            }
            remainingBuiltInRepeats = extraRepeats

            val player = MediaPlayer().apply {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                    @Suppress("DEPRECATION")
                    setAudioStreamType(streamType)
                }
                setAudioAttributes(attrs)
                setDataSource(context, uri)
                setVolume(initialGain, initialGain)
                setOnCompletionListener { mp ->
                    if (mediaPlayer !== mp) return@setOnCompletionListener
                    if (remainingBuiltInRepeats > 0) {
                        remainingBuiltInRepeats -= 1
                        runCatching {
                            mp.seekTo(0)
                            mp.start()
                        }.onFailure { stop() }
                    } else {
                        stop()
                    }
                }
                setOnErrorListener { mp, _, _ ->
                    if (mediaPlayer === mp) {
                        stop()
                    } else {
                        runCatching { mp.release() }
                    }
                    true
                }
                setOnPreparedListener { mp ->
                    if (mediaPlayer !== mp || _playingSoundId.value != idKey) {
                        runCatching { mp.release() }
                        return@setOnPreparedListener
                    }
                    runCatching {
                        mp.start()
                        fadeInJob?.cancel()
                        if (fadeInDurationMs > 0L) {
                            val startedAt = SystemClock.elapsedRealtime()
                            fadeInJob = scope.launch {
                                while (isActive && _playingSoundId.value == idKey && mediaPlayer === mp) {
                                    val elapsed = SystemClock.elapsedRealtime() - startedAt
                                    val gain = EzanAudioFocusPlayer.computeFadeInGain(
                                        elapsed,
                                        fadeInDurationMs,
                                        fineGain
                                    )
                                    runCatching { mp.setVolume(gain, gain) }
                                    if (elapsed >= fadeInDurationMs) break
                                    delay(80L)
                                }
                            }
                        }
                    }.onFailure { stop() }
                }
            }
            mediaPlayer = player
            _playingSoundId.value = idKey

            autoStopJob?.cancel()
            autoStopJob = scope.launch {
                delay(maxDurationMs)
                if (_playingSoundId.value == idKey) {
                    stop()
                }
            }
            player.prepareAsync()
        }.onFailure {
            stop()
        }
    }

    private fun applyPreviewVolume(streamType: Int, volumePercent: Int): Float {
        val am = audioManager ?: return (volumePercent / 100f).coerceIn(0.08f, 1.0f)
        val maxVol = runCatching { am.getStreamMaxVolume(streamType) }.getOrDefault(0)
        if (maxVol <= 0) return (volumePercent / 100f).coerceIn(0.08f, 1.0f)

        val currentVol = runCatching { am.getStreamVolume(streamType) }.getOrDefault(-1)
        val targetIndex = EzanAudioFocusPlayer.computeTargetStreamVolumeIndex(maxVol, volumePercent)
        val applied = runCatching {
            if (currentVol >= 0 && currentVol != targetIndex) {
                savedVolumeStreamType = streamType
                savedStreamVolumeIndex = currentVol
                SystemAudioVolumeGuard.recordBeforeOverride(context, streamType, currentVol)
                am.setStreamVolume(streamType, targetIndex, 0)
            }
            true
        }.getOrDefault(false)

        if (!applied) {
            SystemAudioVolumeGuard.clearAfterRestore(context)
            return (targetIndex.toFloat() / maxVol.toFloat()).coerceIn(0.08f, 1.0f)
        }
        return 1.0f
    }

    private fun restorePreviewVolume() {
        val am = audioManager
        val stream = savedVolumeStreamType
        val prevVol = savedStreamVolumeIndex
        savedVolumeStreamType = null
        savedStreamVolumeIndex = null
        if (am != null && stream != null && prevVol != null) {
            runCatching { am.setStreamVolume(stream, prevVol, 0) }
        }
        if (!EzanAudioFocusPlayer.isPlaying.value) {
            SystemAudioVolumeGuard.clearAfterRestore(context)
        }
    }

    private fun requestFocus(attrs: AudioAttributes, streamType: Int): Boolean {
        val am = audioManager ?: return true
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(attrs)
                    .setWillPauseWhenDucked(true)
                    .setOnAudioFocusChangeListener(focusListener)
                    .build()
                focusRequest = req
                am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    focusListener,
                    streamType,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        }.getOrDefault(false)
    }

    private fun abandonFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(focusListener)
            }
        }
        focusRequest = null
    }

    fun stop() {
        fadeInJob?.cancel()
        fadeInJob = null
        autoStopJob?.cancel()
        autoStopJob = null
        remainingBuiltInRepeats = 0
        runCatching {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                release()
            }
        }
        mediaPlayer = null
        restorePreviewVolume()
        abandonFocus()
        _playingSoundId.value = null
    }
}
