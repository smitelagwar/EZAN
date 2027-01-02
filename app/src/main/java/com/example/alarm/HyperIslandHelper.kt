package com.example.alarm

import android.content.Context
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import com.example.R
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Play-Policy compliant helper for Xiaomi HyperOS (MIUI / POCO / Redmi) native
 * Focus Notifications & Super Island / Hyper Island camera-cutout capsules.
 *
 * Uses zero restricted permissions (no overlay, no notification listener, no root):
 * - Queries Xiaomi's public system settings (`notification_focus_protocol`) and
 *   ContentProvider (`content://miui.statusbar.notification.public#canShowFocus`) safely.
 * - Builds compact (< 3 KB UTF-8) `miui.focus.param` (`param_v2` + `param_island`) JSON
 *   and companion `miui.focus.pics` `Icon` bundle extras so HyperOS 3 SystemUI can render
 *   a live countdown pill around the front camera cutout when authorized by the OS.
 * - Gracefully degrades on non-Xiaomi devices or OS builds without Focus Notification support.
 */
object HyperIslandHelper {

    const val EXTRA_MIUI_FOCUS_PARAM = "miui.focus.param"
    const val EXTRA_MIUI_FOCUS_PICS = "miui.focus.pics"
    const val PIC_KEY_APP_ICON = "miui.focus.pic_app"

    private const val FOCUS_PROVIDER_URI = "content://miui.statusbar.notification.public"
    private const val SETTING_FOCUS_PROTOCOL = "notification_focus_protocol"
    private const val METHOD_CAN_SHOW_FOCUS = "canShowFocus"
    private const val EMERALD_HEX = "#0E7A5D"

    fun isXiaomiHyperOsDevice(
        manufacturer: String? = Build.MANUFACTURER,
        brand: String? = Build.BRAND
    ): Boolean {
        val combined = "${manufacturer.orEmpty()} ${brand.orEmpty()}".lowercase(Locale.US)
        return combined.contains("xiaomi") ||
            combined.contains("redmi") ||
            combined.contains("poco")
    }

    /**
     * Returns Xiaomi's `notification_focus_protocol` integer version (0 if unsupported/non-HyperOS;
     * 1–2 on HyperOS 1–2 Focus Notifications; 3+ on HyperOS 3 Super Island / Hyper Island).
     */
    fun getFocusProtocolVersion(context: Context): Int {
        return runCatching {
            Settings.System.getInt(context.contentResolver, SETTING_FOCUS_PROTOCOL, 0)
        }.getOrDefault(0)
    }

    /**
     * Queries Xiaomi SystemUI via `content://miui.statusbar.notification.public` to verify
     * whether this package currently has Focus Notification / Hyper Island authorization.
     */
    fun canShowFocusNotifications(context: Context): Boolean {
        if (!isXiaomiHyperOsDevice() && getFocusProtocolVersion(context) <= 0) return false
        return runCatching {
            val uri = Uri.parse(FOCUS_PROVIDER_URI)
            val args = Bundle().apply {
                putString("package", context.packageName)
            }
            val result = context.contentResolver.call(uri, METHOD_CAN_SHOW_FOCUS, null, args)
            result?.getBoolean(METHOD_CAN_SHOW_FOCUS, false) ?: false
        }.getOrDefault(false)
    }

    /**
     * True when the current device exposes HyperOS Focus / Hyper Island capabilities
     * (either via `notification_focus_protocol >= 1`, `canShowFocus == true`, or
     * a Xiaomi/Redmi/POCO device running Android 15+/HyperOS 2–3).
     */
    fun supportsHyperIslandExtras(context: Context): Boolean {
        if (getFocusProtocolVersion(context) >= 1) return true
        if (canShowFocusNotifications(context)) return true
        return isXiaomiHyperOsDevice() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
    }

    /**
     * Builds the `miui.focus.param` JSON string (`param_v2` + `param_island`) with
     * compact camera-cutout (`smallIslandArea`) + expanded capsule (`bigIslandArea`)
     * countdown timer (`sameWidthDigitInfo` / `timerInfo`) and progress metadata.
     */
    fun buildFocusParamJson(
        targetLabel: String,
        nextClockTime: String,
        bodyText: String,
        chipText: String,
        targetEpochMillis: Long,
        nowWallMillis: Long,
        progressFraction: Float,
        protocolVersion: Int = 1,
        triggerFloat: Boolean = false
    ): String {
        val clampedProgress = (progressFraction.coerceIn(0f, 1f) * 100f).roundToInt().coerceIn(0, 100)
        val remainingSeconds = ((targetEpochMillis - nowWallMillis) / 1_000L).coerceIn(60L, 86_400L)
        val safeProtocol = protocolVersion.coerceAtLeast(1)

        val picInfo = JSONObject().apply {
            put("type", 1)
            put("pic", PIC_KEY_APP_ICON)
        }

        val smallProgressInfo = JSONObject().apply {
            put("progress", clampedProgress)
            put("colorProgress", EMERALD_HEX)
        }

        val smallIslandArea = JSONObject().apply {
            put("combinePicInfo", JSONObject().apply {
                put("picInfo", picInfo)
                put("progressInfo", smallProgressInfo)
            })
        }

        val imageTextInfoLeft = JSONObject().apply {
            put("type", 1)
            put("picInfo", JSONObject().apply {
                put("type", 1)
                put("pic", PIC_KEY_APP_ICON)
            })
            put("textInfo", JSONObject().apply {
                put("title", targetLabel)
                put("content", nextClockTime)
            })
        }

        val timerInfo = JSONObject().apply {
            put("timerType", -1) // -1 = live countdown timer in HyperOS SystemUI
            put("timerWhen", targetEpochMillis)
            put("timerSystemCurrent", nowWallMillis)
        }

        val sameWidthDigitInfo = JSONObject().apply {
            put("timerInfo", timerInfo)
            put("content", chipText)
        }

        val bigIslandArea = JSONObject().apply {
            put("imageTextInfoLeft", imageTextInfoLeft)
            put("sameWidthDigitInfo", sameWidthDigitInfo)
        }

        val paramIsland = JSONObject().apply {
            put("islandProperty", 1)
            put("islandTimeout", remainingSeconds)
            put("smallIslandArea", smallIslandArea)
            put("bigIslandArea", bigIslandArea)
        }

        val baseInfo = JSONObject().apply {
            put("type", 1)
            put("title", targetLabel)
            put("content", bodyText)
            put("picFunction", PIC_KEY_APP_ICON)
        }

        val progressInfo = JSONObject().apply {
            put("progress", clampedProgress)
            put("colorProgress", EMERALD_HEX)
        }

        val paramV2 = JSONObject().apply {
            put("protocol", safeProtocol)
            put("business", "vakit_countdown")
            put("ticker", bodyText.take(40))
            put("updatable", true)
            put("enableFloat", triggerFloat)
            put("islandFirstFloat", triggerFloat)
            put("isShowNotification", true)
            put("baseInfo", baseInfo)
            put("progressInfo", progressInfo)
            put("param_island", paramIsland)
        }

        return JSONObject().apply {
            put("param_v2", paramV2)
        }.toString()
    }

    /**
     * Builds the notification extras bundle containing `miui.focus.param` and `miui.focus.pics`
     * with our monochrome notification icon resource mapped to [PIC_KEY_APP_ICON].
     */
    fun buildFocusExtrasBundle(
        context: Context,
        targetLabel: String,
        nextClockTime: String,
        bodyText: String,
        chipText: String,
        targetEpochMillis: Long,
        nowWallMillis: Long,
        progressFraction: Float,
        triggerFloat: Boolean = false
    ): Bundle {
        val protocolVersion = getFocusProtocolVersion(context).coerceAtLeast(1)
        val jsonParam = buildFocusParamJson(
            targetLabel = targetLabel,
            nextClockTime = nextClockTime,
            bodyText = bodyText,
            chipText = chipText,
            targetEpochMillis = targetEpochMillis,
            nowWallMillis = nowWallMillis,
            progressFraction = progressFraction,
            protocolVersion = protocolVersion,
            triggerFloat = triggerFloat
        )
        val picsBundle = Bundle().apply {
            runCatching {
                putParcelable(
                    PIC_KEY_APP_ICON,
                    Icon.createWithResource(context, R.drawable.ic_notification_gun)
                )
            }
        }
        return Bundle().apply {
            putString(EXTRA_MIUI_FOCUS_PARAM, jsonParam)
            putBundle(EXTRA_MIUI_FOCUS_PICS, picsBundle)
        }
    }
}
