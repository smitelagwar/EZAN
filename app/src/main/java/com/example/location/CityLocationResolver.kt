package com.example.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.data.TurkeyCitiesData
import com.example.data.TurkeyDistrictsCatalog
import com.example.data.TurkishSearchMatcher
import com.example.model.TurkishCity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

sealed interface LocationDetectionResult {
    data class Success(
        val province: TurkishCity,
        val districtName: String?,
        val localityName: String?,
        val latitude: Double,
        val longitude: Double
    ) : LocationDetectionResult

    data object PermissionRequired : LocationDetectionResult
    data object LocationServicesDisabled : LocationDetectionResult
    data object Unavailable : LocationDetectionResult
}

class CityLocationResolver(private val context: Context) {

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun hasCoarseLocationPermission(): Boolean = hasLocationPermission()

    fun isLocationServicesEnabled(): Boolean {
        val lm = context.getSystemService(LocationManager::class.java) ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (lm.isLocationEnabled) return true
        }
        return candidateProviders(lm).any { provider ->
            runCatching { lm.isProviderEnabled(provider) }.getOrDefault(false)
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun detectCurrentTurkishLocation(): LocationDetectionResult = withContext(Dispatchers.IO) {
        if (!hasLocationPermission()) return@withContext LocationDetectionResult.PermissionRequired
        val lm = context.getSystemService(LocationManager::class.java)
            ?: return@withContext LocationDetectionResult.Unavailable

        val providersToCheck = candidateProviders(lm) + LocationManager.PASSIVE_PROVIDER
        val lastKnown = providersToCheck
            .distinct()
            .mapNotNull { provider ->
                runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
            }
            .filter { it.latitude != 0.0 || it.longitude != 0.0 }
            .maxByOrNull { it.time }

        val nowMs = System.currentTimeMillis()
        val isLastKnownFresh = lastKnown != null &&
            (nowMs - lastKnown.time) in 0L..FRESH_LOCATION_MAX_AGE_MS &&
            (!lastKnown.hasAccuracy() || lastKnown.accuracy <= 3500f)

        val resolvedLocation: Location? = if (isLastKnownFresh) {
            lastKnown
        } else {
            val enabledProviders = candidateProviders(lm).filter { p ->
                runCatching { lm.isProviderEnabled(p) }.getOrDefault(false)
            }
            if (enabledProviders.isEmpty()) {
                if (lastKnown != null) {
                    lastKnown
                } else if (!isLocationServicesEnabled()) {
                    return@withContext LocationDetectionResult.LocationServicesDisabled
                } else {
                    return@withContext LocationDetectionResult.Unavailable
                }
            } else {
                val fresh = withTimeoutOrNull(FRESH_FIX_TIMEOUT_MS) {
                    raceProvidersForFirstFix(lm, enabledProviders)
                }
                fresh ?: lastKnown
            }
        }

        if (resolvedLocation == null) {
            return@withContext if (!isLocationServicesEnabled()) {
                LocationDetectionResult.LocationServicesDisabled
            } else {
                LocationDetectionResult.Unavailable
            }
        }

        resolveTurkishPlaceFromCoordinates(
            latitude = resolvedLocation.latitude,
            longitude = resolvedLocation.longitude
        )
    }

    suspend fun detectNearestTurkishCity(): TurkishCity? {
        return when (val res = detectCurrentTurkishLocation()) {
            is LocationDetectionResult.Success -> res.province
            else -> null
        }
    }

    private fun candidateProviders(lm: LocationManager): List<String> {
        val list = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                if (lm.allProviders.contains(LocationManager.FUSED_PROVIDER)) {
                    list.add(LocationManager.FUSED_PROVIDER)
                }
            }
        }
        list.add(LocationManager.GPS_PROVIDER)
        list.add(LocationManager.NETWORK_PROVIDER)
        return list.distinct()
    }

    @SuppressLint("MissingPermission")
    private suspend fun raceProvidersForFirstFix(
        lm: LocationManager,
        providers: List<String>
    ): Location? = withContext(Dispatchers.Main.immediate) {
        val winner = CompletableDeferred<Location?>()
        val jobs = providers.map { provider ->
            launch {
                val loc = requestSingleFixFromProvider(lm, provider)
                if (loc != null && (loc.latitude != 0.0 || loc.longitude != 0.0)) {
                    winner.complete(loc)
                }
            }
        }
        launch {
            jobs.forEach { it.join() }
            if (!winner.isCompleted) {
                winner.complete(null)
            }
        }
        try {
            winner.await()
        } finally {
            jobs.forEach { it.cancel() }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestSingleFixFromProvider(
        lm: LocationManager,
        provider: String
    ): Location? = suspendCancellableCoroutine { cont ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            runCatching {
                lm.getCurrentLocation(
                    provider,
                    signal,
                    context.mainExecutor
                ) { loc ->
                    if (cont.isActive) cont.resume(loc)
                }
            }.onFailure {
                if (cont.isActive) cont.resume(null)
            }
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    runCatching { lm.removeUpdates(this) }
                    if (cont.isActive) cont.resume(location)
                }

                @Deprecated("Deprecated in Android API 29")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = Unit
            }
            cont.invokeOnCancellation { runCatching { lm.removeUpdates(listener) } }
            runCatching {
                @Suppress("DEPRECATION")
                lm.requestSingleUpdate(provider, listener, Looper.getMainLooper())
            }.onFailure {
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    private suspend fun resolveTurkishPlaceFromCoordinates(
        latitude: Double,
        longitude: Double
    ): LocationDetectionResult.Success {
        val address = withTimeoutOrNull(GEOCODER_TIMEOUT_MS) {
            reverseGeocodeBestAddress(latitude, longitude)
        }

        val geocodedProvince = address?.let { addr ->
            TurkeyCitiesData.findByProvinceName(addr.adminArea)
                ?: TurkeyCitiesData.findByProvinceName(addr.locality)
                ?: TurkeyCitiesData.findByProvinceName(addr.subAdminArea)
        }

        val province = geocodedProvince ?: TurkeyCitiesData.findNearest(latitude, longitude)
        val officialDistricts = TurkeyDistrictsCatalog.districtsByPlate[province.plateCode].orEmpty()

        val districtCandidates = listOfNotNull(
            address?.subAdminArea,
            address?.locality,
            address?.subLocality
        )
        val matchedDistrict = districtCandidates.firstNotNullOfOrNull { cand ->
            val canonical = TurkeyDistrictsCatalog.canonicalizeDistrictName(cand, province)
            if (canonical != null && officialDistricts.any {
                    TurkishSearchMatcher.normalize(it) == TurkishSearchMatcher.normalize(canonical)
                }
            ) {
                canonical
            } else {
                null
            }
        }

        val matchedLocality = address?.subLocality
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.takeIf { loc ->
                val normLoc = TurkishSearchMatcher.normalize(loc)
                normLoc != TurkishSearchMatcher.normalize(province.province) &&
                    normLoc != TurkishSearchMatcher.normalize(matchedDistrict.orEmpty())
            }

        val inTurkeyBounds = latitude in 35.0..43.0 && longitude in 25.0..45.5
        return LocationDetectionResult.Success(
            province = province,
            districtName = matchedDistrict,
            localityName = matchedLocality,
            latitude = if (inTurkeyBounds) latitude else province.latitude,
            longitude = if (inTurkeyBounds) longitude else province.longitude
        )
    }

    private suspend fun reverseGeocodeBestAddress(
        latitude: Double,
        longitude: Double
    ): Address? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale("tr", "TR"))
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    geocoder.getFromLocation(
                        latitude,
                        longitude,
                        1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                if (cont.isActive) cont.resume(addresses.firstOrNull())
                            }

                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(null)
                            }
                        }
                    )
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        } else {
            runCatching {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
            }.getOrNull()
        }
    }

    companion object {
        private const val FRESH_LOCATION_MAX_AGE_MS = 10 * 60 * 1000L
        private const val FRESH_FIX_TIMEOUT_MS = 7_500L
        private const val GEOCODER_TIMEOUT_MS = 2_500L
    }
}
