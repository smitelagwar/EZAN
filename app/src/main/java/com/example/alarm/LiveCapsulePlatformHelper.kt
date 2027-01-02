package com.example.alarm

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import java.util.Locale

/**
 * Identifies the Android OEM live-capsule / status-bar pill ecosystem on the current device.
 *
 * All vendors converge on Android 16's official Live Updates API (`POST_PROMOTED_NOTIFICATIONS`,
 * `NotificationCompat.ProgressStyle`, `setRequestPromotedOngoing(true)`, `setShortCriticalText`),
 * while Xiaomi HyperOS additionally supports native `miui.focus.param` / `miui.focus.pics`
 * Focus Notification / Hyper Island extras.
 */
enum class LiveCapsuleVendor {
    XIAOMI_HYPEROS,
    SAMSUNG_ONE_UI,
    ONEPLUS_OXYGENOS,
    OPPO_COLOROS,
    REALME_UI,
    VIVO_ORIGINOS,
    HONOR_MAGICOS,
    NOTHING_OS,
    GOOGLE_PIXEL,
    ANDROID_STANDARD
}

data class LiveCapsuleProfile(
    val vendor: LiveCapsuleVendor,
    val brandLabel: String,
    val featureName: String,
    val sectionHeader: String,
    val toggleTitle: String,
    val toggleActiveSubtitle: String,
    val settingsButtonTitle: String,
    val oemGuidanceNote: String,
    val hasNativeOemCapsuleName: Boolean
)

/**
 * Play-Policy compliant cross-OEM Live Capsule / Status Bar Chip platform router.
 *
 * Covers Google Pixel & AOSP Android 16+, Samsung One UI (Now Bar), Xiaomi/Redmi/POCO
 * (Hyper Island / Focus Notifications), OnePlus (Live Alerts), OPPO (Fluid Cloud),
 * realme (Mini Capsule), vivo/iQOO (Origin / Atomic Island), Honor (Magic Capsule),
 * Nothing OS, and standard Android devices with zero restricted permissions.
 */
object LiveCapsulePlatformHelper {

    fun detectCurrentProfile(): LiveCapsuleProfile =
        detectProfile(Build.MANUFACTURER, Build.BRAND)

    fun detectProfile(manufacturer: String?, brand: String?): LiveCapsuleProfile {
        val combined = "${manufacturer.orEmpty()} ${brand.orEmpty()}".lowercase(Locale.US)
        val vendor = when {
            combined.contains("xiaomi") ||
                combined.contains("redmi") ||
                combined.contains("poco") -> LiveCapsuleVendor.XIAOMI_HYPEROS
            combined.contains("samsung") -> LiveCapsuleVendor.SAMSUNG_ONE_UI
            combined.contains("oneplus") -> LiveCapsuleVendor.ONEPLUS_OXYGENOS
            combined.contains("realme") -> LiveCapsuleVendor.REALME_UI
            combined.contains("oppo") -> LiveCapsuleVendor.OPPO_COLOROS
            combined.contains("vivo") || combined.contains("iqoo") -> LiveCapsuleVendor.VIVO_ORIGINOS
            combined.contains("honor") -> LiveCapsuleVendor.HONOR_MAGICOS
            combined.contains("nothing") || combined.contains("cmf") -> LiveCapsuleVendor.NOTHING_OS
            combined.contains("google") || combined.contains("pixel") -> LiveCapsuleVendor.GOOGLE_PIXEL
            else -> LiveCapsuleVendor.ANDROID_STANDARD
        }
        return profileForVendor(vendor)
    }

    fun profileForVendor(vendor: LiveCapsuleVendor): LiveCapsuleProfile = when (vendor) {
        LiveCapsuleVendor.XIAOMI_HYPEROS -> LiveCapsuleProfile(
            vendor = vendor,
            brandLabel = "Xiaomi / Redmi / POCO",
            featureName = "Hyper Island",
            sectionHeader = "Durum Çubuğu & Hyper Island",
            toggleTitle = "Canlı Kapsül & Çip (Hyper Island)",
            toggleActiveSubtitle = "Ön kamera kapsülünde (Hyper Island) ve durum çubuğunda canlı geri sayım gösterir",
            settingsButtonTitle = "HyperOS Bildirim Ayarları",
            oemGuidanceNote = "HyperOS 3 (Android 16) ile ön kamera kapsülünde görünür. Kayan bildirimler ile Odak Bildirimleri / Canlı Güncellemeler açık olmalıdır.",
            hasNativeOemCapsuleName = true
        )

        LiveCapsuleVendor.SAMSUNG_ONE_UI -> LiveCapsuleProfile(
            vendor = vendor,
            brandLabel = "Samsung Galaxy",
            featureName = "Now Bar",
            sectionHeader = "Durum Çubuğu & Now Bar",
            toggleTitle = "Canlı Kapsül & Çip (Now Bar)",
            toggleActiveSubtitle = "Now Bar, kilit ekranı ve durum çubuğunda canlı vakit kapsülü gösterir",
            settingsButtonTitle = "Samsung Bildirim & Kanal Ayarları",
            oemGuidanceNote = "One UI 8 (Android 16) ile Now Bar ve durum çubuğu çipinde görünür. Ayarlar → Kilit ekranı → Now Bar → Canlı bildirimler bölümünün açık olduğundan emin olun.",
            hasNativeOemCapsuleName = true
        )

        LiveCapsuleVendor.ONEPLUS_OXYGENOS -> LiveCapsuleProfile(
            vendor = vendor,
            brandLabel = "OnePlus",
            featureName = "Live Alerts",
            sectionHeader = "Durum Çubuğu & Live Alerts",
            toggleTitle = "Canlı Kapsül & Çip (Live Alerts)",
            toggleActiveSubtitle = "OxygenOS Live Alerts kapsülünde ve durum çubuğunda canlı geri sayım gösterir",
            settingsButtonTitle = "Live Alerts & Bildirim Ayarları",
            oemGuidanceNote = "OxygenOS 16 (Android 16) ile Live Alerts kapsülünde görünür. Bildirim ayarlarından Canlı Güncellemeler ve Canlı Uyarılar'ı açın.",
            hasNativeOemCapsuleName = true
        )

        LiveCapsuleVendor.OPPO_COLOROS -> LiveCapsuleProfile(
            vendor = vendor,
            brandLabel = "OPPO",
            featureName = "Fluid Cloud",
            sectionHeader = "Durum Çubuğu & Fluid Cloud",
            toggleTitle = "Canlı Kapsül & Çip (Fluid Cloud)",
            toggleActiveSubtitle = "ColorOS Fluid Cloud kapsülünde ve durum çubuğunda canlı geri sayım gösterir",
            settingsButtonTitle = "Fluid Cloud & Bildirim Ayarları",
            oemGuidanceNote = "ColorOS 16 (Android 16) ile Fluid Cloud kapsülünde görünür. Bildirim ayarlarından Canlı Güncellemeler ve Kayan Bildirimler'i açın.",
            hasNativeOemCapsuleName = true
        )

        LiveCapsuleVendor.REALME_UI -> LiveCapsuleProfile(
            vendor = vendor,
            brandLabel = "realme",
            featureName = "Mini Capsule",
            sectionHeader = "Durum Çubuğu & Mini Capsule",
            toggleTitle = "Canlı Kapsül & Çip (Mini Capsule)",
            toggleActiveSubtitle = "realme Mini Capsule ve durum çubuğunda canlı geri sayım gösterir",
            settingsButtonTitle = "Mini Capsule & Bildirim Ayarları",
            oemGuidanceNote = "realme UI 7 (Android 16) ile Mini Capsule / Canlı Uyarılar kapsülünde görünür. Bildirim ayarlarından Canlı Güncellemeler'i açın.",
            hasNativeOemCapsuleName = true
        )

        LiveCapsuleVendor.VIVO_ORIGINOS -> LiveCapsuleProfile(
            vendor = vendor,
            brandLabel = "vivo / iQOO",
            featureName = "Origin Island",
            sectionHeader = "Durum Çubuğu & Origin Island",
            toggleTitle = "Canlı Kapsül & Çip (Origin Island)",
            toggleActiveSubtitle = "Origin Island kapsülünde ve durum çubuğunda canlı geri sayım gösterir",
            settingsButtonTitle = "Origin Island & Bildirim Ayarları",
            oemGuidanceNote = "OriginOS / FuntouchOS (Android 16) ile Origin Island kapsülünde görünür. Bildirim ayarlarından Canlı Güncellemeler'i açın.",
            hasNativeOemCapsuleName = true
        )

        LiveCapsuleVendor.HONOR_MAGICOS -> LiveCapsuleProfile(
            vendor = vendor,
            brandLabel = "Honor",
            featureName = "Magic Capsule",
            sectionHeader = "Durum Çubuğu & Magic Capsule",
            toggleTitle = "Canlı Kapsül & Çip (Magic Capsule)",
            toggleActiveSubtitle = "Honor Magic Capsule ve durum çubuğunda canlı geri sayım gösterir",
            settingsButtonTitle = "Magic Capsule & Bildirim Ayarları",
            oemGuidanceNote = "MagicOS 10 (Android 16) ile Magic Capsule kapsülünde görünür. Bildirim ayarlarından Canlı Güncellemeler'i açın.",
            hasNativeOemCapsuleName = true
        )

        LiveCapsuleVendor.NOTHING_OS -> LiveCapsuleProfile(
            vendor = vendor,
            brandLabel = "Nothing",
            featureName = "Canlı Güncellemeler",
            sectionHeader = "Durum Çubuğu & Canlı Güncellemeler",
            toggleTitle = "Durum Çubuğu Canlı Kapsülü",
            toggleActiveSubtitle = "Nothing OS durum çubuğu kapsülünde ve kilit ekranında canlı geri sayım gösterir",
            settingsButtonTitle = "Bildirim Kanalı Ayarları",
            oemGuidanceNote = "Nothing OS (Android 16) ile durum çubuğu kapsülünde görünür. Canlı Güncellemeler izninin açık olduğundan emin olun.",
            hasNativeOemCapsuleName = true
        )

        LiveCapsuleVendor.GOOGLE_PIXEL -> LiveCapsuleProfile(
            vendor = vendor,
            brandLabel = "Google Pixel",
            featureName = "Canlı Güncellemeler",
            sectionHeader = "Durum Çubuğu",
            toggleTitle = "Durum Çubuğu Canlı Çipi",
            toggleActiveSubtitle = "Ekranın en üstünde saatin yanında kalan süreyi canlı kapsül olarak gösterir",
            settingsButtonTitle = "Bildirim Kanalı Ayarları",
            oemGuidanceNote = "Android 16 ve üzeri Pixel cihazlarda Canlı Güncellemeler izni açıldığında durum çubuğu çipi anında görünür.",
            hasNativeOemCapsuleName = false
        )

        LiveCapsuleVendor.ANDROID_STANDARD -> LiveCapsuleProfile(
            vendor = vendor,
            brandLabel = "Android",
            featureName = "Canlı Güncellemeler",
            sectionHeader = "Durum Çubuğu",
            toggleTitle = "Durum Çubuğu Canlı Çipi",
            toggleActiveSubtitle = "Ekranın en üstünde saatin yanında kalan süreyi küçük kapsül olarak gösterir (Android 16+)",
            settingsButtonTitle = "Bildirim Kanalı Ayarları",
            oemGuidanceNote = "Android 16 ve üzeri destekleyen cihazlarda sistemin Canlı Güncellemeler kapsülünde görünür.",
            hasNativeOemCapsuleName = false
        )
    }

    /**
     * Opens the promoted Live Update channel settings directly (so users on Samsung, Xiaomi,
     * OnePlus, OPPO, realme, vivo, Honor, or Pixel can verify Floating / Lock Screen / Live
     * Updates toggles in one tap), falling back cleanly to App Notification Settings.
     */
    fun openPromotedChannelSettings(context: Context) {
        LiveCountdownNotificationHelper.ensureLiveChannels(context)
        val channelIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                putExtra(Settings.EXTRA_CHANNEL_ID, LiveCountdownNotificationHelper.CHANNEL_LIVE_UPDATE_PROMOTED)
            }
        } else {
            null
        }
        val launched = channelIntent?.let { BatteryHealthHelper.launchInHostTask(context, it) } ?: false
        if (!launched) {
            LiveCountdownNotificationHelper.openAppNotificationSettings(context)
        }
    }
}
