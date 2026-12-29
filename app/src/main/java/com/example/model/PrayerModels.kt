package com.example.model

import androidx.annotation.RawRes
import com.example.R

enum class PrayerType(
    val key: String,
    val turkishName: String,
    val defaultSoundId: String,
    val defaultAlertMode: AlertMode,
    val defaultReminderMinutes: Int
) {
    IMSAK("imsak", "İmsak", "ezan_saba", AlertMode.SOUND, 15),
    GUNES("gunes", "Güneş", "zil_doga", AlertMode.VIBRATE, 15),
    OGLE("ogle", "Öğle", "ezan_ussak", AlertMode.SOUND, 15),
    IKINDI("ikindi", "İkindi", "ezan_hicaz", AlertMode.SOUND, 15),
    AKSAM("aksam", "Akşam", "ezan_segah", AlertMode.SOUND, 15),
    YATSI("yatsi", "Yatsı", "ezan_hicaz", AlertMode.SOUND, 15);

    companion object {
        fun fromKey(key: String?): PrayerType =
            entries.firstOrNull { it.key == key } ?: IMSAK
    }
}

enum class AlertMode(val key: String, val label: String) {
    SOUND("sound", "Sesli"),
    VIBRATE("vibrate", "Titreşim"),
    SILENT("silent", "Sessiz");

    fun next(): AlertMode = when (this) {
        SOUND -> VIBRATE
        VIBRATE -> SILENT
        SILENT -> SOUND
    }

    companion object {
        fun fromKey(key: String?): AlertMode =
            entries.firstOrNull { it.key == key } ?: SOUND
    }
}

enum class ThemeMode(val key: String, val label: String) {
    DYNAMIC("dynamic", "Dinamik"),
    LIGHT("light", "Açık"),
    DARK("dark", "Koyu");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: DYNAMIC
    }
}

enum class PrayerDataSource(val key: String, val shortLabel: String) {
    DIYANET_OFFICIAL("diyanet_official", "Diyanet Resmi"),
    ALADHAN_DIYANET("aladhan_diyanet", "Diyanet Önbellek"),
    OFFLINE_BACKUP("offline_backup", "Çevrimdışı Yedek");

    companion object {
        fun fromKey(key: String?): PrayerDataSource =
            entries.firstOrNull { it.key == key } ?: OFFLINE_BACKUP
    }
}

enum class SoundCategory(val label: String) {
    MAKAM("Ezan Makamları"),
    CHIME("Zil ve Doğa Sesleri")
}

data class SoundOption(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: SoundCategory,
    @RawRes val rawResId: Int
)

object BuiltInSounds {
    val all: List<SoundOption> = listOf(
        SoundOption(
            id = "ezan_saba",
            title = "Sabah · Saba Makamı",
            subtitle = "Fecir ve sabah vaktine özel dingin ney motifi",
            category = SoundCategory.MAKAM,
            rawResId = R.raw.ezan_saba
        ),
        SoundOption(
            id = "ezan_hicaz",
            title = "Klasik · Hicaz Makamı",
            subtitle = "Geleneksel Türk ezanı makam ezgisi",
            category = SoundCategory.MAKAM,
            rawResId = R.raw.ezan_hicaz
        ),
        SoundOption(
            id = "ezan_ussak",
            title = "Öğle · Uşşak Makamı",
            subtitle = "Yumuşak ve huzurlu öğle vakti melodisi",
            category = SoundCategory.MAKAM,
            rawResId = R.raw.ezan_ussak
        ),
        SoundOption(
            id = "ezan_segah",
            title = "Akşam · Segah Makamı",
            subtitle = "Alacakaranlık için sıcak akşam makamı",
            category = SoundCategory.MAKAM,
            rawResId = R.raw.ezan_segah
        ),
        SoundOption(
            id = "zil_klasik",
            title = "Klasik Yumuşak Çan",
            subtitle = "Üçlü sıcak bronz çan uyarısı",
            category = SoundCategory.CHIME,
            rawResId = R.raw.zil_klasik
        ),
        SoundOption(
            id = "zil_billur",
            title = "Billur Bildirim",
            subtitle = "Kısa, berrak ve modern bildirim zili",
            category = SoundCategory.CHIME,
            rawResId = R.raw.zil_billur
        ),
        SoundOption(
            id = "zil_doga",
            title = "Seher Kuş Sesi",
            subtitle = "Hafif sabah kuş cıvıltısı ve arp tınısı",
            category = SoundCategory.CHIME,
            rawResId = R.raw.zil_doga
        )
    )

    fun findById(id: String?): SoundOption =
        all.firstOrNull { it.id == id } ?: all.first()
}

data class TurkishCity(
    val id: String,
    val plateCode: Int,
    val province: String,
    val district: String? = null,
    val latitude: Double,
    val longitude: Double,
    val elevationMeters: Double = 50.0,
    val diyanetSehirId: String? = null,
    val diyanetIlceId: String? = null,
    val locality: String? = null // Köy, Belde, Mahalle, Belediye adı
) {
    val displayName: String
        get() {
            val loc = locality?.takeIf { it.isNotBlank() }
            val dist = district?.takeIf {
                it.isNotBlank() &&
                    !it.equals("Merkez", ignoreCase = true) &&
                    !it.equals(province, ignoreCase = true)
            }
            return when {
                loc != null && dist != null -> "$loc · $dist"
                loc != null -> "$loc · $province"
                dist != null -> "$province · $dist"
                else -> province
            }
        }

    val fullRegionCaption: String
        get() {
            val loc = locality?.takeIf { it.isNotBlank() }
            val dist = district?.takeIf {
                it.isNotBlank() && !it.equals(province, ignoreCase = true)
            }
            return when {
                loc != null && dist != null -> "$province / $dist / $loc"
                loc != null -> "$province / $loc"
                dist != null -> "$province / $dist"
                else -> province
            }
        }

    val cacheKey: String
        get() = if (!diyanetIlceId.isNullOrBlank()) {
            "diyanet_$diyanetIlceId"
        } else {
            val distKey = district?.lowercase(java.util.Locale.US)?.replace(" ", "_") ?: "merkez"
            "${id}_$distKey"
        }
}

data class DistrictOption(
    val ilceId: String?,
    val sehirId: String?,
    val name: String,
    val province: TurkishCity
)

enum class LocalityKind(val key: String, val badgeLabel: String) {
    CENTER("center", "İlçe Merkezi"),
    VILLAGE("village", "Köy"),
    TOWN("town", "Belde"),
    NEIGHBORHOOD("neighborhood", "Mahalle");

    companion object {
        fun fromKey(key: String?): LocalityKind =
            entries.firstOrNull { it.key == key } ?: VILLAGE
    }
}

data class LocalityOption(
    val id: String,
    val name: String,
    val kind: LocalityKind,
    val district: DistrictOption,
    val latitude: Double? = null,
    val longitude: Double? = null
)

data class PlaceSearchResult(
    val id: String,
    val title: String,
    val subtitle: String,
    val badgeLabel: String,
    val province: TurkishCity,
    val districtName: String?,
    val localityName: String?,
    val latitude: Double,
    val longitude: Double,
    val isProvinceDrilldown: Boolean = false,
    val isDistrictDrilldown: Boolean = false
)

data class DailyPrayerTimes(
    val dateIso: String,
    val cityId: String,
    val gregorianDisplay: String,
    val hijriDisplay: String,
    val imsak: String,
    val gunes: String,
    val ogle: String,
    val ikindi: String,
    val aksam: String,
    val yatsi: String,
    val isOnlineSynced: Boolean = false,
    val dataSource: PrayerDataSource = if (isOnlineSynced) PrayerDataSource.DIYANET_OFFICIAL else PrayerDataSource.OFFLINE_BACKUP
) {
    fun timeFor(type: PrayerType): String = when (type) {
        PrayerType.IMSAK -> imsak
        PrayerType.GUNES -> gunes
        PrayerType.OGLE -> ogle
        PrayerType.IKINDI -> ikindi
        PrayerType.AKSAM -> aksam
        PrayerType.YATSI -> yatsi
    }

    fun orderedEntries(): List<Pair<PrayerType, String>> = listOf(
        PrayerType.IMSAK to imsak,
        PrayerType.GUNES to gunes,
        PrayerType.OGLE to ogle,
        PrayerType.IKINDI to ikindi,
        PrayerType.AKSAM to aksam,
        PrayerType.YATSI to yatsi
    )
}

data class PrayerAlertConfig(
    val prayerType: PrayerType,
    val alertMode: AlertMode = prayerType.defaultAlertMode,
    val soundId: String = prayerType.defaultSoundId,
    val customRingtoneUri: String? = null,
    val customRingtoneName: String? = null,
    val preReminderMinutes: Int = prayerType.defaultReminderMinutes
) {
    val effectiveSoundLabel: String
        get() = when (alertMode) {
            AlertMode.SILENT -> "Sessiz"
            AlertMode.VIBRATE -> "Yalnızca Titreşim"
            AlertMode.SOUND -> customRingtoneName?.takeIf { it.isNotBlank() }
                ?: BuiltInSounds.findById(soundId).title
        }
}

data class UserPreferences(
    val hasCompletedSetup: Boolean = false,
    val selectedCityId: String = "34-istanbul",
    val selectedProvinceName: String = "İstanbul",
    val selectedDistrictName: String = "İstanbul",
    val selectedLocalityName: String? = null,
    val selectedLatitude: Double? = null,
    val selectedLongitude: Double? = null,
    val selectedSehirId: String? = "539",
    val selectedIlceId: String? = "9541",
    val themeMode: ThemeMode = ThemeMode.DYNAMIC,
    val elderlyReadingMode: Boolean = false,
    val ezanVolumePercent: Int = 85,
    val useAlarmAudioStream: Boolean = false,
    val useAlarmClockForPrayers: Boolean = true,
    val pauseEzanDuringCall: Boolean = true,
    val silenceEzanOnFlip: Boolean = true,
    val silenceEzanOnVolumeKey: Boolean = true,
    val backgroundAutoRefreshEnabled: Boolean = true,
    val lastBackgroundSyncMillis: Long = 0L,
    val temkinOffsetMinutes: Int = 0,
    val autoSilentEnabled: Boolean = false,
    val autoSilentDurationMinutes: Int = 15,
    val preReminderEnabled: Boolean = true,
    val defaultPreReminderMinutes: Int = 15,
    val fridayReminderEnabled: Boolean = true,
    val fridayReminderMinutes: Int = 30,
    val fridayAutoSilentEnabled: Boolean = false,
    val fridayAutoSilentDurationMinutes: Int = 45,
    val alertConfigs: Map<PrayerType, PrayerAlertConfig> = PrayerType.entries.associateWith {
        PrayerAlertConfig(prayerType = it)
    }
) {
    companion object {
        val AUTO_SILENT_DURATIONS: List<Int> = listOf(10, 15, 20, 30)
        val PRE_REMINDER_OPTIONS: List<Int> = listOf(30, 20, 15, 10, 5, 3)
        val FRIDAY_REMINDER_OPTIONS: List<Int> = listOf(60, 45, 30, 20, 15)
        val FRIDAY_SILENT_DURATIONS: List<Int> = listOf(30, 45, 60, 75)
        const val EZAN_VOLUME_MIN: Int = 15
        const val EZAN_VOLUME_MAX: Int = 100
    }
    fun resolveSelectedCity(baseCity: TurkishCity): TurkishCity {
        val cleanDistrict = selectedDistrictName.takeIf {
            it.isNotBlank() && !it.equals(selectedProvinceName, ignoreCase = true)
        }
        val cleanLocality = selectedLocalityName?.takeIf { it.isNotBlank() }
        return baseCity.copy(
            province = selectedProvinceName.ifBlank { baseCity.province },
            district = cleanDistrict,
            locality = cleanLocality,
            latitude = selectedLatitude ?: baseCity.latitude,
            longitude = selectedLongitude ?: baseCity.longitude,
            diyanetSehirId = selectedSehirId ?: baseCity.diyanetSehirId,
            diyanetIlceId = selectedIlceId ?: baseCity.diyanetIlceId
        )
    }
}

data class ReligiousHoliday(
    val name: String,
    val hijriDisplay: String,
    val gregorianIso: String,
    val gregorianDisplay: String,
    val daysRemaining: Int,
    val description: String
)

data class NextPrayerCountdown(
    val currentPeriod: PrayerType,
    val nextPrayer: PrayerType,
    val nextPrayerTime: String,
    val remainingHours: Int,
    val remainingMinutes: Int,
    val remainingSeconds: Int,
    val periodProgress: Float
) {
    val formattedCountdown: String
        get() = String.format(
            java.util.Locale.US,
            "%02d:%02d:%02d",
            remainingHours.coerceAtLeast(0),
            remainingMinutes.coerceAtLeast(0),
            remainingSeconds.coerceAtLeast(0)
        )
}
