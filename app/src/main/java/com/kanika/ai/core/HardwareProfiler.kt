package com.kanika.ai.core

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs

enum class WorkstationTier(val label: String, val specSummary: String) {
    MOBILE_EDGE("Mobile Edge (Current)", "On-device ARM64 CPU/RAM execution"),
    WORKSTATION_MID("Future Workstation Tier A", "32–64 GB System RAM • 24–64 GB GPU VRAM"),
    WORKSTATION_ULTRA("Future Workstation Tier B", "128–256 GB System RAM • 128–256 GB GPU VRAM")
}

data class HardwareProfile(
    val deviceModel: String,
    val androidVersion: String,
    val cpuCores: Int,
    val supportedAbis: String,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val isLowMemory: Boolean,
    val totalStorageGb: Double,
    val freeStorageGb: Double,
    val gpuVramStatus: String,
    val currentTier: WorkstationTier
)

object HardwareProfiler {

    fun inspect(context: Context): HardwareProfile {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)

        val totalRamMb = if (memInfo.totalMem > 0) memInfo.totalMem / (1024L * 1024L)
        else Runtime.getRuntime().maxMemory() / (1024L * 1024L)

        val availableRamMb = if (memInfo.availMem > 0) memInfo.availMem / (1024L * 1024L)
        else (Runtime.getRuntime().freeMemory() / (1024L * 1024L))

        val statFs = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        val totalStorageGb = if (statFs != null) statFs.totalBytes / (1024.0 * 1024.0 * 1024.0) else 0.0
        val freeStorageGb = if (statFs != null) statFs.availableBytes / (1024.0 * 1024.0 * 1024.0) else 0.0

        val manufacturer = Build.MANUFACTURER?.replaceFirstChar { it.uppercase() } ?: "Android"
        val model = Build.MODEL ?: "Device"

        return HardwareProfile(
            deviceModel = "$manufacturer $model".trim(),
            androidVersion = "Android ${Build.VERSION.RELEASE ?: "Unknown"} (SDK ${Build.VERSION.SDK_INT})",
            cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
            supportedAbis = Build.SUPPORTED_ABIS?.joinToString(", ").orEmpty().ifBlank { "arm64-v8a" },
            totalRamMb = totalRamMb,
            availableRamMb = availableRamMb,
            isLowMemory = memInfo.lowMemory,
            totalStorageGb = totalStorageGb,
            freeStorageGb = freeStorageGb,
            gpuVramStatus = "Mobile SoC GPU (Dedicated Desktop VRAM: Not Present — Workstation Expansion Ready)",
            currentTier = WorkstationTier.MOBILE_EDGE
        )
    }

    fun formatRamSummary(profile: HardwareProfile): String {
        val totalGb = profile.totalRamMb / 1024.0
        val availGb = profile.availableRamMb / 1024.0
        return "${"%.1f".format(availGb)} GB free / ${"%.1f".format(totalGb)} GB RAM"
    }

    fun formatStorageSummary(profile: HardwareProfile): String {
        return "${"%.1f".format(profile.freeStorageGb)} GB free / ${"%.1f".format(profile.totalStorageGb)} GB"
    }
}
