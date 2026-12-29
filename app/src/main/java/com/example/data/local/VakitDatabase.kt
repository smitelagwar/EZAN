package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.model.DailyPrayerTimes
import com.example.model.PrayerDataSource
import kotlinx.coroutines.flow.Flow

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
    primaryKeys = ["cityId", "dateIso"]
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
        "SELECT COUNT(*) FROM cached_prayer_times " +
            "WHERE cityId = :locationKey AND dateIso >= :fromDateIso AND isOnlineSynced = 1"
    )
    fun observeUpcomingSyncedDaysCount(locationKey: String, fromDateIso: String): Flow<Int>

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
    version = 3,
    exportSchema = false
)
abstract class VakitDatabase : RoomDatabase() {
    abstract fun prayerTimeDao(): PrayerTimeDao

    companion object {
        @Volatile
        private var INSTANCE: VakitDatabase? = null

        fun getInstance(context: Context): VakitDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VakitDatabase::class.java,
                    "vakit_prayer_cache.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
