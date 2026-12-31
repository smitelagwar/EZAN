package com.example.shortcuts

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R

/**
 * Manages Android App Shortcuts (static manifest shortcuts + contextual dynamic unmute shortcut
 * + optional home-screen pinned "Bugünlük Sustur" toggle icon).
 */
object AppShortcutManager {

    const val SHORTCUT_ID_MUTE_TODAY = "shortcut_mute_today"
    const val SHORTCUT_ID_UNMUTE_TODAY = "shortcut_unmute_today"
    const val SHORTCUT_ID_QIBLA = "shortcut_qibla"

    const val ACTION_SHORTCUT_TOGGLE_MUTE_TODAY = "com.example.action.SHORTCUT_TOGGLE_MUTE_TODAY"
    const val ACTION_SHORTCUT_UNMUTE_TODAY = "com.example.action.SHORTCUT_UNMUTE_TODAY"
    const val ACTION_SHORTCUT_OPEN_QIBLA = "com.example.action.SHORTCUT_OPEN_QIBLA"

    fun isSupportedShortcutAction(action: String?): Boolean = when (action) {
        ACTION_SHORTCUT_TOGGLE_MUTE_TODAY,
        ACTION_SHORTCUT_UNMUTE_TODAY,
        ACTION_SHORTCUT_OPEN_QIBLA -> true
        else -> false
    }

    /**
     * Keeps the launcher long-press menu aligned with live mute state:
     * - While muted today: promotes a contextual "Sesleri Aç" shortcut to rank 0.
     * - When active (not muted): removes the dynamic unmute shortcut so static "Bugünlük Sustur"
     *   and "Kıble Pusulası" remain clean and uncluttered.
     */
    fun syncDynamicShortcuts(context: Context, isMutedToday: Boolean) {
        runCatching {
            if (isMutedToday) {
                val unmuteIntent = Intent(context, MainActivity::class.java).apply {
                    action = ACTION_SHORTCUT_UNMUTE_TODAY
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val unmuteShortcut = ShortcutInfoCompat.Builder(context, SHORTCUT_ID_UNMUTE_TODAY)
                    .setShortLabel(context.getString(R.string.shortcut_unmute_today_short))
                    .setLongLabel(context.getString(R.string.shortcut_unmute_today_long))
                    .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_unmute_today))
                    .setIntent(unmuteIntent)
                    .setRank(0)
                    .build()
                ShortcutManagerCompat.setDynamicShortcuts(context, listOf(unmuteShortcut))
            } else {
                ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(SHORTCUT_ID_UNMUTE_TODAY))
            }
        }
    }

    fun reportShortcutUsed(context: Context, shortcutId: String) {
        runCatching {
            ShortcutManagerCompat.reportShortcutUsed(context, shortcutId)
        }
    }

    /**
     * Requests the launcher to pin a 1-tap "Bugünlük Sustur" toggle icon directly onto the home screen.
     */
    fun requestPinMuteTodayShortcut(context: Context): Boolean {
        return runCatching {
            if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return@runCatching false
            val intent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_SHORTCUT_TOGGLE_MUTE_TODAY
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pinInfo = ShortcutInfoCompat.Builder(context, "pinned_$SHORTCUT_ID_MUTE_TODAY")
                .setShortLabel(context.getString(R.string.shortcut_mute_today_short))
                .setLongLabel(context.getString(R.string.shortcut_mute_today_long))
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_mute_today))
                .setIntent(intent)
                .build()
            ShortcutManagerCompat.requestPinShortcut(context, pinInfo, null)
        }.getOrDefault(false)
    }
}
