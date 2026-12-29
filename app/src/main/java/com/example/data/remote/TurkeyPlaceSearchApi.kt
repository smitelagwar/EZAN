package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class NominatimPlaceDto(
    @Json(name = "place_id") val placeId: Long = 0L,
    @Json(name = "lat") val lat: String = "",
    @Json(name = "lon") val lon: String = "",
    @Json(name = "name") val name: String? = null,
    @Json(name = "display_name") val displayName: String = "",
    @Json(name = "type") val type: String? = null,
    @Json(name = "addresstype") val addressType: String? = null,
    @Json(name = "address") val address: NominatimAddressDto? = null
)

@JsonClass(generateAdapter = true)
data class NominatimAddressDto(
    @Json(name = "village") val village: String? = null,
    @Json(name = "hamlet") val hamlet: String? = null,
    @Json(name = "town") val town: String? = null,
    @Json(name = "municipality") val municipality: String? = null,
    @Json(name = "suburb") val suburb: String? = null,
    @Json(name = "neighbourhood") val neighbourhood: String? = null,
    @Json(name = "quarter") val quarter: String? = null,
    @Json(name = "city_district") val cityDistrict: String? = null,
    @Json(name = "county") val county: String? = null,
    @Json(name = "district") val district: String? = null,
    @Json(name = "city") val city: String? = null,
    @Json(name = "province") val province: String? = null,
    @Json(name = "state") val state: String? = null
)

/**
 * Searches any village (köy), town (belde), municipality (belediye), neighborhood (mahalle),
 * district (ilçe), or province (il) across Turkey via OpenStreetMap Nominatim (keyless, TR-only).
 */
interface TurkeyPlaceSearchApi {

    @GET("search")
    suspend fun searchTurkeyPlaces(
        @Query("q") query: String,
        @Query("countrycodes") countryCodes: String = "tr",
        @Query("format") format: String = "jsonv2",
        @Query("addressdetails") addressDetails: Int = 1,
        @Query("limit") limit: Int = 15,
        @Query("accept-language") language: String = "tr"
    ): List<NominatimPlaceDto>

    companion object {
        private const val BASE_URL = "https://nominatim.openstreetmap.org/"

        fun create(): TurkeyPlaceSearchApi {
            val client = OkHttpClient.Builder()
                .connectTimeout(7, TimeUnit.SECONDS)
                .readTimeout(9, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    val req = chain.request().newBuilder()
                        .header("User-Agent", "VakitTurkeyPrayerApp/1.0 (Android; Turkey Ezan Times)")
                        .header("Accept", "application/json")
                        .build()
                    chain.proceed(req)
                }
                .build()

            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(TurkeyPlaceSearchApi::class.java)
        }
    }
}
