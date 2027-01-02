package com.example.alarm

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import java.util.Locale

enum class OemBatteryBrand(val shortLabel: String) {
    XIAOMI("Xiaomi"),
    SAMSUNG("Samsung"),
    HUAWEI("Huawei"),
    OPPO_REALME_ONEPLUS("Oppo / OnePlus"),
    VIVO("Vivo"),
    GENERIC("Standart")
}

enum class OemStepActionType {
    AUTOSTART,
    BATTERY_SAVER,
    LOCK_SCREEN_POPUP,
    APP_INFO,
    MANUAL_TIP
}

data class OemGuideStep(
    val id: String,
    val title: String,
    val detail: String,
    val buttonLabel: String? = null,
    val actionType: OemStepActionType = OemStepActionType.APP_INFO
)

data class OemBatteryProfile(
    val brand: OemBatteryBrand,
    val displayName: String,
    val headline: String,
    val steps: List<String>,
    val isAggressiveOem: Boolean,
    val actionSteps: List<OemGuideStep> = emptyList()
)

/**
 * Play-Policy compliant battery health & brand-specific OEM background guidance helper.
 * - Uses zero restricted permissions (NEVER declares REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).
 * - Checks real-time exemption status via PowerManager.isIgnoringBatteryOptimizations().
 * - Attempts direct OEM Autostart / Battery Saver system screens (Xiaomi MIUI/HyperOS,
 *   Samsung One UI, Huawei/Honor EMUI/MagicOS, Oppo/Realme/OnePlus ColorOS, Vivo FuntouchOS)
 *   with automatic graceful fallback to standard Android Battery / App Details screens.
 */
object BatteryHealthHelper {

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(PowerManager::class.java) ?: return false
        return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }
            .getOrDefault(false)
    }

    fun detectCurrentOemProfile(): OemBatteryProfile =
        detectOemBatteryProfile(Build.MANUFACTURER, Build.BRAND)

    fun detectOemBatteryProfile(manufacturer: String?, brand: String?): OemBatteryProfile {
        val combined = "${manufacturer.orEmpty()} ${brand.orEmpty()}".lowercase(Locale.US)
        val detectedBrand = when {
            combined.contains("xiaomi") ||
                combined.contains("redmi") ||
                combined.contains("poco") -> OemBatteryBrand.XIAOMI
            combined.contains("samsung") -> OemBatteryBrand.SAMSUNG
            combined.contains("huawei") || combined.contains("honor") -> OemBatteryBrand.HUAWEI
            combined.contains("oppo") ||
                combined.contains("realme") ||
                combined.contains("oneplus") -> OemBatteryBrand.OPPO_REALME_ONEPLUS
            combined.contains("vivo") || combined.contains("iqoo") -> OemBatteryBrand.VIVO
            else -> OemBatteryBrand.GENERIC
        }
        return profileForBrand(detectedBrand)
    }

    fun allBrandProfiles(): List<OemBatteryProfile> = listOf(
        profileForBrand(OemBatteryBrand.XIAOMI),
        profileForBrand(OemBatteryBrand.SAMSUNG),
        profileForBrand(OemBatteryBrand.HUAWEI),
        profileForBrand(OemBatteryBrand.OPPO_REALME_ONEPLUS),
        profileForBrand(OemBatteryBrand.VIVO),
        profileForBrand(OemBatteryBrand.GENERIC)
    )

    fun profileForBrand(brand: OemBatteryBrand): OemBatteryProfile = when (brand) {
        OemBatteryBrand.XIAOMI -> {
            val actionSteps = listOf(
                OemGuideStep(
                    id = "xiaomi_autostart",
                    title = "Otomatik Başlatma'yı (Autostart) Açın",
                    detail = "MIUI / HyperOS güvenlik ekranında ezan vakti için Arka Planda Otomatik Başlatma iznini etkinleştirin.",
                    buttonLabel = "Otomatik Başlatma",
                    actionType = OemStepActionType.AUTOSTART
                ),
                OemGuideStep(
                    id = "xiaomi_battery",
                    title = "Pil Tasarrufu: \"Kısıtlama Yok\"",
                    detail = "Uygulama Bilgileri → Pil tasarrufu bölümünden \"Kısıtlama yok\" seçeneğini işaretleyin.",
                    buttonLabel = "Pil Ayarını Aç",
                    actionType = OemStepActionType.BATTERY_SAVER
                ),
                OemGuideStep(
                    id = "xiaomi_lockscreen_popup",
                    title = "Kilit Ekranında & Arka Planda Açılır Pencere",
                    detail = "Diğer İzinler ekranında \"Kilit ekranında göster\" ve \"Arka planda çalışırken açılır pencereleri görüntüle\" izinlerini açın; vakit girince tam ekran alarm anında açılır.",
                    buttonLabel = "Diğer İzinleri Aç",
                    actionType = OemStepActionType.LOCK_SCREEN_POPUP
                ),
                OemGuideStep(
                    id = "xiaomi_lock",
                    title = "Son Uygulamalarda Kilitleyin (İsteğe Bağlı)",
                    detail = "Son kullanılan uygulamalar ekranında uygulamaya basılı tutup kilit simgesine dokunursanız bellek temizleyici ezanı kapatmaz.",
                    buttonLabel = null,
                    actionType = OemStepActionType.MANUAL_TIP
                )
            )
            OemBatteryProfile(
                brand = OemBatteryBrand.XIAOMI,
                displayName = "Xiaomi / Redmi / POCO",
                headline = "MIUI / HyperOS arka plan koruması önerilir",
                steps = actionSteps.map { it.detail },
                isAggressiveOem = true,
                actionSteps = actionSteps
            )
        }

        OemBatteryBrand.SAMSUNG -> {
            val actionSteps = listOf(
                OemGuideStep(
                    id = "samsung_unrestricted",
                    title = "Pil Kullanımını \"Kısıtlanmamış\" Yapın",
                    detail = "Uygulama Bilgileri → Pil menüsünden \"Kısıtlanmamış\" (Unrestricted) seçeneğini seçin.",
                    buttonLabel = "Uygulama Pili",
                    actionType = OemStepActionType.APP_INFO
                ),
                OemGuideStep(
                    id = "samsung_sleeping_apps",
                    title = "Uyku Modu Listesinden Çıkarın",
                    detail = "Cihaz Bakımı → Pil → Arka plan kullanım sınırları → \"Hiçbir zaman otomatik uyku moduna alınmayan uygulamalar\" listesine ekleyin.",
                    buttonLabel = "Cihaz Bakımı",
                    actionType = OemStepActionType.BATTERY_SAVER
                )
            )
            OemBatteryProfile(
                brand = OemBatteryBrand.SAMSUNG,
                displayName = "Samsung Galaxy (One UI)",
                headline = "One UI uyku modu koruması önerilir",
                steps = actionSteps.map { it.detail },
                isAggressiveOem = true,
                actionSteps = actionSteps
            )
        }

        OemBatteryBrand.HUAWEI -> {
            val actionSteps = listOf(
                OemGuideStep(
                    id = "huawei_app_launch",
                    title = "Uygulama Başlatmayı Manuel Yönetin",
                    detail = "Ayarlar → Pil → Uygulama başlatma bölümünde \"Otomatik yönet\"i kapatıp Otomatik başlatma ve Arka planda çalıştırma kutularını açın.",
                    buttonLabel = "Uygulama Başlatma",
                    actionType = OemStepActionType.AUTOSTART
                ),
                OemGuideStep(
                    id = "huawei_battery_ignore",
                    title = "Pil Optimizasyonuna İzin Verin",
                    detail = "Pil optimizasyonu listesinden ezan vakti için \"İzin verme\" (kısıtlama dışı) seçeneğini aktif tutun.",
                    buttonLabel = "Pil Ayarını Aç",
                    actionType = OemStepActionType.BATTERY_SAVER
                )
            )
            OemBatteryProfile(
                brand = OemBatteryBrand.HUAWEI,
                displayName = "Huawei / Honor",
                headline = "EMUI / MagicOS uygulama başlatma ayarı önerilir",
                steps = actionSteps.map { it.detail },
                isAggressiveOem = true,
                actionSteps = actionSteps
            )
        }

        OemBatteryBrand.OPPO_REALME_ONEPLUS -> {
            val actionSteps = listOf(
                OemGuideStep(
                    id = "oppo_autostart",
                    title = "Otomatik Başlatmaya İzin Verin",
                    detail = "ColorOS / OxygenOS Başlatma Yöneticisi üzerinden ezan vakti için Otomatik Başlatma iznini açın.",
                    buttonLabel = "Otomatik Başlatma",
                    actionType = OemStepActionType.AUTOSTART
                ),
                OemGuideStep(
                    id = "oppo_background",
                    title = "Arka Plan Etkinliğini Açın",
                    detail = "Uygulama Bilgileri → Pil kullanımı bölümünden \"Arka plan etkinliğine izin ver\" ve \"Ön plan etkinliği\" seçeneklerini açın.",
                    buttonLabel = "Uygulama Bilgileri",
                    actionType = OemStepActionType.APP_INFO
                )
            )
            OemBatteryProfile(
                brand = OemBatteryBrand.OPPO_REALME_ONEPLUS,
                displayName = "Oppo / Realme / OnePlus",
                headline = "ColorOS / OxygenOS pil izni önerilir",
                steps = actionSteps.map { it.detail },
                isAggressiveOem = true,
                actionSteps = actionSteps
            )
        }

        OemBatteryBrand.VIVO -> {
            val actionSteps = listOf(
                OemGuideStep(
                    id = "vivo_autostart",
                    title = "Otomatik Başlatma İzni Verin",
                    detail = "iManager / Uygulama Yöneticisi → Otomatik başlatma listesinde ezan vakti uygulamasını aktif edin.",
                    buttonLabel = "Otomatik Başlatma",
                    actionType = OemStepActionType.AUTOSTART
                ),
                OemGuideStep(
                    id = "vivo_high_bg",
                    title = "Yüksek Arka Plan Gücüne İzin Verin",
                    detail = "Uygulama Bilgileri → Pil bölümünde \"Kısıtlanmamış\" (Yüksek arka plan güç tüketimi) seçeneğini işaretleyin.",
                    buttonLabel = "Uygulama Bilgileri",
                    actionType = OemStepActionType.APP_INFO
                )
            )
            OemBatteryProfile(
                brand = OemBatteryBrand.VIVO,
                displayName = "Vivo / iQOO",
                headline = "FuntouchOS arka plan izni önerilir",
                steps = actionSteps.map { it.detail },
                isAggressiveOem = true,
                actionSteps = actionSteps
            )
        }

        OemBatteryBrand.GENERIC -> {
            val actionSteps = listOf(
                OemGuideStep(
                    id = "generic_battery",
                    title = "Pil Optimizasyonunu Kısıtlanmamış Yapın",
                    detail = "Pil ayarlarından ezan vakti uygulamasını \"Kısıtlanmamış\" yaparak telefon derin uykudayken bile tam vaktinde ezan çalmasını sağlayabilirsiniz.",
                    buttonLabel = "Pil Ayarını Aç",
                    actionType = OemStepActionType.BATTERY_SAVER
                ),
                OemGuideStep(
                    id = "generic_app_info",
                    title = "Arka Plan Kısıtlamasını Kontrol Edin",
                    detail = "Uygulama Bilgileri ekranında arka plan kullanımının kısıtlı olmadığından emin olun.",
                    buttonLabel = "Uygulama Bilgileri",
                    actionType = OemStepActionType.APP_INFO
                )
            )
            OemBatteryProfile(
                brand = OemBatteryBrand.GENERIC,
                displayName = "Android Pil Koruması",
                headline = "Standart Android pil optimizasyonu",
                steps = actionSteps.map { it.detail },
                isAggressiveOem = false,
                actionSteps = actionSteps
            )
        }
    }

    private const val REQUEST_CODE_HOST_SETTINGS = 4091

    /**
     * Launches a system/OEM settings [intent] directly inside our host Activity's task stack
     * whenever [context] resolves to an Activity (NEVER adding FLAG_ACTIVITY_NEW_TASK and binding
     * via startActivityForResult), so pressing the Back button or gesture after granting a
     * permission ALWAYS returns straight back to our app instead of exiting to the device home
     * screen (critical on Xiaomi MIUI/HyperOS and Android 14+).
     */
    @Suppress("DEPRECATION")
    fun launchInHostTask(context: Context, intent: Intent): Boolean {
        val activity = findHostActivity(context)
        if (activity != null) {
            intent.flags = intent.flags and
                Intent.FLAG_ACTIVITY_NEW_TASK.inv() and
                Intent.FLAG_ACTIVITY_CLEAR_TASK.inv() and
                Intent.FLAG_ACTIVITY_MULTIPLE_TASK.inv()
            return runCatching {
                activity.startActivityForResult(intent, REQUEST_CODE_HOST_SETTINGS)
                true
            }.recoverCatching {
                activity.startActivity(intent)
                true
            }.getOrDefault(false)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private tailrec fun findHostActivity(context: Context): android.app.Activity? = when (context) {
        is android.app.Activity -> context
        is android.content.ContextWrapper -> findHostActivity(context.baseContext)
        else -> null
    }

    /**
     * Opens the best matching OEM system settings screen for the requested [brand] and [actionType],
     * falling back seamlessly to standard Android battery optimization or App Details settings.
     */
    fun openOemStepSetting(
        context: Context,
        brand: OemBatteryBrand,
        actionType: OemStepActionType
    ): Boolean {
        val oemCandidates: List<Intent> = when (actionType) {
            OemStepActionType.AUTOSTART -> buildAutostartIntents(brand)
            OemStepActionType.BATTERY_SAVER -> buildOemBatteryIntents(context, brand)
            OemStepActionType.LOCK_SCREEN_POPUP -> buildLockScreenPopupIntents(context, brand)
            OemStepActionType.APP_INFO,
            OemStepActionType.MANUAL_TIP -> emptyList()
        }

        val pm = context.packageManager
        for (intent in oemCandidates) {
            val isExplicitComponent = intent.component != null
            val resolvable = isExplicitComponent || runCatching { pm.resolveActivity(intent, 0) != null }.getOrDefault(false)
            if (resolvable && launchInHostTask(context, intent)) {
                return true
            }
        }

        return when (actionType) {
            OemStepActionType.BATTERY_SAVER -> openBatteryOptimizationSettings(context)
            else -> openAppDetailsSettings(context)
        }
    }

    private fun buildAutostartIntents(brand: OemBatteryBrand): List<Intent> = when (brand) {
        OemBatteryBrand.XIAOMI -> listOf(
            componentIntent("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
        )
        OemBatteryBrand.HUAWEI -> listOf(
            componentIntent("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            componentIntent("com.huawei.systemmanager", "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity"),
            componentIntent("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity")
        )
        OemBatteryBrand.OPPO_REALME_ONEPLUS -> listOf(
            componentIntent("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            componentIntent("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
            componentIntent("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
            componentIntent("com.oneplus.security", "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity")
        )
        OemBatteryBrand.VIVO -> listOf(
            componentIntent("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
            componentIntent("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
            componentIntent("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager")
        )
        OemBatteryBrand.SAMSUNG,
        OemBatteryBrand.GENERIC -> emptyList()
    }

    private fun buildOemBatteryIntents(context: Context, brand: OemBatteryBrand): List<Intent> = when (brand) {
        OemBatteryBrand.XIAOMI -> listOf(
            componentIntent("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity").apply {
                putExtra("package_name", context.packageName)
                putExtra("package_label", "ezan vakti")
            }
        )
        OemBatteryBrand.SAMSUNG -> listOf(
            componentIntent("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"),
            componentIntent("com.samsung.android.sm", "com.samsung.android.sm.battery.ui.BatteryActivity")
        )
        OemBatteryBrand.HUAWEI -> listOf(
            componentIntent("com.huawei.systemmanager", "com.huawei.systemmanager.power.ui.HwPowerManagerActivity")
        )
        OemBatteryBrand.OPPO_REALME_ONEPLUS -> listOf(
            componentIntent("com.oplus.battery", "com.oplus.powermanager.fuelgaue.PowerUsageModelActivity"),
            componentIntent("com.coloros.oppoguardelf", "com.coloros.powermanager.fuelgaue.PowerUsageModelActivity")
        )
        OemBatteryBrand.VIVO,
        OemBatteryBrand.GENERIC -> emptyList()
    }

    private fun buildLockScreenPopupIntents(context: Context, brand: OemBatteryBrand): List<Intent> = when (brand) {
        OemBatteryBrand.XIAOMI -> listOf(
            Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                setClassName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.permissions.PermissionsEditorActivity"
                )
                putExtra("extra_pkgname", context.packageName)
            },
            Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                putExtra("extra_pkgname", context.packageName)
            }
        )
        else -> emptyList()
    }

    private fun componentIntent(pkg: String, cls: String): Intent =
        Intent().setComponent(ComponentName(pkg, cls))

    /**
     * Opens the system App Info / Battery Optimization screen cleanly without restricted permissions,
     * staying inside the host Activity task so Back returns directly to the app.
     */
    fun openBatteryOptimizationSettings(context: Context): Boolean {
        val candidates = listOf(
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        )
        for (intent in candidates) {
            if (launchInHostTask(context, intent)) return true
        }
        return false
    }

    /**
     * Opens Vakit's own App Details page directly (ideal on Samsung, Xiaomi, Oppo where
     * "Pil -> Kısıtlanmamış" & "Otomatik Başlatma" live right inside App Info).
     */
    fun openAppDetailsSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        return launchInHostTask(context, intent)
    }
}
