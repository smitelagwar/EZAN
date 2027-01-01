package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.LiveCountdownNotificationHelper
import com.example.alarm.PrayerAlarmReceiver
import com.example.data.remote.SharedHttpClient
import com.example.model.DailyPrayerTimes
import com.example.model.LiveNotificationStyle
import com.example.model.PerformanceMode
import com.example.model.PrayerType
import com.example.model.UserPreferences
import com.example.util.DevicePerformanceProfile
import com.example.widget.VakitWidgetProvider
import com.example.widget.WidgetAtmosphereRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
class LegacyAndDualTierCompatTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        PrayerAlarmReceiver.clearDispatchHistoryForTest()
        DevicePerformanceProfile.resetCacheForTest()
    }

    @Test
    @Config(sdk = [24])
    fun `API 23 alarm dispatch deduplication prunes stale entries without Java 8 removeIf crash`() {
        val baseTime = 1_700_000_000_000L
        // Fill past the 32-entry pruning threshold so iterator cleanup executes on API 23
        for (i in 0 until 40) {
            val claimed = PrayerAlarmReceiver.tryClaimDispatch(
                dateIso = "2027-01-01",
                firedKey = "key_$i",
                nowMillis = baseTime + i * 1_000L
            )
            assertTrue("Expected initial claim $i to succeed", claimed)
        }
        // Duplicate within 10-minute window must still be rejected
        assertFalse(
            PrayerAlarmReceiver.tryClaimDispatch(
                dateIso = "2027-01-01",
                firedKey = "key_39",
                nowMillis = baseTime + 45_000L
            )
        )
        // Entry after the 10-minute window triggers pruning of stale keys and succeeds cleanly
        assertTrue(
            PrayerAlarmReceiver.tryClaimDispatch(
                dateIso = "2027-01-01",
                firedKey = "key_0",
                nowMillis = baseTime + 20 * 60_000L
            )
        )
    }

    @Test
    @Config(sdk = [24])
    fun `API 23 live countdown notification syncs all styles without chronometer crash`() {
        val today = sampleDay("2027-01-01")
        val tomorrow = sampleDay("2027-01-02")
        val now = Calendar.getInstance(TimeZone.getTimeZone("Europe/Istanbul")).apply {
            set(2027, Calendar.JANUARY, 1, 14, 10, 0)
            set(Calendar.MILLISECOND, 0)
        }

        for (style in LiveNotificationStyle.entries) {
            val prefs = UserPreferences(
                liveCountdownNotificationEnabled = true,
                liveNotificationStyle = style,
                liveNotificationShowOnLockScreen = true,
                liveNotificationPinToTop = true
            )
            val posted = LiveCountdownNotificationHelper.syncNotification(
                context = context,
                prefs = prefs,
                today = today,
                tomorrow = tomorrow,
                now = now
            )
            assertTrue("Expected live notification to post on API 23 for style $style", posted)
        }

        assertEquals("2 sa 15 dk", LiveCountdownNotificationHelper.formatLegacyCountdownText(2 * 3_600_000L + 15 * 60_000L))
        assertEquals("45 dk", LiveCountdownNotificationHelper.formatLegacyCountdownText(45 * 60_000L))
        assertEquals("< 1 dk", LiveCountdownNotificationHelper.formatLegacyCountdownText(0L))
    }

    @Test
    @Config(sdk = [24])
    fun `API 23 widget legacy countdown formatting and transition alarm scheduling succeed safely`() {
        assertEquals("1 sa 05 dk", VakitWidgetProvider.formatLegacyCountdown(65 * 60_000L))
        assertEquals("12 dk", VakitWidgetProvider.formatLegacyCountdown(12 * 60_000L))
        // Must not throw on API 23
        VakitWidgetProvider.scheduleNextTransitionAlarm(context, 45 * 60_000L)
    }

    @Test
    @Config(sdk = [34])
    fun `dual-tier hardware profiler keeps modern devices on Full Quality and legacy devices on Lightweight`() {
        val flagship = DevicePerformanceProfile.evaluate(
            sdkInt = 35,
            isLowRamDevice = false,
            totalRamMb = 8_192L,
            maxHeapMb = 512L,
            cpuCores = 8
        )
        assertFalse("Modern flagship must stay on Full Modern Quality", flagship.autoRecommendsLightweight)
        assertFalse(DevicePerformanceProfile.resolveLightweightMode(PerformanceMode.AUTO, flagship))
        assertTrue(DevicePerformanceProfile.resolveLightweightMode(PerformanceMode.LIGHTWEIGHT, flagship))
        assertFalse(DevicePerformanceProfile.resolveLightweightMode(PerformanceMode.FULL_QUALITY, flagship))

        val midRangeModern = DevicePerformanceProfile.evaluate(
            sdkInt = 30,
            isLowRamDevice = false,
            totalRamMb = 4_096L,
            maxHeapMb = 256L,
            cpuCores = 4
        )
        assertFalse("4GB Android 11 phone must keep Full Modern Quality", midRangeModern.autoRecommendsLightweight)

        val android6Phone = DevicePerformanceProfile.evaluate(
            sdkInt = 23,
            isLowRamDevice = false,
            totalRamMb = 2_048L,
            maxHeapMb = 128L,
            cpuCores = 4
        )
        assertTrue("Android 6.0 device must auto-enable Lightweight Mode", android6Phone.autoRecommendsLightweight)
        assertTrue(DevicePerformanceProfile.resolveLightweightMode(PerformanceMode.AUTO, android6Phone))
        assertFalse(
            "User override FULL_QUALITY must be honored even on legacy device",
            DevicePerformanceProfile.resolveLightweightMode(PerformanceMode.FULL_QUALITY, android6Phone)
        )

        val androidGoDevice = DevicePerformanceProfile.evaluate(
            sdkInt = 33,
            isLowRamDevice = true,
            totalRamMb = 3_072L,
            maxHeapMb = 256L,
            cpuCores = 4
        )
        assertTrue("Android Go low-RAM device must auto-enable Lightweight Mode", androidGoDevice.autoRecommendsLightweight)
    }

    @Test
    @Config(sdk = [34])
    fun `widget renderer preserves full resolution on modern tier and reduces bitmap footprint on lightweight tier`() {
        val fullBmp = WidgetAtmosphereRenderer.renderHeroBackground(
            context = context,
            period = PrayerType.AKSAM,
            progress = 0.55f,
            widthPx = 260,
            heightPx = 162,
            cornerRadiusPx = 16f,
            drawCelestialArc = true,
            lightweightMode = false
        )
        val lightBmp = WidgetAtmosphereRenderer.renderHeroBackground(
            context = context,
            period = PrayerType.AKSAM,
            progress = 0.55f,
            widthPx = 260,
            heightPx = 162,
            cornerRadiusPx = 16f,
            drawCelestialArc = true,
            lightweightMode = true
        )

        assertEquals(260, fullBmp.width)
        assertEquals(162, fullBmp.height)
        assertTrue("Lightweight bitmap must be smaller than modern full-res bitmap", lightBmp.width < fullBmp.width)
        assertTrue("Lightweight bitmap height must be smaller than modern full-res bitmap", lightBmp.height < fullBmp.height)
        assertTrue("Lightweight pixel count must save >= 35% memory", lightBmp.width * lightBmp.height <= (fullBmp.width * fullBmp.height * 0.65).toInt())

        fullBmp.recycle()
        lightBmp.recycle()
    }

    @Test
    @Config(sdk = [24])
    fun `shared HTTP pool reuses one ConnectionPool and Dispatcher and bundles valid ISRG Root X1 CA`() {
        SharedHttpClient.initialize(context)
        val clientA = SharedHttpClient.newBuilder().build()
        val clientB = SharedHttpClient.newBuilder().build()

        assertSame("All API clients must share one ConnectionPool", clientA.connectionPool, clientB.connectionPool)
        assertSame("All API clients must share one Dispatcher", clientA.dispatcher, clientB.dispatcher)

        val cert = context.resources.openRawResource(R.raw.isrg_root_x1).use { stream ->
            CertificateFactory.getInstance("X.509").generateCertificate(stream) as X509Certificate
        }
        assertNotNull(cert)
        assertTrue(
            "Bundled CA must be ISRG Root X1",
            cert.subjectX500Principal.name.contains("ISRG Root X1")
        )
    }

    private fun sampleDay(dateIso: String) = DailyPrayerTimes(
        cityId = "34-istanbul",
        dateIso = dateIso,
        gregorianDisplay = "1 Ocak 2027 Cuma",
        hijriDisplay = "22 Recep 1448",
        imsak = "06:48",
        gunes = "08:23",
        ogle = "13:15",
        ikindi = "15:39",
        aksam = "17:58",
        yatsi = "19:27",
        isOnlineSynced = true
    )
}
