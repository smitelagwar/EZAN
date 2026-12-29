package com.example.alarm

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import java.util.Locale

enum class OemBatteryBrand {
    XIAOMI,
    SAMSUNG,
    HUAWEI,
    OPPO_REALME_ONEPLUS,
    VIVO,
    GENERIC
}

data class OemBatteryProfile(
    val brand: OemBatteryBrand,
    val displayName: String,
    val headline: String,
    val steps: List<String>,
    val isAggressiveOem: Boolean
)

/**
 * Play-Policy compliant battery health & OEM guidance helper.
 * - Uses zero restricted permissions (NEVER declares REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).
 * - Checks real-time exemption status via PowerManager.isIgnoringBatteryOptimizations().
 * - Opens standard Android system battery / app-details settings screens with graceful fallback.
 */
object BatteryHealthHelper {

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(PowerManager::class.java) ?: return true
        return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }
            .getOrDefault(true)
    }

    fun detectCurrentOemProfile(): OemBatteryProfile =
        detectOemBatteryProfile(Build.MANUFACTURER, Build.BRAND)

    fun detectOemBatteryProfile(manufacturer: String?, brand: String?): OemBatteryProfile {
        val combined = "${manufacturer.orEmpty()} ${brand.orEmpty()}".lowercase(Locale.US)
        return when {
            combined.contains("xiaomi") ||
                combined.contains("redmi") ||
                combined.contains("poco") -> OemBatteryProfile(
                brand = OemBatteryBrand.XIAOMI,
                displayName = "Xiaomi / Redmi / POCO",
                headline = "MIUI / HyperOS arka plan koruması önerilir",
                steps = listOf(
                    "Pil tasarrufu menüsünden Vakit için \"Kısıtlama yok\" seçeneğini işaretleyin.",
                    "Uygulama bilgilerinde \"Otomatik başlatma\" (Autostart) seçeneğini açın.",
                    "Son uygulamalar ekranında Vakit kartını kilitleyebilirsiniz (isteğe bağlı)."
                ),
                isAggressiveOem = true
            )

            combined.contains("samsung") -> OemBatteryProfile(
                brand = OemBatteryBrand.SAMSUNG,
                displayName = "Samsung Galaxy (One UI)",
                headline = "One UI uyku modu koruması önerilir",
                steps = listOf(
                    "Uygulama Bilgileri → Pil menüsünden \"Kısıtlanmamış\" seçeneğini seçin.",
                    "Cihaz Bakımı → Pil → Arka plan kullanım sınırları kısmında Vakit'in uyku listesinde olmadığından emin olun."
                ),
                isAggressiveOem = true
            )

            combined.contains("huawei") || combined.contains("honor") -> OemBatteryProfile(
                brand = OemBatteryBrand.HUAWEI,
                displayName = "Huawei / Honor",
                headline = "EMUI / MagicOS uygulama başlatma ayarı önerilir",
                steps = listOf(
                    "Ayarlar → Pil → Uygulama başlatma bölümünde Vakit için \"Otomatik yönet\"i kapatın.",
                    "Açılan pencerede Otomatik başlatma ve Arka planda çalıştırma seçeneklerini etkinleştirin."
                ),
                isAggressiveOem = true
            )

            combined.contains("oppo") ||
                combined.contains("realme") ||
                combined.contains("oneplus") -> OemBatteryProfile(
                brand = OemBatteryBrand.OPPO_REALME_ONEPLUS,
                displayName = "Oppo / Realme / OnePlus",
                headline = "ColorOS / OxygenOS pil izni önerilir",
                steps = listOf(
                    "Uygulama Bilgileri → Pil kullanımı bölümünden \"Arka plan etkinliğine izin ver\"i açın.",
                    "Varsa \"Otomatik başlatmaya izin ver\" seçeneğini etkinleştirin."
                ),
                isAggressiveOem = true
            )

            combined.contains("vivo") || combined.contains("iqoo") -> OemBatteryProfile(
                brand = OemBatteryBrand.VIVO,
                displayName = "Vivo / iQOO",
                headline = "FuntouchOS arka plan izni önerilir",
                steps = listOf(
                    "Uygulama Bilgileri → Pil bölümünde \"Kısıtlanmamış\" (Yüksek arka plan güç tüketimi) seçeneğini açın.",
                    "Otomatik başlatma listesinde Vakit'e izin verin."
                ),
                isAggressiveOem = true
            )

            else -> OemBatteryProfile(
                brand = OemBatteryBrand.GENERIC,
                displayName = "Android Pil Koruması",
                headline = "Standart Android pil optimizasyonu",
                steps = listOf(
                    "Pil ayarlarından Vakit uygulamasını \"Kısıtlanmamış\" olarak ayarlayarak derin uykuda bile anında ezan çalmasını garanti altına alabilirsiniz."
                ),
                isAggressiveOem = false
            )
        }
    }

    /**
     * Opens the system App Info / Battery Optimization screen cleanly without restricted permissions.
     */
    fun openBatteryOptimizationSettings(context: Context): Boolean {
        val candidates = listOf(
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        for (intent in candidates) {
            val launched = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launched) return true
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
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
