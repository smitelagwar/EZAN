package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import com.example.model.BuiltInSounds
import com.example.model.SoundCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * In-app sound preview player with full AudioFocus support, independent ezan volume scaling
 * (automatically restoring the user's previous stream volume when stopped), and extended
 * auditioning for built-in makam motifs and user-selected MP3 ezan recordings.
 */
class PrayerAudioPreviewPlayer(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaPlayer: MediaPlayer? = null
    private var focusRequest: AudioFocusRequest? = null
    private var autoStopJob: Job? = null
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
        volumePercent: Int = 85
    ) {
        if (_playingSoundId.value == soundId) {
            stop()
            return
        }
        stop()
        if (EzanAudioFocusPlayer.isCallInProgress(context)) return
        val option = BuiltInSounds.findById(soundId)
        val uri = Uri.parse("android.resource://${context.packageName}/${option.rawResId}")
        // Makam previews play 2 full passes (~10-12s) so users clearly hear the makam & volume
        val repeatOnce = option.category == SoundCategory.MAKAM
        startPlayback(
            uri = uri,
            idKey = soundId,
            useAlarmStream = useAlarmStream,
            volumePercent = volumePercent,
            extraRepeats = if (repeatOnce) 1 else 0,
            maxDurationMs = if (repeatOnce) 16_000L else 10_000L
        )
    }

    fun toggleCustomUriPreview(
        uriString: String,
        useAlarmStream: Boolean,
        volumePercent: Int = 85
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
            maxDurationMs = 30_000L
        )
    }

    private fun startPlayback(
        uri: Uri,
        idKey: String,
        useAlarmStream: Boolean,
        volumePercent: Int,
        extraRepeats: Int,
        maxDurationMs: Long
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

            val fineGain = applyPreviewVolume(streamType, volumePercent.coerceIn(15, 100))
            remainingBuiltInRepeats = extraRepeats

            val player = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(context, uri)
                setVolume(fineGain, fineGain)
                setOnCompletionListener { mp ->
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
                setOnErrorListener { _, _, _ ->
                    stop()
                    true
                }
                prepare()
                start()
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
        }.onFailure {
            stop()
        }
    }

    private fun applyPreviewVolume(streamType: Int, volumePercent: Int): Float {
        val am = audioManager ?: return (volumePercent / 100f).coerceIn(0.15f, 1.0f)
        val maxVol = runCatching { am.getStreamMaxVolume(streamType) }.getOrDefault(0)
        if (maxVol <= 0) return (volumePercent / 100f).coerceIn(0.15f, 1.0f)

        val currentVol = runCatching { am.getStreamVolume(streamType) }.getOrDefault(-1)
        val targetIndex = EzanAudioFocusPlayer.computeTargetStreamVolumeIndex(maxVol, volumePercent)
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

    private fun restorePreviewVolume() {
        val am = audioManager
        val stream = savedVolumeStreamType
        val prevVol = savedStreamVolumeIndex
        savedVolumeStreamType = null
        savedStreamVolumeIndex = null
        if (am != null && stream != null && prevVol != null) {
            runCatching { am.setStreamVolume(stream, prevVol, 0) }
        }
    }

    private fun requestFocus(attrs: AudioAttributes, streamType: Int): Boolean {
        val am = audioManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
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
