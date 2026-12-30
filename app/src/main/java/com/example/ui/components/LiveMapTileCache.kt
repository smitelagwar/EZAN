package com.example.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class MapTileKey(
    val z: Int,
    val x: Int,
    val y: Int,
    val darkTheme: Boolean
)

data class CachedTileMatch(
    val bitmap: ImageBitmap,
    val isExact: Boolean,
    val srcFracX: Float,
    val srcFracY: Float,
    val srcFracSize: Float
)

/**
 * Lightweight, zero-API-key Slippy Map Tile Cache & Pyramid Loader for Jetpack Compose Canvas.
 *
 * - Uses CartoDB Dark Matter (@2x retina) in dark mode and CartoDB Voyager (@2x retina) in light mode,
 *   with automatic OpenStreetMap fallback.
 * - Combines an in-memory 110-tile LruCache with a 24 MB OkHttp HTTP disk cache so revisited
 *   provinces and districts appear in 0 ms.
 * - Supports instant parent-tile pyramid upscaling while higher-zoom child tiles stream in,
 *   eliminating blank flashes during van Wijk & Nuij flyTo animations.
 * - Fails silently and gracefully when offline so the bundled vector Turkey map remains crisp.
 */
object LiveMapTileCache {

    private const val MAX_MEMORY_TILES = 110
    private const val DISK_CACHE_BYTES = 24L * 1024L * 1024L
    private const val USER_AGENT = "VakitTurkeyPrayerApp/1.0 (Android; Turkey Ezan Times)"
    private val SUBDOMAINS = arrayOf("a", "b", "c", "d")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val concurrencyGate = Semaphore(6)
    private val memoryCache = LruCache<MapTileKey, ImageBitmap>(MAX_MEMORY_TILES)
    private val inFlight = ConcurrentHashMap<MapTileKey, Deferred<ImageBitmap?>>()
    private val failedRecently = ConcurrentHashMap<MapTileKey, Long>()
    private val clientLock = Any()

    @Volatile
    private var httpClient: OkHttpClient? = null

    private val _tileUpdateTick = MutableStateFlow(0)
    val tileUpdateTick: StateFlow<Int> = _tileUpdateTick.asStateFlow()

    private fun getClient(context: Context): OkHttpClient {
        httpClient?.let { return it }
        synchronized(clientLock) {
            httpClient?.let { return it }
            val cacheDir = File(context.applicationContext.cacheDir, "vakit_map_tiles_v1")
            val built = OkHttpClient.Builder()
                .cache(Cache(cacheDir, DISK_CACHE_BYTES))
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .build()
            httpClient = built
            return built
        }
    }

    fun getMemoryCached(key: MapTileKey): ImageBitmap? = synchronized(memoryCache) {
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
            val ancestorKey = MapTileKey(ancestorZ, ax, ay, key.darkTheme)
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
     * Requests a tile asynchronously if it is not yet in memory or already downloading.
     */
    fun requestTile(context: Context, key: MapTileKey) {
        val maxIndex = (1 shl key.z) - 1
        if (key.z < 2 || key.z > 16 || key.x < 0 || key.x > maxIndex || key.y < 0 || key.y > maxIndex) {
            return
        }
        if (getMemoryCached(key) != null) return
        val lastFail = failedRecently[key]
        if (lastFail != null && System.currentTimeMillis() - lastFail < 25_000L) return
        if (inFlight.containsKey(key)) return

        val appCtx = context.applicationContext
        val deferred = scope.async {
            try {
                concurrencyGate.withPermit {
                    val bmp = downloadTile(appCtx, key)
                    if (bmp != null) {
                        synchronized(memoryCache) {
                            memoryCache.put(key, bmp)
                        }
                        failedRecently.remove(key)
                        _tileUpdateTick.value = _tileUpdateTick.value + 1
                    } else {
                        failedRecently[key] = System.currentTimeMillis()
                    }
                    bmp
                }
            } finally {
                inFlight.remove(key)
            }
        }
        inFlight[key] = deferred
    }

    /**
     * Pre-warms Turkey's z=5 overview tiles (6 lightweight tiles covering all 81 provinces)
     * so the live map layer appears immediately without waiting for the first pan.
     */
    fun prewarmTurkeyOverview(context: Context, darkTheme: Boolean) {
        scope.launch {
            for (x in 18..20) {
                for (y in 11..12) {
                    requestTile(context, MapTileKey(5, x, y, darkTheme))
                }
            }
        }
    }

    private fun downloadTile(context: Context, key: MapTileKey): ImageBitmap? {
        val client = getClient(context)
        val sub = SUBDOMAINS[Math.floorMod(key.x + key.y, SUBDOMAINS.size)]
        val primaryUrl = if (key.darkTheme) {
            "https://$sub.basemaps.cartocdn.com/dark_all/${key.z}/${key.x}/${key.y}@2x.png"
        } else {
            "https://$sub.basemaps.cartocdn.com/rastertiles/voyager/${key.z}/${key.x}/${key.y}@2x.png"
        }
        val fallbackUrl = "https://tile.openstreetmap.org/${key.z}/${key.x}/${key.y}.png"

        return fetchAndDecode(client, primaryUrl) ?: fetchAndDecode(client, fallbackUrl)
    }

    private fun fetchAndDecode(client: OkHttpClient, url: String): ImageBitmap? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "image/png,image/*;q=0.9")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bytes = resp.body?.bytes() ?: return@use null
                if (bytes.isEmpty()) return@use null
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
                }
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    ?: return@use null
                bmp.asImageBitmap()
            }
        }.getOrNull()
    }
}
