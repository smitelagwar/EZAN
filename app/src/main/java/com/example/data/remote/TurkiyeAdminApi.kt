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

// --- 1. TurkiyeAPI (Official TÜİK Provinces, Districts, Villages, Towns/Beldeler, Neighborhoods) ---

@JsonClass(generateAdapter = true)
data class TurkiyeProvinceDetailResponse(
    @Json(name = "status") val status: String? = null,
    @Json(name = "data") val data: TurkiyeProvinceDetailDto? = null
)

@JsonClass(generateAdapter = true)
data class TurkiyeProvinceDetailDto(
    @Json(name = "id") val id: Int = 0,
    @Json(name = "name") val name: String = "",
    @Json(name = "districts") val districts: List<TurkiyeDistrictItemDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class TurkiyeDistrictItemDto(
    @Json(name = "id") val id: Int = 0,
    @Json(name = "name") val name: String = ""
)

@JsonClass(generateAdapter = true)
data class TurkiyeSettlementListResponse(
    @Json(name = "status") val status: String? = null,
    @Json(name = "data") val data: List<TurkiyeSettlementItemDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class TurkiyeSettlementItemDto(
    @Json(name = "id") val id: Int = 0,
    @Json(name = "name") val name: String = "",
    @Json(name = "provinceId") val provinceId: Int? = null,
    @Json(name = "province") val province: String? = null,
    @Json(name = "districtId") val districtId: Int? = null,
    @Json(name = "district") val district: String? = null
)

interface TurkiyeAdminApi {

    @GET("provinces/{plateCode}")
    suspend fun getProvinceWithDistricts(
        @Path("plateCode") plateCode: Int
    ): TurkiyeProvinceDetailResponse

    @GET("villages")
    suspend fun getVillages(
        @Query("districtId") districtId: Int? = null,
        @Query("provinceId") provinceId: Int? = null,
        @Query("name") name: String? = null,
        @Query("limit") limit: Int = 500
    ): TurkiyeSettlementListResponse

    @GET("towns")
    suspend fun getTowns(
        @Query("districtId") districtId: Int? = null,
        @Query("provinceId") provinceId: Int? = null,
        @Query("name") name: String? = null,
        @Query("limit") limit: Int = 250
    ): TurkiyeSettlementListResponse

    @GET("neighborhoods")
    suspend fun getNeighborhoods(
        @Query("districtId") districtId: Int? = null,
        @Query("provinceId") provinceId: Int? = null,
        @Query("name") name: String? = null,
        @Query("limit") limit: Int = 500
    ): TurkiyeSettlementListResponse

    companion object {
        private const val PRIMARY_BASE_URL = "https://api.turkiyeapi.dev/v1/"
        private const val FALLBACK_BASE_URL = "https://turkiyeapi.dev/api/v1/"

        fun createPrimary(): TurkiyeAdminApi = buildClient(PRIMARY_BASE_URL)
        fun createFallback(): TurkiyeAdminApi = buildClient(FALLBACK_BASE_URL)

        private fun buildClient(baseUrl: String): TurkiyeAdminApi {
            val client = OkHttpClient.Builder()
                .connectTimeout(7, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    val req = chain.request().newBuilder()
                        .header("User-Agent", "VakitTurkeyPrayerApp/1.0 (Android)")
                        .header("Accept", "application/json")
                        .build()
                    chain.proceed(req)
                }
                .build()

            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()

            return Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(TurkiyeAdminApi::class.java)
        }
    }
}

// --- 2. Photon Komoot API (Instant ASCII-folding & Prefix Autocomplete across all of Turkey) ---

@JsonClass(generateAdapter = true)
data class PhotonResponseDto(
    @Json(name = "features") val features: List<PhotonFeatureDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class PhotonFeatureDto(
    @Json(name = "geometry") val geometry: PhotonGeometryDto? = null,
    @Json(name = "properties") val properties: PhotonPropertiesDto? = null
)

@JsonClass(generateAdapter = true)
data class PhotonGeometryDto(
    @Json(name = "coordinates") val coordinates: List<Double> = emptyList() // [lon, lat]
)

@JsonClass(generateAdapter = true)
data class PhotonPropertiesDto(
    @Json(name = "osm_id") val osmId: Long = 0L,
    @Json(name = "osm_key") val osmKey: String? = null,
    @Json(name = "osm_value") val osmValue: String? = null,
    @Json(name = "type") val type: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "countrycode") val countryCode: String? = null,
    @Json(name = "state") val state: String? = null,
    @Json(name = "county") val county: String? = null,
    @Json(name = "city") val city: String? = null,
    @Json(name = "district") val district: String? = null,
    @Json(name = "locality") val locality: String? = null
)

interface PhotonSearchApi {

    @GET("api")
    suspend fun searchTurkeyAutocomplete(
        @Query("q") query: String,
        @Query("bbox") bbox: String = "25.66,35.81,44.82,42.11",
        @Query("limit") limit: Int = 20
    ): PhotonResponseDto

    companion object {
        private const val BASE_URL = "https://photon.komoot.io/"

        fun create(): PhotonSearchApi {
            val client = OkHttpClient.Builder()
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    val req = chain.request().newBuilder()
                        .header("User-Agent", "VakitTurkeyPrayerApp/1.0 (Android)")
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
                .create(PhotonSearchApi::class.java)
        }
    }
}

// --- 3. Overpass API Fallback (Fetches all OSM villages/beldeler/mahalleler inside any TR district) ---

@JsonClass(generateAdapter = true)
data class OverpassResponseDto(
    @Json(name = "elements") val elements: List<OverpassElementDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class OverpassElementDto(
    @Json(name = "id") val id: Long = 0L,
    @Json(name = "lat") val lat: Double? = null,
    @Json(name = "lon") val lon: Double? = null,
    @Json(name = "tags") val tags: Map<String, String>? = null
)

interface OverpassSettlementApi {

    @GET("api/interpreter")
    suspend fun query(
        @Query("data") queryScript: String
    ): OverpassResponseDto

    companion object {
        private const val BASE_URL = "https://overpass-api.de/"

        fun create(): OverpassSettlementApi {
            val client = OkHttpClient.Builder()
                .connectTimeout(7, TimeUnit.SECONDS)
                .readTimeout(12, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    val req = chain.request().newBuilder()
                        .header("User-Agent", "VakitTurkeyPrayerApp/1.0 (Android)")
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
                .create(OverpassSettlementApi::class.java)
        }
    }
}
