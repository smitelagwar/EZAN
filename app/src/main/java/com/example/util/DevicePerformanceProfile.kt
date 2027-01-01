package com.example.util

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import com.example.model.PerformanceMode

/**
 * Hardware capability snapshot used to implement Dual-Tier Progressive Quality:
 * - Modern phones (Android 9+ with > 2.5 GB RAM and normal heap) stay on **Full Modern Quality**
 *   with zero visual or animation compromises.
 * - Older or constrained devices (Android 6.0-8.1 [API 23-27], Android Go / low-RAM flag,
 *   <= 2.5 GB total RAM, or <= 192 MB app heap) automatically receive **Lightweight Mode** unless
 *   the user explicitly overrides it in Settings.
 */
data class DeviceHardwareProfile(
    val sdkInt: Int,
    val isLowRamDevice: Boolean,
    val totalRamMb: Long,
    val maxHeapMb: Long,
    val cpuCores: Int,
    val autoRecommendsLightweight: Boolean
)

object DevicePerformanceProfile {

    private const val LEGACY_SDK_THRESHOLD = Build.VERSION_CODES.O_MR1 // API 27 (Android 8.1)
    private const val LOW_TOTAL_RAM_MB_THRESHOLD = 3_200L // ~3 GB budget phones and below
    private const val LOW_APP_HEAP_MB_THRESHOLD = 192L

    @Volatile
    private var cachedProfile: DeviceHardwareProfile? = null
    private val lock = Any()

    fun inspect(context: Context): DeviceHardwareProfile {
        cachedProfile?.let { return it }
        synchronized(lock) {
            cachedProfile?.let { return it }
            val appCtx = context.applicationContext
            val am = appCtx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val isLowRam = runCatching { am?.isLowRamDevice == true }.getOrDefault(false)
            val totalRamMb = runCatching {
                val memInfo = ActivityManager.MemoryInfo()
                am?.getMemoryInfo(memInfo)
                if (memInfo.totalMem > 0L) memInfo.totalMem / (1024L * 1024L) else 0L
            }.getOrDefault(0L)
            val maxHeapMb = runCatching {
                val bytes = Runtime.getRuntime().maxMemory()
                if (bytes in 1L until Long.MAX_VALUE) bytes / (1024L * 1024L) else 0L
            }.getOrDefault(0L)
            val cores = runCatching { Runtime.getRuntime().availableProcessors() }.getOrDefault(4)

            val profile = evaluate(
                sdkInt = Build.VERSION.SDK_INT,
                isLowRamDevice = isLowRam,
                totalRamMb = totalRamMb,
                maxHeapMb = maxHeapMb,
                cpuCores = cores
            )
            cachedProfile = profile
            return profile
        }
    }

    /**
     * Pure deterministic evaluator (directly unit-testable across simulated hardware tiers).
     */
    fun evaluate(
        sdkInt: Int,
        isLowRamDevice: Boolean,
        totalRamMb: Long,
        maxHeapMb: Long,
        cpuCores: Int
    ): DeviceHardwareProfile {
        val isLegacyApi = sdkInt <= LEGACY_SDK_THRESHOLD
        val isConstrainedRam = totalRamMb in 1L..LOW_TOTAL_RAM_MB_THRESHOLD
        val isConstrainedHeap = maxHeapMb in 1L..LOW_APP_HEAP_MB_THRESHOLD
        val autoLightweight = isLowRamDevice || isLegacyApi || isConstrainedRam || isConstrainedHeap

        return DeviceHardwareProfile(
            sdkInt = sdkInt,
            isLowRamDevice = isLowRamDevice,
            totalRamMb = totalRamMb,
            maxHeapMb = maxHeapMb,
            cpuCores = cpuCores.coerceAtLeast(1),
            autoRecommendsLightweight = autoLightweight
        )
    }

    fun isLegacyOrLowEndDevice(context: Context): Boolean =
        inspect(context).autoRecommendsLightweight

    fun resolveLightweightMode(
        mode: PerformanceMode,
        profile: DeviceHardwareProfile
    ): Boolean = when (mode) {
        PerformanceMode.LIGHTWEIGHT -> true
        PerformanceMode.FULL_QUALITY -> false
        PerformanceMode.AUTO -> profile.autoRecommendsLightweight
    }

    fun resolveLightweightMode(
        context: Context,
        mode: PerformanceMode
    ): Boolean = resolveLightweightMode(mode, inspect(context))

    internal fun resetCacheForTest() {
        synchronized(lock) {
            cachedProfile = null
        }
    }
}
