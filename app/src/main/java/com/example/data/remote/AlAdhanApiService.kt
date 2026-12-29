package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class AlAdhanCalendarResponse(
    @Json(name = "code") val code: Int = 0,
    @Json(name = "data") val data: List<AlAdhanDayData> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AlAdhanDayData(
    @Json(name = "timings") val timings: AlAdhanTimings,
    @Json(name = "date") val date: AlAdhanDateWrapper
)

@JsonClass(generateAdapter = true)
data class AlAdhanTimings(
    @Json(name = "Fajr") val fajr: String,
    @Json(name = "Sunrise") val sunrise: String,
    @Json(name = "Dhuhr") val dhuhr: String,
    @Json(name = "Asr") val asr: String,
    @Json(name = "Maghrib") val maghrib: String,
    @Json(name = "Isha") val isha: String
)

@JsonClass(generateAdapter = true)
data class AlAdhanDateWrapper(
    @Json(name = "gregorian") val gregorian: AlAdhanGregorian
)

@JsonClass(generateAdapter = true)
data class AlAdhanGregorian(
    @Json(name = "date") val date: String // DD-MM-YYYY
)

interface AlAdhanApiService {
    @GET("v1/calendar/{year}/{month}")
    suspend fun getMonthlyCalendar(
        @Path("year") year: Int,
        @Path("month") month: Int,
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("method") method: Int = 13 // 13 = Diyanet İşleri Başkanlığı, Turkey
    ): AlAdhanCalendarResponse

    companion object {
        private const val BASE_URL = "https://api.aladhan.com/"

        fun create(): AlAdhanApiService {
            val client = OkHttpClient.Builder()
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .build()

            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(AlAdhanApiService::class.java)
        }
    }
}
