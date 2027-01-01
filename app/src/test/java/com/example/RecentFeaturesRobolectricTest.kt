package com.example

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import androidx.room.Room
import com.example.alarm.LiveCountdownNotificationHelper
import com.example.audio.ActiveEzanPlayback
import com.example.audio.EzanAudioFocusPlayer
import com.example.audio.EzanStopReason
import com.example.data.PrayerRepository
import com.example.data.TurkeyCitiesData
import com.example.data.local.CachedPrayerTimeEntity
import com.example.data.local.VakitDatabase
import com.example.data.remote.AlAdhanApiService
import com.example.data.remote.AlAdhanCalendarResponse
import com.example.data.remote.DiyanetEzanVaktiApi
import com.example.data.remote.DiyanetIlceDto
import com.example.data.remote.DiyanetSehirDto
import com.example.data.remote.DiyanetVakitDto
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.PrayerDataSource
import com.example.model.PrayerType
import com.example.model.UserPreferences
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecentFeaturesRobolectricTest {

    private lateinit var db: VakitDatabase
    private lateinit var repository: PrayerRepository

    private val stubDiyanetApi = object : DiyanetEzanVaktiApi {
        override suspend fun getTurkeyProvinces(): List<DiyanetSehirDto> = emptyList()
        override suspend fun getDistricts(sehirId: String): List<DiyanetIlceDto> = emptyList()
        override suspend fun getPrayerTimes(ilceId: String): List<DiyanetVakitDto> = emptyList()
    }

    private val stubAlAdhanApi = object : AlAdhanApiService {
        override suspend fun getMonthlyCalendar(
            year: Int,
            month: Int,
            latitude: Double,
            longitude: Double,
            method: Int
        ): AlAdhanCalendarResponse = AlAdhanCalendarResponse(code = 200, data = emptyList())
    }

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, VakitDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PrayerRepository(
            dao = db.prayerTimeDao(),
            diyanetApi = stubDiyanetApi,
            alAdhanApi = stubAlAdhanApi,
            retryDelayFn = {},
            monthlyPaceDelayMs = 0L
        )
        EzanAudioFocusPlayer.stop(EzanStopReason.REPLACED_OR_RESET)
    }

    @After
    fun tearDown() {
        EzanAudioFocusPlayer.stop(EzanStopReason.REPLACED_OR_RESET)
        db.close()
    }

    @Test
    fun `clearOfficial30DayCache and clearAnnualCache delete their respective datasets independently`() = runBlocking {
        val dao = db.prayerTimeDao()
        val city = TurkeyCitiesData.defaultCity
        val entity30 = CachedPrayerTimeEntity(
            cityId = city.cacheKey,
            dateIso = "2026-05-01",
            gregorianDisplay = "1 Mayıs 2026",
            hijriDisplay = "14 Zilkade 1447",
            imsak = "04:10",
            gunes = "05:50",
            ogle = "13:05",
            ikindi = "16:50",
            aksam = "20:05",
            yatsi = "21:40",
            isOnlineSynced = true,
            source = PrayerDataSource.DIYANET_OFFICIAL.key,
            updatedAtMillis = 1_000L
        )
        val entityAnnual = entity30.copy(
            dateIso = "2026-09-15",
            source = PrayerDataSource.ALADHAN_DIYANET.key
        )
        dao.upsertAll(listOf(entity30, entityAnnual))
        assertNotNull(dao.getByDate(city.cacheKey, "2026-05-01"))
        assertNotNull(dao.getByDate(city.cacheKey, "2026-09-15"))

        // Delete 30-day official Diyanet rows only -> annual stays intact
        val deleted30 = repository.clearOfficial30DayCache()
        assertEquals(1, deleted30)
        assertNull(dao.getByDate(city.cacheKey, "2026-05-01"))
        assertNotNull(dao.getByDate(city.cacheKey, "2026-09-15"))

        // Re-insert 30-day row and delete annual rows only -> 30-day stays intact
        dao.upsertAll(listOf(entity30))
        val deletedAnnual = repository.clearAnnualCache()
        assertEquals(1, deletedAnnual)
        assertNotNull(dao.getByDate(city.cacheKey, "2026-05-01"))
        assertNull(dao.getByDate(city.cacheKey, "2026-09-15"))
    }

    @Test
    fun `power key press silences active ezan when enabled and ignores when disabled`() {
        val infoEnabled = ActiveEzanPlayback(
            prayerType = PrayerType.AKSAM,
            title = "Akşam Vakti",
            subtitle = "İstanbul",
            timeDisplay = "19:45",
            soundLabel = "Klasik Ezan",
            notificationId = 101,
            silenceOnPowerKeyEnabled = true
        )
        EzanAudioFocusPlayer.simulatePlaybackForTest(
            silenceOnPowerKey = true,
            playbackInfo = infoEnabled
        )
        assertNotNull(EzanAudioFocusPlayer.activePlayback.value)

        EzanAudioFocusPlayer.onPowerKeyPressedForTest()
        assertNull(EzanAudioFocusPlayer.activePlayback.value)
        assertEquals(EzanStopReason.POWER_KEY, EzanAudioFocusPlayer.lastStopReason.value)

        // When disabled, pressing power key must NOT stop playback
        EzanAudioFocusPlayer.simulatePlaybackForTest(
            silenceOnPowerKey = false,
            playbackInfo = infoEnabled.copy(silenceOnPowerKeyEnabled = false)
        )
        EzanAudioFocusPlayer.onPowerKeyPressedForTest()
        assertNotNull(EzanAudioFocusPlayer.activePlayback.value)
    }

    @Test
    fun `live notification pin-to-top defaults true and sets top sortKey when enabled`() {
        val app = RuntimeEnvironment.getApplication()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val defaults = UserPreferences()
        assertTrue(defaults.liveNotificationPinToTop)
        assertTrue(defaults.silenceEzanOnPowerKey)

        val city = TurkeyCitiesData.defaultCity
        val today = DiyanetPrayerCalculator.calculateDay(city, 2026, 5, 1)
        val tomorrow = DiyanetPrayerCalculator.calculateDay(city, 2026, 5, 2)

        val postedPinned = LiveCountdownNotificationHelper.syncNotification(
            context = app,
            prefs = defaults.copy(
                liveCountdownNotificationEnabled = true,
                liveNotificationPinToTop = true
            ),
            today = today,
            tomorrow = tomorrow
        )
        assertTrue(postedPinned)
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = Shadows.shadowOf(nm)
        val pinnedNotif = shadowNm.getNotification(LiveCountdownNotificationHelper.NOTIFICATION_ID_LIVE_COUNTDOWN)
        assertNotNull(pinnedNotif)
        assertEquals("0000", pinnedNotif.sortKey)

        val postedUnpinned = LiveCountdownNotificationHelper.syncNotification(
            context = app,
            prefs = defaults.copy(
                liveCountdownNotificationEnabled = true,
                liveNotificationPinToTop = false
            ),
            today = today,
            tomorrow = tomorrow
        )
        assertTrue(postedUnpinned)
        val unpinnedNotif = shadowNm.getNotification(LiveCountdownNotificationHelper.NOTIFICATION_ID_LIVE_COUNTDOWN)
        assertNotNull(unpinnedNotif)
        assertNull(unpinnedNotif.sortKey)
    }
}
