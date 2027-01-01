package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.audio.EzanAudioFocusPlayer
import com.example.audio.EzanStopReason

/**
 * Stops active AudioFocus-managed ezan playback when the user taps "Sustur"
 * or dismisses a prayer notification.
 */
class EzanStopReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_STOP_EZAN) return
        EzanAudioFocusPlayer.stop(EzanStopReason.USER_BUTTON)
        EzanPlaybackService.onPlaybackStopped(context, EzanStopReason.USER_BUTTON)
        val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        if (notifId >= 0) {
            runCatching { NotificationManagerCompat.from(context).cancel(notifId) }
        }
    }

    companion object {
        const val ACTION_STOP_EZAN = "com.example.action.STOP_EZAN_PLAYBACK"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}
