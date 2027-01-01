package com.example

import android.Manifest
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.os.StrictMode
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.BatteryHealthHelper
import com.example.alarm.LiveCountdownNotificationHelper
import com.example.alarm.OemBatteryBrand
import com.example.alarm.OemStepActionType
import com.example.alarm.PrayerAlarmReceiver
import com.example.alarm.PrayerAlarmScheduler
import com.example.data.PrayerRepository
import com.example.data.TurkeyCitiesData
import com.example.data.TurkeyDistrictsCatalog
import com.example.data.remote.SharedHttpClient
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.DailyPrayerTimes
import com.example.model.LiveNotificationStyle
import com.example.model.PrayerType
import com.example.model.UserPreferences
import com.example.sensor.QiblaCompassManager
import com.example.ui.screens.computeSafeSignedQiblaDiff
import com.example.util.DevicePerformanceProfile
import com.example.widget.VakitWidgetProvider
import com.example.widget.WidgetAtmosphereRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StabilityAndPerformanceRegressionTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        DevicePerformanceProfile.resetCacheForTest()
    }

    @Test
    fun `copySafeRotationVector clamps 5-element OEM vector to 4 and rejects short or non-finite values`() {
        val out = FloatArray(4)
        // Samsung / Xiaomi / MediaTek 5-element rotation vector (x, y, z, w, headingAccuracy)
        val oem5 = floatArrayOf(0.1f, 0.2f, 0.3f, 0.9f, 0.05f)
        assertEquals(4, QiblaCompassManager.copySafeRotationVector(oem5, out))
        assertEquals(0.1f, out[0], 1e-5f)
        assertEquals(0.9f, out[3], 1e-5f)

        // 3-element vector
        val vec3 = floatArrayOf(0.2f, 0.4f, 0.6f)
        assertEquals(3, QiblaCompassManager.copySafeRotationVector(vec3, out))

        // Short vector (< 3)
        assertEquals(0, QiblaCompassManager.copySafeRotationVector(floatArrayOf(0.1f, 0.2f), out))

        // Non-finite values (NaN / Infinity)
        assertEquals(0, QiblaCompassManager.copySafeRotationVector(floatArrayOf(Float.NaN, 0f, 0f, 1f), out))
        assertEquals(0, QiblaCompassManager.copySafeRotationVector(floatArrayOf(0f, Float.POSITIVE_INFINITY, 0f, 1f), out))
    }

    @Test
    fun `copySafeVec3 rejects short and non-finite sensor arrays`() {
        val out = FloatArray(3)
        assertTrue(QiblaCompassManager.copySafeVec3(floatArrayOf(0.1f, -9.8f, 0.2f), out))
        assertEquals(-9.8f, out[1], 1e-5f)

        assertFalse(QiblaCompassManager.copySafeVec3(floatArrayOf(1f, 2f), out))
        assertFalse(QiblaCompassManager.copySafeVec3(floatArrayOf(1f, Float.NaN, 3f), out))
        assertFalse(QiblaCompassManager.copySafeVec3(floatArrayOf(1f, 2f, Float.NEGATIVE_INFINITY), out))
    }

    @Test
    fun `computeSafeSignedQiblaDiff never returns NaN or Infinity and wraps shortest angle`() {
        // NaN / Infinity inputs must never crash roundToInt()
        val nanDiff = computeSafeSignedQiblaDiff(Float.NaN, 151.5f)
        assertTrue(nanDiff.isFinite())
        nanDiff.roundToInt()

        val infDiff = computeSafeSignedQiblaDiff(Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)
        assertTrue(infDiff.isFinite())
        assertEquals(0, infDiff.roundToInt())

        // Shortest wrap-around angles
        assertEquals(15f, computeSafeSignedQiblaDiff(135f, 150f), 1e-4f)
        assertEquals(-20f, computeSafeSignedQiblaDiff(10f, 350f), 1e-4f)
        assertEquals(20f, computeSafeSignedQiblaDiff(350f, 10f), 1e-4f)
    }

    @Test
    fun `3GB budget Android device automatically receives lightweight mode while 4GB stays full quality`() {
        val budget3Gb = DevicePerformanceProfile.evaluate(
            sdkInt = 33,
            isLowRamDevice = false,
            totalRamMb = 3_072L,
            maxHeapMb = 256L,
            cpuCores = 8
        )
        assertTrue("3GB RAM phones should auto-enable lightweight mode", budget3Gb.autoRecommendsLightweight)

        val midRange4Gb = DevicePerformanceProfile.evaluate(
            sdkInt = 33,
            isLowRamDevice = false,
            totalRamMb = 4_096L,
            maxHeapMb = 256L,
            cpuCores = 8
        )
        assertFalse("4GB RAM modern phones should keep Full Quality", midRange4Gb.autoRecommendsLightweight)
    }

    @Test
    @Config(sdk = [33])
    fun `Android 13 live countdown notification posts cleanly with promoted flag enabled and PROGRESS style`() {
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val today = sampleDay("2027-01-01")
        val tomorrow = sampleDay("2027-01-02")
        val now = Calendar.getInstance(TimeZone.getTimeZone("Europe/Istanbul")).apply {
            set(2027, Calendar.JANUARY, 1, 14, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val prefs = UserPreferences(
            liveCountdownNotificationEnabled = true,
            liveNotificationStyle = LiveNotificationStyle.PROGRESS,
            liveNotificationPromotedEnabled = true,
            liveNotificationShowOnLockScreen = true,
            liveNotificationPinToTop = true
        )
        assertFalse(LiveCountdownNotificationHelper.supportsAndroid16LiveUpdates())
        val posted = LiveCountdownNotificationHelper.syncNotification(
            context = context,
            prefs = prefs,
            today = today,
            tomorrow = tomorrow,
            now = now
        )
        assertTrue("Android 13 live countdown must post cleanly without Android 16 ProgressStyle APIs", posted)
    }

    @Test
    fun `widget renderer reuses predecoded skyline safely across tiers without recycling caller bitmap`() {
        val skyline = WidgetAtmosphereRenderer.decodeCompactSkyline(context, 420)
        try {
            val hero1 = WidgetAtmosphereRenderer.renderHeroBackground(
                context = context,
                period = PrayerType.AKSAM,
                progress = 0.55f,
                widthPx = 360,
                heightPx = 150,
                cornerRadiusPx = 28f,
                drawCelestialArc = true,
                lightweightMode = false,
                predecodedSkyline = skyline
            )
            assertNotNull(hero1)
            assertEquals(360, hero1.width)
            if (skyline != null) {
                assertFalse("Pre-decoded skyline must remain unrecycled for subsequent tiers", skyline.isRecycled)
            }
            hero1.recycle()

            val hero2 = WidgetAtmosphereRenderer.renderHeroBackground(
                context = context,
                period = PrayerType.IMSAK,
                progress = 0.25f,
                widthPx = 360,
                heightPx = 150,
                cornerRadiusPx = 28f,
                drawCelestialArc = false,
                lightweightMode = true,
                predecodedSkyline = skyline
            )
            assertNotNull(hero2)
            assertTrue("Lightweight bitmap should be smaller than full size", hero2.width < 360)
            hero2.recycle()
        } finally {
            skyline?.recycle()
        }
    }

    @Test
    fun `onTrimMemory and SharedHttpClient evictIdleConnections never perform network IO on main thread`() {
        val originalPolicy = StrictMode.getThreadPolicy()
        try {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectNetwork()
                    .penaltyDeathOnNetwork()
                    .build()
            )
            // Force client initialization then evict from main thread under strict penaltyDeathOnNetwork
            SharedHttpClient.initialize(context)
            assertNotNull(SharedHttpClient.baseClient)
            SharedHttpClient.evictIdleConnections()
            val app = context as? VakitApplication
            app?.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
            app?.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
        } finally {
            StrictMode.setThreadPolicy(originalPolicy)
        }
    }

    @Test
    fun `evaluateDeliveryFreshness rejects 1-minute early alarm so 55-minute ezan never rings at 54`() {
        val targetMillis = 1_800_000_000_000L // exact :55:00
        // 1 minute early (:54:00) MUST be rejected as SKIP_STALE_EARLY
        assertEquals(
            PrayerAlarmReceiver.AlarmDeliveryDecision.SKIP_STALE_EARLY,
            PrayerAlarmReceiver.evaluateDeliveryFreshness(
                scheduledTriggerMillis = targetMillis,
                nowMillis = targetMillis - 60_000L
            )
        )
        // 10 seconds early (:54:50) MUST also be rejected as SKIP_STALE_EARLY
        assertEquals(
            PrayerAlarmReceiver.AlarmDeliveryDecision.SKIP_STALE_EARLY,
            PrayerAlarmReceiver.evaluateDeliveryFreshness(
                scheduledTriggerMillis = targetMillis,
                nowMillis = targetMillis - 10_000L
            )
        )
        // 3 seconds early (OEM AlarmManager jitter) is accepted for precision wait to :00
        assertEquals(
            PrayerAlarmReceiver.AlarmDeliveryDecision.FIRE_ON_TIME,
            PrayerAlarmReceiver.evaluateDeliveryFreshness(
                scheduledTriggerMillis = targetMillis,
                nowMillis = targetMillis - 3_000L
            )
        )
        // Exact & within +2 min late grace remain FIRE_ON_TIME
        assertEquals(
            PrayerAlarmReceiver.AlarmDeliveryDecision.FIRE_ON_TIME,
            PrayerAlarmReceiver.evaluateDeliveryFreshness(
                scheduledTriggerMillis = targetMillis,
                nowMillis = targetMillis
            )
        )
        assertEquals(
            PrayerAlarmReceiver.AlarmDeliveryDecision.FIRE_ON_TIME,
            PrayerAlarmReceiver.evaluateDeliveryFreshness(
                scheduledTriggerMillis = targetMillis,
                nowMillis = targetMillis + 120_000L
            )
        )
        // 3 minutes late is skipped
        assertEquals(
            PrayerAlarmReceiver.AlarmDeliveryDecision.SKIP_STALE_LATE,
            PrayerAlarmReceiver.evaluateDeliveryFreshness(
                scheduledTriggerMillis = targetMillis,
                nowMillis = targetMillis + 180_000L
            )
        )
    }

    @Test
    fun `offline empty diyanetEntries leaves outer district ilceId null instead of stamping province center`() {
        val istanbul = TurkeyCitiesData.findById("34-istanbul")
        val offlineDistricts = TurkeyDistrictsCatalog.normalizeDistrictsForProvince(
            province = istanbul,
            diyanetEntries = emptyList(),
            sehirId = istanbul.diyanetSehirId
        )
        val silivriOffline = offlineDistricts.first { it.name == "Silivri" }
        assertNull(
            "Offline Silivri must keep ilceId=null so online sync resolves Silivri's real Diyanet ID",
            silivriOffline.ilceId
        )

        // When Diyanet API DOES return entries, explicit outer districts match their own ID
        // while inner metropolitan districts inherit Istanbul center ID
        val onlineDistricts = TurkeyDistrictsCatalog.normalizeDistrictsForProvince(
            province = istanbul,
            diyanetEntries = listOf("9541" to "İSTANBUL", "9545" to "SİLİVRİ"),
            sehirId = "539"
        )
        assertEquals("9545", onlineDistricts.first { it.name == "Silivri" }.ilceId)
        assertEquals("9541", onlineDistricts.first { it.name == "Kadıköy" }.ilceId)
    }

    @Test
    fun `Xiaomi OEM reliability guide includes lock-screen and background popup permission step`() {
        val xiaomi = BatteryHealthHelper.profileForBrand(OemBatteryBrand.XIAOMI)
        val popupStep = xiaomi.actionSteps.firstOrNull { it.id == "xiaomi_lockscreen_popup" }
        assertNotNull("Xiaomi guide must include lock-screen/popup permission step", popupStep)
        assertEquals(OemStepActionType.LOCK_SCREEN_POPUP, popupStep!!.actionType)
    }

    @Test
    fun `DiyanetPrayerCalculator handles NaN and Infinity coordinates without crashing roundToInt`() {
        val bearing = DiyanetPrayerCalculator.calculateQiblaBearing(Double.NaN, Double.POSITIVE_INFINITY)
        assertTrue(bearing.isFinite())
        assertEquals(0, DiyanetPrayerCalculator.distanceToKaabaKm(Double.NaN, 29.0))
        assertEquals(0, DiyanetPrayerCalculator.distanceToKaabaKm(41.0, Double.NEGATIVE_INFINITY))
        assertEquals("K", DiyanetPrayerCalculator.cardinalDirectionTurkish(Double.NaN))
        assertEquals("K", DiyanetPrayerCalculator.cardinalDirectionTurkish(Double.POSITIVE_INFINITY))
    }

    @Test
    fun `PrayerAlarmScheduler triggerMillisFor rejects malformed times instead of scheduling midnight`() {
        val baseCal = Calendar.getInstance(TimeZone.getTimeZone("Europe/Istanbul")).apply {
            set(2027, Calendar.JANUARY, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        assertEquals(0L, PrayerAlarmScheduler.triggerMillisFor(baseCal, "--:--"))
        assertEquals(0L, PrayerAlarmScheduler.triggerMillisFor(baseCal, ""))
        assertEquals(0L, PrayerAlarmScheduler.triggerMillisFor(baseCal, "25:99"))
        assertEquals(0L, PrayerAlarmScheduler.triggerMillisFor(baseCal, "12:60"))

        val valid5 = PrayerAlarmScheduler.triggerMillisFor(baseCal, "05:12")
        val valid4 = PrayerAlarmScheduler.triggerMillisFor(baseCal, "5:12")
        assertTrue(valid5 > baseCal.timeInMillis)
        assertEquals(valid5, valid4)
    }

    @Test
    fun `PrayerRepository sanitizeTime formats single-digit hours and falls back on malformed API strings`() {
        val app = context as VakitApplication
        val repo: PrayerRepository = app.container.prayerRepository
        assertEquals("05:12", repo.sanitizeTime("5:12", "06:00"))
        assertEquals("05:12", repo.sanitizeTime("05:12 (+03)", "06:00"))
        assertEquals("17:55", repo.sanitizeTime("17:55", "18:00"))
        assertEquals("06:48", repo.sanitizeTime("--:--", "06:48"))
        assertEquals("06:48", repo.sanitizeTime("", "06:48"))
        assertEquals("19:22", repo.sanitizeTime("25:99", "19:22"))
    }

    @Test
    fun `widget progress bar and pin helper handle edge dimensions and unsupported launchers safely`() {
        val bar = WidgetAtmosphereRenderer.renderProgressBarBitmap(
            period = PrayerType.OGLE,
            progress = 0.5f,
            widthPx = 10,
            heightPx = 2
        )
        assertNotNull(bar)
        assertTrue(bar.width >= 80 && bar.height >= 6)
        bar.recycle()

        // Must never throw even in Robolectric / OEM launchers without pin support
        VakitWidgetProvider.requestPinWidget(context)
    }

    private fun sampleDay(iso: String) = DailyPrayerTimes(
        cityId = "34-istanbul",
        dateIso = iso,
        gregorianDisplay = "1 Ocak 2027 Cuma",
        hijriDisplay = "22 Recep 1448",
        imsak = "06:48",
        gunes = "08:22",
        ogle = "13:13",
        ikindi = "15:39",
        aksam = "17:55",
        yatsi = "19:22",
        isOnlineSynced = true
    )
}
