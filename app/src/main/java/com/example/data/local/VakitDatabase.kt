package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.model.DailyPrayerTimes
import com.example.model.PrayerDataSource
import kotlinx.coroutines.flow.Flow
import java.io.File

@Entity(tableName = "diyanet_provinces")
data class DiyanetProvinceEntity(
    @PrimaryKey val sehirId: String,
    val name: String,
    val normalizedName: String
)

@Entity(tableName = "diyanet_districts")
data class DiyanetDistrictEntity(
    @PrimaryKey val ilceId: String,
    val sehirId: String,
    val name: String,
    val normalizedName: String
)

@Entity(
    tableName = "turkey_localities",
    primaryKeys = ["plateCode", "districtNorm", "normalizedName", "kind"]
)
data class TurkeyLocalityEntity(
    val plateCode: Int,
    val districtNorm: String,
    val districtDisplayName: String,
    val name: String,
    val normalizedName: String,
    val kind: String,
    val latitude: Double? = null,
    val longitude: Double? = null
)

@Entity(
    tableName = "cached_prayer_times",
    primaryKeys = ["cityId", "dateIso"],
    indices = [
        Index(value = ["dateIso"]),
        Index(value = ["cityId", "source", "dateIso"])
    ]
)
data class CachedPrayerTimeEntity(
    val cityId: String,
    val dateIso: String,
    val gregorianDisplay: String,
    val hijriDisplay: String,
    val imsak: String,
    val gunes: String,
    val ogle: String,
    val ikindi: String,
    val aksam: String,
    val yatsi: String,
    val isOnlineSynced: Boolean,
    val source: String = PrayerDataSource.DIYANET_OFFICIAL.key,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun toModel(): DailyPrayerTimes = DailyPrayerTimes(
        dateIso = dateIso,
        cityId = cityId,
        gregorianDisplay = gregorianDisplay,
        hijriDisplay = hijriDisplay,
        imsak = imsak,
        gunes = gunes,
        ogle = ogle,
        ikindi = ikindi,
        aksam = aksam,
        yatsi = yatsi,
        isOnlineSynced = isOnlineSynced,
        dataSource = PrayerDataSource.fromKey(source)
    )
}

data class CacheSourceStatsTuple(
    val totalUpcoming: Int,
    val officialDays: Int,
    val estimateDays: Int,
    val lastUpdatedAt: Long
)

@Dao
interface PrayerTimeDao {
    @Query(
        "SELECT * FROM cached_prayer_times " +
            "WHERE cityId = :locationKey AND dateIso LIKE :yearMonthPrefix || '%' " +
            "ORDER BY dateIso ASC"
    )
    fun observeMonth(locationKey: String, yearMonthPrefix: String): Flow<List<CachedPrayerTimeEntity>>

    @Query("SELECT * FROM cached_prayer_times WHERE cityId = :locationKey AND dateIso = :dateIso LIMIT 1")
    suspend fun getByDate(locationKey: String, dateIso: String): CachedPrayerTimeEntity?

    @Query(
        "SELECT dateIso FROM cached_prayer_times " +
            "WHERE cityId = :locationKey AND dateIso LIKE :yearMonthPrefix || '%' AND source = 'diyanet_official'"
    )
    suspend fun getOfficialDateIsosForMonth(locationKey: String, yearMonthPrefix: String): List<String>

    @Query(
        "SELECT COUNT(*) FROM cached_prayer_times " +
            "WHERE cityId = :locationKey AND dateIso >= :fromDateIso AND isOnlineSynced = 1"
    )
    fun observeUpcomingSyncedDaysCount(locationKey: String, fromDateIso: String): Flow<Int>

    @Query(
        "SELECT COUNT(*) AS totalUpcoming, " +
            "COALESCE(SUM(CASE WHEN source = 'diyanet_official' THEN 1 ELSE 0 END), 0) AS officialDays, " +
            "COALESCE(SUM(CASE WHEN source = 'aladhan_diyanet' THEN 1 ELSE 0 END), 0) AS estimateDays, " +
            "COALESCE(MAX(updatedAtMillis), 0) AS lastUpdatedAt " +
            "FROM cached_prayer_times " +
            "WHERE cityId = :locationKey AND dateIso >= :fromDateIso AND isOnlineSynced = 1"
    )
    fun observeCacheSourceStats(locationKey: String, fromDateIso: String): Flow<CacheSourceStatsTuple>

    @Query("SELECT COUNT(DISTINCT cityId) FROM cached_prayer_times")
    fun observeDistinctCachedCitiesCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM cached_prayer_times")
    fun observeTotalCachedRowCount(): Flow<Int>

    @Query(
        "SELECT COUNT(*) FROM cached_prayer_times " +
            "WHERE cityId = :locationKey AND dateIso >= :fromDateIso AND isOnlineSynced = 1"
    )
    suspend fun countUpcomingSyncedDays(locationKey: String, fromDateIso: String): Int

    @Query(
        "SELECT COUNT(*) FROM cached_prayer_times " +
            "WHERE cityId = :locationKey AND dateIso LIKE :yearMonthPrefix || '%' AND isOnlineSynced = 1"
    )
    suspend fun countSyncedDaysForMonth(locationKey: String, yearMonthPrefix: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedPrayerTimeEntity>)

    /** Immediately removes cached prayer times belonging to any previously selected city. */
    @Query("DELETE FROM cached_prayer_times WHERE cityId != :keepCityId")
    suspend fun deleteOtherCities(keepCityId: String): Int

    /** Prunes expired prayer records strictly older than [minDateIso] (rolling 7-day history). */
    @Query("DELETE FROM cached_prayer_times WHERE dateIso < :minDateIso")
    suspend fun deleteOlderThan(minDateIso: String): Int

    /** Clears all cached prayer rows (manual cache clear or full app reset). */
    @Query("DELETE FROM cached_prayer_times")
    suspend fun clearAllPrayerTimes(): Int

    /** Clears cached prayer rows belonging to a specific source ('diyanet_official' or 'aladhan_diyanet'). */
    @Query("DELETE FROM cached_prayer_times WHERE source = :source")
    suspend fun deleteBySource(source: String): Int

    // Diyanet Province & District Directory Cache (offline-ready)
    @Query("SELECT * FROM diyanet_provinces ORDER BY name ASC")
    suspend fun getAllProvinces(): List<DiyanetProvinceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProvinces(items: List<DiyanetProvinceEntity>)

    @Query("SELECT * FROM diyanet_districts WHERE sehirId = :sehirId ORDER BY name ASC")
    suspend fun getDistrictsForProvince(sehirId: String): List<DiyanetDistrictEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDistricts(items: List<DiyanetDistrictEntity>)

    // Villages, Beldeler & Mahalleler Cache (offline-ready per district)
    @Query(
        "SELECT * FROM turkey_localities " +
            "WHERE plateCode = :plateCode AND districtNorm = :districtNorm " +
            "ORDER BY name ASC"
    )
    suspend fun getLocalitiesForDistrict(plateCode: Int, districtNorm: String): List<TurkeyLocalityEntity>

    @Query(
        "SELECT * FROM turkey_localities " +
            "WHERE normalizedName LIKE '%' || :normQuery || '%' " +
            "LIMIT 30"
    )
    suspend fun searchCachedLocalities(normQuery: String): List<TurkeyLocalityEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocalities(items: List<TurkeyLocalityEntity>)
}

@Database(
    entities = [
        CachedPrayerTimeEntity::class,
        DiyanetProvinceEntity::class,
        DiyanetDistrictEntity::class,
        TurkeyLocalityEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class VakitDatabase : RoomDatabase() {
    abstract fun prayerTimeDao(): PrayerTimeDao

    companion object {
        const val DB_NAME = "vakit_prayer_cache.db"

        /**
         * Non-destructive migration preserving all downloaded prayer times while adding
         * lookup/pruning indexes on dateIso and (cityId, source, dateIso).
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_cached_prayer_times_dateIso` " +
                        "ON `cached_prayer_times` (`dateIso`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_cached_prayer_times_cityId_source_dateIso` " +
                        "ON `cached_prayer_times` (`cityId`, `source`, `dateIso`)"
                )
            }
        }

        /**
         * Safe upgrade path for devices previously running schema v1 or v2, ensuring all v4 tables
         * and indexes exist without throwing an unhandled Room migration crash.
         */
        private fun ensureV4Schema(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `diyanet_provinces` (" +
                    "`sehirId` TEXT NOT NULL, `name` TEXT NOT NULL, `normalizedName` TEXT NOT NULL, " +
                    "PRIMARY KEY(`sehirId`))"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `diyanet_districts` (" +
                    "`ilceId` TEXT NOT NULL, `sehirId` TEXT NOT NULL, `name` TEXT NOT NULL, `normalizedName` TEXT NOT NULL, " +
                    "PRIMARY KEY(`ilceId`))"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `turkey_localities` (" +
                    "`plateCode` INTEGER NOT NULL, `districtNorm` TEXT NOT NULL, `districtDisplayName` TEXT NOT NULL, " +
                    "`name` TEXT NOT NULL, `normalizedName` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                    "`latitude` REAL, `longitude` REAL, " +
                    "PRIMARY KEY(`plateCode`, `districtNorm`, `normalizedName`, `kind`))"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `cached_prayer_times` (" +
                    "`cityId` TEXT NOT NULL, `dateIso` TEXT NOT NULL, `gregorianDisplay` TEXT NOT NULL, " +
                    "`hijriDisplay` TEXT NOT NULL, `imsak` TEXT NOT NULL, `gunes` TEXT NOT NULL, " +
                    "`ogle` TEXT NOT NULL, `ikindi` TEXT NOT NULL, `aksam` TEXT NOT NULL, `yatsi` TEXT NOT NULL, " +
                    "`isOnlineSynced` INTEGER NOT NULL, `source` TEXT NOT NULL, `updatedAtMillis` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`cityId`, `dateIso`))"
            )
            val existingCols = mutableSetOf<String>()
            db.query("PRAGMA table_info(`cached_prayer_times`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0) existingCols.add(cursor.getString(nameIdx))
                }
            }
            if ("source" !in existingCols) {
                db.execSQL(
                    "ALTER TABLE `cached_prayer_times` ADD COLUMN `source` TEXT NOT NULL DEFAULT 'diyanet_official'"
                )
            }
            if ("updatedAtMillis" !in existingCols) {
                db.execSQL(
                    "ALTER TABLE `cached_prayer_times` ADD COLUMN `updatedAtMillis` INTEGER NOT NULL DEFAULT 0"
                )
            }
            MIGRATION_3_4.migrate(db)
        }

        val MIGRATION_1_4 = object : Migration(1, 4) {
            override fun migrate(db: SupportSQLiteDatabase) = ensureV4Schema(db)
        }

        val MIGRATION_2_4 = object : Migration(2, 4) {
            override fun migrate(db: SupportSQLiteDatabase) = ensureV4Schema(db)
        }

        @Volatile
        private var INSTANCE: VakitDatabase? = null

        fun getInstance(context: Context): VakitDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VakitDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(MIGRATION_1_4, MIGRATION_2_4, MIGRATION_3_4)
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        fun measureDatabaseSizeBytes(context: Context): Long = runCatching {
            val mainDb: File = context.applicationContext.getDatabasePath(DB_NAME)
            val wal = File("${mainDb.path}-wal")
            val shm = File("${mainDb.path}-shm")
            listOf(mainDb, wal, shm).sumOf { if (it.exists()) it.length() else 0L }
        }.getOrDefault(0L)
    }
}
