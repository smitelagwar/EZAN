package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.PrayerRepository
import com.example.data.TurkeyCitiesData
import com.example.data.local.CachedPrayerTimeEntity
import com.example.data.local.VakitDatabase
import com.example.data.remote.AlAdhanApiService
import com.example.data.remote.AlAdhanCalendarResponse
import com.example.data.remote.AlAdhanDateWrapper
import com.example.data.remote.AlAdhanDayData
import com.example.data.remote.AlAdhanGregorian
import com.example.data.remote.AlAdhanTimings
import com.example.data.remote.ApiRetryPolicy
import com.example.data.remote.DiyanetEzanVaktiApi
import com.example.data.remote.DiyanetIlceDto
import com.example.data.remote.DiyanetSehirDto
import com.example.data.remote.DiyanetVakitDto
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.AnnualSyncProgress
import com.example.model.PrayerDataSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.HttpException
import retrofit2.Response
import java.io.File
import java.io.IOException
import java.util.Calendar
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfflineCacheReliabilityRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: VakitDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, VakitDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `switching cities immediately deletes previous city cache rows`() = runBlocking {
        val istanbul = TurkeyCitiesData.findById("34-istanbul")
        val ankara = TurkeyCitiesData.findById("06-ankara")
        val today = todayCal()
        val todayIso = calToIso(today)

        val repo = PrayerRepository(
            dao = db.prayerTimeDao(),
            diyanetApi = FakeDiyanetApi(today),
            alAdhanApi = FakeAlAdhanApi(),
            retryDelayFn = {},
            monthlyPaceDelayMs = 0L
        )

        // Sync Istanbul first
        val (enrichedIst, istRes) = repo.resolveAndSyncAtLeast30Days(istanbul, pruneOtherCities = true)
        assertTrue(istRes.isSuccess)
        assertNotNull(db.prayerTimeDao().getByDate(enrichedIst.cacheKey, todayIso))

        // Now switch to Ankara -> Istanbul rows MUST be immediately deleted
        val (enrichedAnk, ankRes) = repo.resolveAndSyncAtLeast30Days(ankara, pruneOtherCities = true)
        assertTrue(ankRes.isSuccess)
        assertNull(
            "Previous city cache rows must be deleted immediately on city switch",
            db.prayerTimeDao().getByDate(enrichedIst.cacheKey, todayIso)
        )
        assertNotNull(db.prayerTimeDao().getByDate(enrichedAnk.cacheKey, todayIso))
        assertEquals(1, db.prayerTimeDao().observeDistinctCachedCitiesCount().first())
    }

    @Test
    fun `rolling 7-day cleanup deletes strictly older days while preserving last 7 days and future`() = runBlocking {
        val city = TurkeyCitiesData.findById("istanbul")
        val now = todayCal()
        val old10Days = shiftedIso(now, -10)
        val keep5Days = shiftedIso(now, -5)
        val todayIso = shiftedIso(now, 0)
        val future15Days = shiftedIso(now, 15)

        db.prayerTimeDao().upsertAll(
            listOf(old10Days, keep5Days, todayIso, future15Days).map { iso ->
                sampleEntity(city.cacheKey, iso, PrayerDataSource.DIYANET_OFFICIAL.key)
            }
        )

        val repo = PrayerRepository(
            dao = db.prayerTimeDao(),
            diyanetApi = FakeDiyanetApi(now),
            alAdhanApi = FakeAlAdhanApi(),
            retryDelayFn = {},
            monthlyPaceDelayMs = 0L
        )
        val pruned = repo.pruneExpiredDays(keepRecentDays = 7, nowCal = now)

        assertEquals(1, pruned)
        assertNull("10-day-old row should be pruned", db.prayerTimeDao().getByDate(city.cacheKey, old10Days))
        assertNotNull("5-day-old row should be kept", db.prayerTimeDao().getByDate(city.cacheKey, keep5Days))
        assertNotNull("Today should be kept", db.prayerTimeDao().getByDate(city.cacheKey, todayIso))
        assertNotNull("Future day should be kept", db.prayerTimeDao().getByDate(city.cacheKey, future15Days))
    }

    @Test
    fun `hybrid upgrade replaces AlAdhan days with Official Diyanet and never downgrades Official back`() = runBlocking {
        val city = TurkeyCitiesData.findById("istanbul")
        val now = todayCal()
        val todayIso = calToIso(now)

        // Seed today as ALADHAN_DIYANET estimate with slightly different imsak
        db.prayerTimeDao().upsertAll(
            listOf(
                sampleEntity(
                    cityKey = city.cacheKey,
                    dateIso = todayIso,
                    source = PrayerDataSource.ALADHAN_DIYANET.key,
                    imsak = "04:55"
                )
            )
        )

        val repo = PrayerRepository(
            dao = db.prayerTimeDao(),
            diyanetApi = FakeDiyanetApi(now, officialImsak = "04:51"),
            alAdhanApi = FakeAlAdhanApi(alAdhanImsak = "04:59"),
            retryDelayFn = {},
            monthlyPaceDelayMs = 0L
        )

        // 1) Official 30-day sync MUST upgrade ALADHAN_DIYANET -> DIYANET_OFFICIAL
        val syncResult = repo.syncAtLeast30DaysForLocation(city)
        assertTrue(syncResult.isSuccess)
        val upgraded = db.prayerTimeDao().getByDate(city.cacheKey, todayIso)
        assertNotNull(upgraded)
        assertEquals(PrayerDataSource.DIYANET_OFFICIAL.key, upgraded!!.source)
        assertEquals("04:51", upgraded.imsak)

        // 2) Subsequent annual AlAdhan pass MUST NOT downgrade DIYANET_OFFICIAL back to ALADHAN_DIYANET
        val (_, annualRes) = repo.syncAnnualDiyanetCache(city, monthsAhead = 3)
        assertTrue(annualRes.isSuccess)
        val afterAnnual = db.prayerTimeDao().getByDate(city.cacheKey, todayIso)
        assertEquals(PrayerDataSource.DIYANET_OFFICIAL.key, afterAnnual!!.source)
        assertEquals("04:51", afterAnnual.imsak)

        // 3) Diagnostics must accurately split official vs annual estimate days
        val diag = repo.observeCacheDiagnostics(city, todayIso).first()
        assertTrue("Official Diyanet days should be >= 28", diag.officialDiyanetDays >= 28)
        assertTrue("Annual AlAdhan estimate days should be > 0", diag.annualEstimateDays > 0)
        assertEquals(diag.officialDiyanetDays + diag.annualEstimateDays, diag.totalUpcomingDays)
        assertTrue("Estimated storage bytes should be positive", diag.estimatedStorageBytes > 0L)
    }

    @Test
    fun `annual download reports month progress and preserves already downloaded months on cancel`() = runBlocking {
        val city = TurkeyCitiesData.findById("istanbul")
        val now = todayCal()
        val todayIso = calToIso(now)
        val progressEvents = mutableListOf<AnnualSyncProgress>()

        val repo = PrayerRepository(
            dao = db.prayerTimeDao(),
            diyanetApi = FakeDiyanetApi(now),
            alAdhanApi = FakeAlAdhanApi(),
            retryDelayFn = {},
            monthlyPaceDelayMs = 0L
        )

        var cancelledCaught = false
        val job = launch {
            try {
                repo.syncAnnualDiyanetCache(
                    city = city,
                    monthsAhead = 6,
                    onProgress = { progress ->
                        progressEvents.add(progress)
                        if (progress.completedSteps >= 3) {
                            throw CancellationException("User cancelled")
                        }
                    }
                )
            } catch (_: CancellationException) {
                cancelledCaught = true
            }
        }
        job.join()

        assertTrue("Cancel should propagate cleanly", cancelledCaught)
        assertTrue("Progress callbacks should be emitted", progressEvents.size >= 3)
        val preserved = db.prayerTimeDao().countUpcomingSyncedDays(city.cacheKey, todayIso)
        assertTrue("Already downloaded days must be preserved after cancel", preserved >= 28)
    }

    @Test
    fun `ApiRetryPolicy retries HTTP 429 with Retry-After and IOException, fails fast on 404`() = runBlocking {
        // 1) HTTP 429 with Retry-After: 2 -> waits 2000ms and succeeds
        var attempts429 = 0
        val delays429 = mutableListOf<Long>()
        val result429 = ApiRetryPolicy.executeWithRetry(
            maxAttempts = 3,
            initialDelayMs = 300L,
            delayFn = { delays429.add(it) }
        ) {
            attempts429++
            if (attempts429 == 1) {
                val raw = okhttp3.Response.Builder()
                    .request(okhttp3.Request.Builder().url("https://api.aladhan.com/test").build())
                    .protocol(okhttp3.Protocol.HTTP_1_1)
                    .code(429)
                    .message("Too Many Requests")
                    .headers(Headers.headersOf("Retry-After", "2"))
                    .build()
                throw HttpException(Response.error<String>("{}".toResponseBody("application/json".toMediaType()), raw))
            }
            "ok"
        }
        assertEquals("ok", result429)
        assertEquals(2, attempts429)
        assertEquals(listOf(2_000L), delays429)

        // 2) Transient IOException retries and succeeds
        var attemptsIo = 0
        val resultIo = ApiRetryPolicy.executeWithRetry(maxAttempts = 3, delayFn = {}) {
            attemptsIo++
            if (attemptsIo < 3) throw IOException("Temporary socket drop")
            42
        }
        assertEquals(42, resultIo)
        assertEquals(3, attemptsIo)

        // 3) HTTP 404 fails immediately (1 attempt)
        var attempts404 = 0
        var threw404 = false
        try {
            ApiRetryPolicy.executeWithRetry(maxAttempts = 3, delayFn = {}) {
                attempts404++
                val body = "not found".toResponseBody("text/plain".toMediaType())
                throw HttpException(Response.error<String>(404, body))
            }
        } catch (e: HttpException) {
            threw404 = e.code() == 404
        }
        assertTrue(threw404)
        assertEquals(1, attempts404)
    }

    @Test
    fun `VakitDatabase MIGRATION_3_4 preserves all downloaded prayer rows without data loss`() = runBlocking {
        val dbName = "migration_test_v3_to_v4.db"
        val dbFile: File = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        dbFile.delete()

        // Create authentic v3 schema manually and seed a downloaded prayer row
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { raw ->
            raw.version = 3
            raw.execSQL(
                """
                CREATE TABLE `cached_prayer_times` (
                    `cityId` TEXT NOT NULL,
                    `dateIso` TEXT NOT NULL,
                    `gregorianDisplay` TEXT NOT NULL,
                    `hijriDisplay` TEXT NOT NULL,
                    `imsak` TEXT NOT NULL,
                    `gunes` TEXT NOT NULL,
                    `ogle` TEXT NOT NULL,
                    `ikindi` TEXT NOT NULL,
                    `aksam` TEXT NOT NULL,
                    `yatsi` TEXT NOT NULL,
                    `isOnlineSynced` INTEGER NOT NULL,
                    `source` TEXT NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    PRIMARY KEY(`cityId`, `dateIso`)
                )
                """.trimIndent()
            )
            raw.execSQL(
                """
                CREATE TABLE `diyanet_provinces` (
                    `sehirId` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `normalizedName` TEXT NOT NULL,
                    PRIMARY KEY(`sehirId`)
                )
                """.trimIndent()
            )
            raw.execSQL(
                """
                CREATE TABLE `diyanet_districts` (
                    `ilceId` TEXT NOT NULL,
                    `sehirId` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `normalizedName` TEXT NOT NULL,
                    PRIMARY KEY(`ilceId`)
                )
                """.trimIndent()
            )
            raw.execSQL(
                """
                CREATE TABLE `turkey_localities` (
                    `plateCode` INTEGER NOT NULL,
                    `districtNorm` TEXT NOT NULL,
                    `districtDisplayName` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `normalizedName` TEXT NOT NULL,
                    `kind` TEXT NOT NULL,
                    `latitude` REAL,
                    `longitude` REAL,
                    PRIMARY KEY(`plateCode`, `districtNorm`, `normalizedName`, `kind`)
                )
                """.trimIndent()
            )
            raw.execSQL(
                """
                INSERT INTO `cached_prayer_times` VALUES (
                    'diyanet_9541', '2027-03-15', '15 Mart 2027', '7 Şevval 1448',
                    '05:40', '07:05', '13:18', '16:35', '19:18', '20:38',
                    1, 'diyanet_official', 1760000000000
                )
                """.trimIndent()
            )
        }

        // Open via Room v4 with MIGRATION_3_4 and verify data is 100% preserved
        val migratedDb = Room.databaseBuilder(context, VakitDatabase::class.java, dbName)
            .addMigrations(VakitDatabase.MIGRATION_3_4)
            .allowMainThreadQueries()
            .build()
        try {
            val preserved = migratedDb.prayerTimeDao().getByDate("diyanet_9541", "2027-03-15")
            assertNotNull("Migration 3->4 must preserve downloaded prayer times", preserved)
            assertEquals("05:40", preserved!!.imsak)
            assertEquals(PrayerDataSource.DIYANET_OFFICIAL.key, preserved.source)
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }

    // --- Helpers & Fakes ---

    private fun todayCal(): Calendar = DiyanetPrayerCalculator.nowInTurkey()

    private fun calToIso(cal: Calendar): String = DiyanetPrayerCalculator.formatIsoDate(
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH) + 1,
        cal.get(Calendar.DAY_OF_MONTH)
    )

    private fun shiftedIso(base: Calendar, deltaDays: Int): String {
        val c = (base.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, deltaDays) }
        return calToIso(c)
    }

    private fun sampleEntity(
        cityKey: String,
        dateIso: String,
        source: String,
        imsak: String = "05:00"
    ) = CachedPrayerTimeEntity(
        cityId = cityKey,
        dateIso = dateIso,
        gregorianDisplay = dateIso,
        hijriDisplay = "1 Ramazan",
        imsak = imsak,
        gunes = "06:30",
        ogle = "13:10",
        ikindi = "16:30",
        aksam = "19:20",
        yatsi = "20:45",
        isOnlineSynced = true,
        source = source
    )

    private class FakeDiyanetApi(
        private val baseCal: Calendar,
        private val officialImsak: String = "05:01"
    ) : DiyanetEzanVaktiApi {
        override suspend fun getTurkeyProvinces(): List<DiyanetSehirDto> = listOf(
            DiyanetSehirDto("539", "İSTANBUL"),
            DiyanetSehirDto("506", "ANKARA")
        )

        override suspend fun getDistricts(sehirId: String): List<DiyanetIlceDto> = when (sehirId) {
            "539" -> listOf(DiyanetIlceDto("9541", "İSTANBUL"))
            "506" -> listOf(DiyanetIlceDto("9206", "ANKARA"))
            else -> emptyList()
        }

        override suspend fun getPrayerTimes(ilceId: String): List<DiyanetVakitDto> {
            return (0 until 30).map { offset ->
                val c = (baseCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
                val shortDate = String.format(
                    Locale.US,
                    "%02d.%02d.%04d",
                    c.get(Calendar.DAY_OF_MONTH),
                    c.get(Calendar.MONTH) + 1,
                    c.get(Calendar.YEAR)
                )
                DiyanetVakitDto(
                    miladiTarihKisa = shortDate,
                    miladiTarihUzun = shortDate,
                    hicriTarihUzun = "10 Şevval",
                    imsak = officialImsak,
                    gunes = "06:31",
                    ogle = "13:11",
                    ikindi = "16:31",
                    aksam = "19:21",
                    yatsi = "20:46"
                )
            }
        }
    }

    private class FakeAlAdhanApi(
        private val alAdhanImsak: String = "05:05"
    ) : AlAdhanApiService {
        override suspend fun getMonthlyCalendar(
            year: Int,
            month: Int,
            latitude: Double,
            longitude: Double,
            method: Int
        ): AlAdhanCalendarResponse {
            val cal = Calendar.getInstance(DiyanetPrayerCalculator.turkeyTimeZone).apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month - 1)
                set(Calendar.DAY_OF_MONTH, 1)
            }
            val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            val days = (1..maxDay).map { day ->
                val dateStr = String.format(Locale.US, "%02d-%02d-%04d", day, month, year)
                AlAdhanDayData(
                    timings = AlAdhanTimings(
                        fajr = "$alAdhanImsak (+03)",
                        sunrise = "06:35 (+03)",
                        dhuhr = "13:15 (+03)",
                        asr = "16:35 (+03)",
                        maghrib = "19:25 (+03)",
                        isha = "20:50 (+03)"
                    ),
                    date = AlAdhanDateWrapper(AlAdhanGregorian(dateStr))
                )
            }
            return AlAdhanCalendarResponse(code = 200, data = days)
        }
    }
}
