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
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class DiyanetSehirDto(
    @Json(name = "SehirID") val sehirId: String,
    @Json(name = "SehirAdi") val sehirAdi: String,
    @Json(name = "SehirAdiEn") val sehirAdiEn: String? = null
)

@JsonClass(generateAdapter = true)
data class DiyanetIlceDto(
    @Json(name = "IlceID") val ilceId: String,
    @Json(name = "IlceAdi") val ilceAdi: String,
    @Json(name = "IlceAdiEn") val ilceAdiEn: String? = null
)

@JsonClass(generateAdapter = true)
data class DiyanetVakitDto(
    @Json(name = "MiladiTarihKisa") val miladiTarihKisa: String, // DD.MM.YYYY
    @Json(name = "MiladiTarihUzun") val miladiTarihUzun: String? = null,
    @Json(name = "HicriTarihUzun") val hicriTarihUzun: String? = null,
    @Json(name = "Imsak") val imsak: String,
    @Json(name = "Gunes") val gunes: String,
    @Json(name = "Ogle") val ogle: String,
    @Json(name = "Ikindi") val ikindi: String,
    @Json(name = "Aksam") val aksam: String,
    @Json(name = "Yatsi") val yatsi: String,
    @Json(name = "KibleSaati") val kibleSaati: String? = null
)

/**
 * T.C. Diyanet İşleri Başkanlığı kaynaklı resmi ezan vakitleri servisi.
 * Türkiye Ülke Kodu = 2. 81 il, tüm ilçeler ve en az 30 günlük Diyanet vakitlerini döner.
 */
interface DiyanetEzanVaktiApi {

    @GET("sehirler/2")
    suspend fun getTurkeyProvinces(): List<DiyanetSehirDto>

    @GET("ilceler/{sehirId}")
    suspend fun getDistricts(@Path("sehirId") sehirId: String): List<DiyanetIlceDto>

    @GET("vakitler/{ilceId}")
    suspend fun getPrayerTimes(@Path("ilceId") ilceId: String): List<DiyanetVakitDto>

    companion object {
        private const val BASE_URL = "https://ezanvakti.emushaf.net/"

        fun create(): DiyanetEzanVaktiApi {
            val client = OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(12, TimeUnit.SECONDS)
                .build()

            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(DiyanetEzanVaktiApi::class.java)
        }
    }
}
