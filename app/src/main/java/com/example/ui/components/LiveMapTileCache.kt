package com.example.ui.components

import android.app.ActivityManager
import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class MapTileKey(
    val z: Int,
    val x: Int,
    val y: Int
)

data class CachedTileMatch(
    val bitmap: ImageBitmap,
    val isExact: Boolean,
    val srcFracX: Float,
    val srcFracY: Float,
    val srcFracSize: Float
)

/**
 * Zero-API-key, low-RAM optimized Slippy Map Tile Cache & Pyramid Loader for Jetpack Compose Canvas.
 *
 * Key design choices:
 * - Uses keyless OpenStreetMap Standard tiles (`tile.openstreetmap.org`) with OpenTopoMap fallback
 *   — completely eliminates CARTO's deprecated "API KEY REQUIRED" watermarked tiles.
 * - Theme-independent cache key `(z, x, y)` cuts memory & network usage in half; Dark Mode is
 *   rendered on the GPU at 0.0 ms cost via [darkMapColorFilter] (Obsidian-Emerald inverted hue-180°).
 * - Automatically purges legacy `vakit_map_tiles_v1` disk cache so upgrading devices never show
 *   old watermarked tiles.
 * - Scales LruCache capacity down on low-RAM Android devices and decodes into RGB_565 (~128 KB/tile).
 * - Strictly complies with OSM Tile Usage Policy: unique app User-Agent, >= 7-day HTTP disk cache,
 *   bounded concurrency (max 4), and zero bulk pre-fetching.
 */
object LiveMapTileCache {

    private const val STANDARD_MEMORY_TILES = 84
    private const val LOW_RAM_MEMORY_TILES = 44
    private const val DISK_CACHE_BYTES = 28L * 1024L * 1024L
    private const val CACHE_DIR_NAME = "vakit_map_tiles_v2"
    private const val LEGACY_CACHE_DIR_NAME = "vakit_map_tiles_v1"
    private const val USER_AGENT = "EzanVaktiTR/1.2 (com.aistudio.ezanvakti.nvkpwb; Android)"

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> }
    )
    private val concurrencyGate = Semaphore(4)
    private val inFlight = ConcurrentHashMap<MapTileKey, Deferred<ImageBitmap?>>()
    private val failedRecently = ConcurrentHashMap<MapTileKey, Long>()
    private val lock = Any()

    @Volatile
    private var memoryCache: LruCache<MapTileKey, ImageBitmap> = LruCache(STANDARD_MEMORY_TILES)

    @Volatile
    private var isLowRamCached: Boolean? = null

    @Volatile
    private var httpClient: OkHttpClient? = null

    private val _tileUpdateTick = MutableStateFlow(0)
    val tileUpdateTick: StateFlow<Int> = _tileUpdateTick.asStateFlow()

    /**
     * Hardware-accelerated 0.0 ms Dark Obsidian-Emerald ColorFilter for standard OSM tiles.
     * Applies exact luminance inversion + 180° hue rotation tuned to the app's dark emerald palette
     * so roads, coastlines, parks, and Turkish place names stay crisp and legible without needing
     * a paid/API-key dark tile server or extra CPU bitmap processing.
     */
    val darkMapColorFilter: ColorFilter = ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.4936f, -1.2298f, -0.1238f, 0f, 228f,
                -0.3664f, -0.3698f, -0.1238f, 0f, 236f,
                -0.3664f, -1.2298f, 0.7362f, 0f, 233f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )

    fun isLowEndDevice(context: Context): Boolean {
        return com.example.util.DevicePerformanceProfile.isLegacyOrLowEndDevice(context)
    }

    fun clearMemoryCache() {
        synchronized(lock) {
            memoryCache.evictAll()
        }
    }

    private fun getMemoryCache(context: Context): LruCache<MapTileKey, ImageBitmap> {
        if (isLowRamCached == null) {
            val lowRam = isLowEndDevice(context)
            isLowRamCached = lowRam
            if (lowRam) {
                synchronized(lock) {
                    if (memoryCache.maxSize() != LOW_RAM_MEMORY_TILES) {
                        memoryCache = LruCache(LOW_RAM_MEMORY_TILES)
                    }
                }
            }
        }
        return memoryCache
    }

    private fun getClient(context: Context): OkHttpClient {
        httpClient?.let { return it }
        synchronized(lock) {
            httpClient?.let { return it }
            val appCtx = context.applicationContext
            val cacheDir = File(appCtx.cacheDir, CACHE_DIR_NAME)
            val legacyDir = File(appCtx.cacheDir, LEGACY_CACHE_DIR_NAME)
            if (legacyDir.exists()) {
                scope.launch {
                    runCatching { legacyDir.deleteRecursively() }
                }
            }
            val built = com.example.data.remote.SharedHttpClient.newBuilder()
                .cache(Cache(cacheDir, DISK_CACHE_BYTES))
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .addNetworkInterceptor { chain ->
                    val response = chain.proceed(chain.request())
                    if (response.isSuccessful && response.header("Cache-Control").isNullOrBlank()) {
                        response.newBuilder()
                            .header("Cache-Control", "public, max-age=604800")
                            .build()
                    } else {
                        response
                    }
                }
                .build()
            httpClient = built
            return built
        }
    }

    fun getMemoryCached(key: MapTileKey): ImageBitmap? = synchronized(lock) {
        memoryCache.get(key)
    }

    /**
     * Looks up the exact tile in memory, or falls back up to 4 zoom levels to the closest cached
     * ancestor tile with exact UV sub-rectangle coordinates for zero-flicker zoom transitions.
     */
    fun findBestCachedTile(key: MapTileKey): CachedTileMatch? {
        getMemoryCached(key)?.let { exact ->
            return CachedTileMatch(
                bitmap = exact,
                isExact = true,
                srcFracX = 0f,
                srcFracY = 0f,
                srcFracSize = 1f
            )
        }
        var ancestorZ = key.z - 1
        var shift = 1
        while (ancestorZ >= 3 && shift <= 4) {
            val factor = 1 shl shift
            val ax = key.x shr shift
            val ay = key.y shr shift
            val ancestorKey = MapTileKey(ancestorZ, ax, ay)
            val ancestorBmp = getMemoryCached(ancestorKey)
            if (ancestorBmp != null) {
                val subX = key.x - (ax shl shift)
                val subY = key.y - (ay shl shift)
                val fracSize = 1f / factor.toFloat()
                return CachedTileMatch(
                    bitmap = ancestorBmp,
                    isExact = false,
                    srcFracX = subX * fracSize,
                    srcFracY = subY * fracSize,
                    srcFracSize = fracSize
                )
            }
            ancestorZ -= 1
            shift += 1
        }
        return null
    }

    /**
     * Requests a visible viewport tile asynchronously if it is not yet in memory or already downloading.
     */
    fun requestTile(context: Context, key: MapTileKey) {
        val maxIndex = (1 shl key.z) - 1
        if (key.z < 2 || key.z > 17 || key.x < 0 || key.x > maxIndex || key.y < 0 || key.y > maxIndex) {
            return
        }
        val cache = getMemoryCache(context)
        if (synchronized(lock) { cache.get(key) } != null) return
        val lastFail = failedRecently[key]
        if (lastFail != null && System.currentTimeMillis() - lastFail < 30_000L) return
        if (inFlight.containsKey(key)) return
        // Bound total queued requests so rapid animations never saturate low-end phones
        if (inFlight.size >= 16) return

        val appCtx = context.applicationContext
        val deferred = scope.async {
            try {
                concurrencyGate.withPermit {
                    val bmp = downloadTile(appCtx, key)
                    if (bmp != null) {
                        synchronized(lock) {
                            cache.put(key, bmp)
                        }
                        failedRecently.remove(key)
                        _tileUpdateTick.value = _tileUpdateTick.value + 1
                    } else {
                        failedRecently[key] = System.currentTimeMillis()
                    }
                    bmp
                }
            } catch (_: OutOfMemoryError) {
                clearMemoryCache()
                failedRecently[key] = System.currentTimeMillis()
                null
            } catch (_: Throwable) {
                failedRecently[key] = System.currentTimeMillis()
                null
            } finally {
                inFlight.remove(key)
            }
        }
        inFlight[key] = deferred
    }

    internal fun buildPrimaryTileUrl(key: MapTileKey): String =
        "https://tile.openstreetmap.org/${key.z}/${key.x}/${key.y}.png"

    internal fun buildFallbackTileUrl(key: MapTileKey): String =
        "https://tile.opentopomap.org/${key.z}/${key.x}/${key.y}.png"

    private fun downloadTile(context: Context, key: MapTileKey): ImageBitmap? {
        val client = getClient(context)
        return fetchAndDecode(client, buildPrimaryTileUrl(key))
            ?: fetchAndDecode(client, buildFallbackTileUrl(key))
    }

    private fun fetchAndDecode(client: OkHttpClient, url: String): ImageBitmap? {
        return try {
            val req = Request.Builder()
                .url(url)
                .cacheControl(
                    CacheControl.Builder()
                        .maxStale(14, TimeUnit.DAYS)
                        .build()
                )
                .header("User-Agent", USER_AGENT)
                .header("Accept", "image/png,image/webp,image/*;q=0.8")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val contentType = resp.header("Content-Type").orEmpty()
                if (contentType.isNotBlank() && !contentType.startsWith("image/", ignoreCase = true)) {
                    return@use null
                }
                val bytes = resp.body?.bytes() ?: return@use null
                if (bytes.size < 100) return@use null
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
                }
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    ?: return@use null
                if (bmp.width < 64 || bmp.height < 64) {
                    bmp.recycle()
                    return@use null
                }
                bmp.asImageBitmap()
            }
        } catch (_: OutOfMemoryError) {
            clearMemoryCache()
            null
        } catch (_: Throwable) {
            null
        }
    }
}
