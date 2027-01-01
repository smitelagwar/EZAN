package com.example.ui.util

import android.content.Context
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import com.example.model.UserPreferences
import kotlin.math.abs

/**
 * Provides the active app-scoped window brightness value ([0.25f..1.0f] when enabled,
 * or [WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE] when disabled) so nested
 * Dialog / BottomSheet windows never accidentally dim the screen on Android 12–16+ OEM ROMs.
 */
val LocalAppBrightnessOverride = compositionLocalOf<Float> {
    WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
}

/**
 * Zero-permission, OEM-reliable per-window screen brightness controller.
 *
 * Uses [WindowManager.LayoutParams.screenBrightness] exclusively so:
 * - Works on 100% of Android devices (Samsung One UI, Xiaomi HyperOS/MIUI, Pixel, Oppo/Vivo/OnePlus)
 *   without requiring WRITE_SETTINGS or any Play-sensitive permission.
 * - Automatically restores the phone's normal system/auto brightness the instant the user leaves the app.
 * - Keeps a tiny synchronous SharedPreferences mirror so [MainActivity.onCreate] can apply the exact
 *   target brightness on frame 0 before Compose even mounts (zero dim flash on cold start).
 */
object AppBrightnessController {
    private const val PREFS_NAME = "vakit_app_brightness_mirror"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_PERCENT = "percent"

    data class BrightnessMirror(
        val enabled: Boolean,
        val percent: Int
    )

    fun resolveWindowBrightness(enabled: Boolean, percent: Int): Float {
        if (!enabled) return WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        val clamped = percent.coerceIn(
            UserPreferences.APP_BRIGHTNESS_MIN,
            UserPreferences.APP_BRIGHTNESS_MAX
        )
        return if (clamped >= UserPreferences.APP_BRIGHTNESS_MAX) {
            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
        } else {
            (clamped / 100f).coerceIn(0.25f, 1.0f)
        }
    }

    @Volatile
    private var cachedMirror: BrightnessMirror? = null

    fun warmup(context: Context) {
        runCatching { readMirrorFromDisk(context) }
    }

    private fun readMirrorFromDisk(context: Context): BrightnessMirror {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val enabled = sp.getBoolean(KEY_ENABLED, false)
        val percent = sp.getInt(KEY_PERCENT, UserPreferences.APP_BRIGHTNESS_DEFAULT)
            .coerceIn(UserPreferences.APP_BRIGHTNESS_MIN, UserPreferences.APP_BRIGHTNESS_MAX)
        return BrightnessMirror(enabled = enabled, percent = percent).also { cachedMirror = it }
    }

    fun readMirror(context: Context): BrightnessMirror {
        return cachedMirror ?: readMirrorFromDisk(context)
    }

    fun writeMirror(context: Context, enabled: Boolean, percent: Int) {
        val clamped = percent.coerceIn(
            UserPreferences.APP_BRIGHTNESS_MIN,
            UserPreferences.APP_BRIGHTNESS_MAX
        )
        cachedMirror = BrightnessMirror(enabled = enabled, percent = clamped)
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putInt(KEY_PERCENT, clamped)
                .apply()
        }
    }

    fun clearMirror(context: Context) {
        cachedMirror = BrightnessMirror(enabled = false, percent = UserPreferences.APP_BRIGHTNESS_DEFAULT)
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
        }
    }

    /**
     * Applies cached brightness immediately (synchronous, < 1 ms) during Activity onCreate/onResume/onWindowFocusChanged.
     */
    fun applyCachedToWindow(context: Context, window: Window?, force: Boolean = false) {
        val mirror = readMirror(context)
        applyToWindow(window = window, enabled = mirror.enabled, percent = mirror.percent, force = force)
    }

    /**
     * Applies [enabled]/[percent] to [window].
     * When [force] is true (e.g. onResume or onWindowFocusChanged(true)), always reassigns
     * window attributes so Xiaomi MIUI/HyperOS and Samsung One UI re-engage the override
     * cleanly after returning from the lock screen, notification shade, or system dialogs.
     */
    fun applyToWindow(
        window: Window?,
        enabled: Boolean,
        percent: Int,
        force: Boolean = false
    ) {
        val target = resolveWindowBrightness(enabled, percent)
        applyRawToWindow(window = window, targetBrightness = target, force = force)
    }

    fun applyRawToWindow(
        window: Window?,
        targetBrightness: Float,
        force: Boolean = false
    ) {
        val w = window ?: return
        runCatching {
            val lp = w.attributes ?: return
            val changed = abs(lp.screenBrightness - targetBrightness) > 0.002f
            if (!force && !changed) return
            lp.screenBrightness = targetBrightness
            w.attributes = lp
        }
    }
}

/**
 * Call inside any Compose Dialog / ModalBottomSheet content so its separate Android Window
 * inherits the active app brightness override instead of dimming the screen while open.
 */
@Composable
fun SyncDialogWindowBrightness() {
    val overrideBrightness = LocalAppBrightnessOverride.current
    val view = LocalView.current
    LaunchedEffect(view, overrideBrightness) {
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window
        if (dialogWindow != null) {
            AppBrightnessController.applyRawToWindow(
                window = dialogWindow,
                targetBrightness = overrideBrightness,
                force = true
            )
        }
    }
}
