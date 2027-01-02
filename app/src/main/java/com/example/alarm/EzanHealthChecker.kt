package com.example.alarm

import android.media.AudioManager
import com.example.model.AlertMode
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.ui.VakitUiState

enum class EzanHealthStatus {
    READY,
    ATTENTION,
    CRITICAL
}

enum class EzanHealthSeverity {
    OK,
    WARNING,
    CRITICAL
}

enum class EzanHealthAction {
    REQUEST_NOTIFICATIONS,
    REQUEST_EXACT_ALARM,
    OPEN_BATTERY_SETTINGS,
    REQUEST_FULL_SCREEN_INTENT,
    ENABLE_ALARM_STREAM,
    UNMUTE_TODAY,
    SYNC_30_DAYS,
    OPEN_SOUND_SETTINGS,
    OPEN_ALARM_CHANNEL_SETTINGS
}

data class EzanHealthCheckItem(
    val id: String,
    val title: String,
    val detail: String,
    val severity: EzanHealthSeverity,
    val action: EzanHealthAction? = null,
    val actionLabel: String? = null
)

data class EzanHealthReport(
    val status: EzanHealthStatus,
    val scorePercent: Int,
    val headline: String,
    val summary: String,
    val checks: List<EzanHealthCheckItem>
) {
    val okCount: Int
        get() = checks.count { it.severity == EzanHealthSeverity.OK }

    val issueItems: List<EzanHealthCheckItem>
        get() = checks.filter { it.severity != EzanHealthSeverity.OK }

    val okItems: List<EzanHealthCheckItem>
        get() = checks.filter { it.severity == EzanHealthSeverity.OK }

    val criticalCount: Int
        get() = checks.count { it.severity == EzanHealthSeverity.CRITICAL }

    val warningCount: Int
        get() = checks.count { it.severity == EzanHealthSeverity.WARNING }
}

/**
 * Pure, honest real-device diagnostic engine that inspects permissions, OEM battery restrictions,
 * live ringer/DND mode vs Alarm Audio Stream, mute states, lock-screen permission, and offline cache
 * to answer one question clearly: "Ezan gerçekten çalacak mı?"
 */
object EzanHealthChecker {

    fun evaluate(state: VakitUiState): EzanHealthReport {
        val prefs = state.preferences
        val oem = state.oemBatteryProfile
        val checks = mutableListOf<EzanHealthCheckItem>()

        // 1. Notification permission
        if (!state.hasNotificationPermission) {
            checks += EzanHealthCheckItem(
                id = "notifications",
                title = "Bildirim İzni Kapalı",
                detail = "İzin verilmeden vakit uyarıları ve ezan sesi çalışamaz.",
                severity = EzanHealthSeverity.CRITICAL,
                action = EzanHealthAction.REQUEST_NOTIFICATIONS,
                actionLabel = "İzin Ver"
            )
        } else {
            checks += EzanHealthCheckItem(
                id = "notifications",
                title = "Bildirim İzni",
                detail = "Vakit bildirimleri açık.",
                severity = EzanHealthSeverity.OK
            )
        }

        // 1b. Alarm notification channel specifically blocked or muted in OS settings (B-14)
        if (state.hasNotificationPermission && state.isAlarmChannelBlocked) {
            checks += EzanHealthCheckItem(
                id = "alarm_channel_blocked",
                title = "Ezan Bildirim Kanalı Kapalı",
                detail = "Android kanal ayarlarından ezan bildirimi kapatılmış veya susturulmuş. Vakit alarmları görünmeyebilir.",
                severity = EzanHealthSeverity.CRITICAL,
                action = EzanHealthAction.OPEN_ALARM_CHANNEL_SETTINGS,
                actionLabel = "Kanalı Aç"
            )
        }

        // 2. Exact Alarm permission
        if (!state.canScheduleExactAlarms) {
            checks += EzanHealthCheckItem(
                id = "exact_alarm",
                title = "Tam Zamanlı Alarm Kapalı",
                detail = "Android ezanı dakikasında çalamaz; gecikme yaşanabilir.",
                severity = EzanHealthSeverity.CRITICAL,
                action = EzanHealthAction.REQUEST_EXACT_ALARM,
                actionLabel = "İzni Aç"
            )
        } else {
            checks += EzanHealthCheckItem(
                id = "exact_alarm",
                title = "Tam Zamanlı Alarm",
                detail = "Vakit alarmları dakikasında tetiklenir.",
                severity = EzanHealthSeverity.OK
            )
        }

        // 3. Battery optimization & aggressive OEM protection
        if (!state.isIgnoringBatteryOptimizations) {
            val detailText = if (oem.isAggressiveOem) {
                "${oem.displayName} cihazlarda pil kısıtlaması arka plandaki ezanı susturabilir."
            } else {
                "Pil tasarrufu arka plandaki ezan alarmlarını geciktirebilir."
            }
            checks += EzanHealthCheckItem(
                id = "battery",
                title = if (oem.isAggressiveOem) "${oem.displayName} Pil Kısıtlaması" else "Pil Kısıtlaması Açık",
                detail = detailText,
                severity = EzanHealthSeverity.WARNING,
                action = EzanHealthAction.OPEN_BATTERY_SETTINGS,
                actionLabel = "Kaldır"
            )
        } else {
            checks += EzanHealthCheckItem(
                id = "battery",
                title = "Pil & Arka Plan",
                detail = "Arka plan kısıtlaması kapalı.",
                severity = EzanHealthSeverity.OK
            )
        }

        // 4. Real-time ringer / DND mode vs Alarm Audio Stream
        if (!prefs.useAlarmAudioStream) {
            when {
                state.deviceRingerMode == AudioManager.RINGER_MODE_SILENT -> {
                    checks += EzanHealthCheckItem(
                        id = "ringer_stream",
                        title = "Telefon Sessizde · Ezan Çıkmayabilir",
                        detail = "\"Telefon Sessizdeyken de Çal\" kapalı olduğu için telefon sessizdeyken ezan çalmaz.",
                        severity = EzanHealthSeverity.WARNING,
                        action = EzanHealthAction.ENABLE_ALARM_STREAM,
                        actionLabel = "Aç"
                    )
                }

                state.deviceRingerMode == AudioManager.RINGER_MODE_VIBRATE -> {
                    checks += EzanHealthCheckItem(
                        id = "ringer_stream",
                        title = "Telefon Titreşimde · Ezan Sesi Çıkmaz",
                        detail = "Titreşim modundayken de ezanı duymak için \"Telefon Sessizdeyken de Çal\" ayarını açabilirsin.",
                        severity = EzanHealthSeverity.WARNING,
                        action = EzanHealthAction.ENABLE_ALARM_STREAM,
                        actionLabel = "Aç"
                    )
                }

                state.isDeviceDndActive -> {
                    checks += EzanHealthCheckItem(
                        id = "ringer_stream",
                        title = "Rahatsız Etme Modu Açık",
                        detail = "Rahatsız Etme bildirim seslerini kesebilir. \"Telefon Sessizdeyken de Çal\" bunu aşar.",
                        severity = EzanHealthSeverity.WARNING,
                        action = EzanHealthAction.ENABLE_ALARM_STREAM,
                        actionLabel = "Aç"
                    )
                }

                else -> {
                    checks += EzanHealthCheckItem(
                        id = "ringer_stream",
                        title = "Ses Modu Uyumu",
                        detail = "Telefon normal ses modunda; vakit sesi çalar.",
                        severity = EzanHealthSeverity.OK
                    )
                }
            }
        } else {
            checks += EzanHealthCheckItem(
                id = "ringer_stream",
                title = "Sessiz Modda da Çalar",
                detail = "Telefon sessizde veya Rahatsız Etme modunda olsa bile ezan duyulur.",
                severity = EzanHealthSeverity.OK
            )
            if (state.isAlarmVolumeZero) {
                checks += EzanHealthCheckItem(
                    id = "alarm_volume_zero",
                    title = "Cihaz Alarm Sesi %0",
                    detail = "Telefonun sistem alarm ses düzeyi sıfırda. Ezanı duyabilmek için alarm sesini yükseltin.",
                    severity = EzanHealthSeverity.WARNING,
                    action = EzanHealthAction.OPEN_SOUND_SETTINGS,
                    actionLabel = "Ses Ayarı"
                )
            }
        }

        if (state.isPowerSaveModeActive) {
            checks += EzanHealthCheckItem(
                id = "power_save_mode",
                title = "Cihaz Pil Tasarrufu Açık",
                detail = "Sistem pil tasarrufu aktifken tam ekran alarm gecikebilir. Ezan Vakti için kısıtlamasız pil iznini koruyun.",
                severity = EzanHealthSeverity.WARNING,
                action = EzanHealthAction.OPEN_BATTERY_SETTINGS,
                actionLabel = "Pil Ayarı"
            )
        }

        // 5. App-level silence / mute today check
        val activeOnTimeCount = PrayerType.entries.count { type ->
            val cfg = prefs.alertConfigs[type] ?: PrayerAlertConfig(type)
            cfg.alertMode != AlertMode.SILENT
        }
        val activePreCount = PrayerType.entries.count { type ->
            val cfg = prefs.alertConfigs[type] ?: PrayerAlertConfig(type)
            cfg.isPreReminderActive(prefs.preReminderEnabled)
        }
        when {
            state.isMutedToday -> {
                checks += EzanHealthCheckItem(
                    id = "app_silence",
                    title = "Bugünlük Sustur Açık",
                    detail = "Bugün için tüm vakit sesleri kapalı. Yarın otomatik açılır.",
                    severity = EzanHealthSeverity.WARNING,
                    action = EzanHealthAction.UNMUTE_TODAY,
                    actionLabel = "Sesi Aç"
                )
            }

            state.preferences.isTimedMuteActive() -> {
                val badge = state.preferences.activeMuteShortBadge(state.todayIso) ?: "Geçici sessiz"
                checks += EzanHealthCheckItem(
                    id = "app_silence",
                    title = "Geçici Susturma Açık ($badge)",
                    detail = "Süre dolunca tüm vakit sesleri otomatik devam eder.",
                    severity = EzanHealthSeverity.WARNING,
                    action = EzanHealthAction.UNMUTE_TODAY,
                    actionLabel = "Sesi Aç"
                )
            }

            activeOnTimeCount == 0 && activePreCount == 0 -> {
                checks += EzanHealthCheckItem(
                    id = "app_silence",
                    title = "Tüm Vakit Uyarıları Kapalı",
                    detail = "Hiçbir vakit için ses veya titreşim seçili değil.",
                    severity = EzanHealthSeverity.WARNING,
                    action = EzanHealthAction.OPEN_SOUND_SETTINGS,
                    actionLabel = "Sesleri Aç"
                )
            }

            else -> {
                checks += EzanHealthCheckItem(
                    id = "app_silence",
                    title = "Vakit Uyarıları",
                    detail = "$activeOnTimeCount/6 vakit için uyarı aktif.",
                    severity = EzanHealthSeverity.OK
                )
            }
        }

        // 6. Lock-screen Full-Screen Silence check (only warned when feature is enabled)
        if (prefs.fullScreenSilenceEnabled && !state.canUseFullScreenIntent) {
            checks += EzanHealthCheckItem(
                id = "lock_screen",
                title = "Kilit Ekranı Sustur İzni Eksik",
                detail = "Kilit ekranında büyük Sustur ekranı için izin gerekiyor.",
                severity = EzanHealthSeverity.WARNING,
                action = EzanHealthAction.REQUEST_FULL_SCREEN_INTENT,
                actionLabel = "İzni Aç"
            )
        } else {
            checks += EzanHealthCheckItem(
                id = "lock_screen",
                title = "Kilit Ekranı Sustur",
                detail = if (prefs.fullScreenSilenceEnabled) {
                    "Kilit ekranında büyük Sustur ekranı hazır."
                } else {
                    "Standart bildirim modu seçili."
                },
                severity = EzanHealthSeverity.OK
            )
        }

        // 7. Offline timetable cache readiness
        val cachedDays = state.cachedOfflineDaysCount
        if (cachedDays < 7) {
            checks += EzanHealthCheckItem(
                id = "offline_cache",
                title = "Çevrimdışı Önbellek Az ($cachedDays gün)",
                detail = "İnternetsiz günlerde de resmi vakitler için 30 günü indir.",
                severity = EzanHealthSeverity.WARNING,
                action = EzanHealthAction.SYNC_30_DAYS,
                actionLabel = "30 Günü İndir"
            )
        } else {
            checks += EzanHealthCheckItem(
                id = "offline_cache",
                title = "Çevrimdışı Vakitler",
                detail = "$cachedDays günlük vakit cihazda kayıtlı.",
                severity = EzanHealthSeverity.OK
            )
        }

        val okCount = checks.count { it.severity == EzanHealthSeverity.OK }
        val criticalCount = checks.count { it.severity == EzanHealthSeverity.CRITICAL }
        val warningCount = checks.count { it.severity == EzanHealthSeverity.WARNING }
        val scorePercent = if (checks.isEmpty()) 100 else ((okCount * 100) / checks.size).coerceIn(0, 100)

        val status = when {
            criticalCount > 0 -> EzanHealthStatus.CRITICAL
            warningCount > 0 -> EzanHealthStatus.ATTENTION
            else -> EzanHealthStatus.READY
        }

        val headline = when (status) {
            EzanHealthStatus.READY -> "Ezan Tamamen Hazır"
            EzanHealthStatus.ATTENTION -> "Dikkat Gereken $warningCount Nokta"
            EzanHealthStatus.CRITICAL -> "Ezan Çalmayabilir"
        }

        val summary = when (status) {
            EzanHealthStatus.READY -> "Tüm izinler, ses kanalı ve çevrimdışı vakitler sorunsuz."
            EzanHealthStatus.ATTENTION -> "Aşağıdaki uyarıları tek dokunuşla düzeltebilirsin."
            EzanHealthStatus.CRITICAL -> "$criticalCount kritik izin eksik; hemen izin ver."
        }

        return EzanHealthReport(
            status = status,
            scorePercent = scorePercent,
            headline = headline,
            summary = summary,
            checks = checks
        )
    }
}
