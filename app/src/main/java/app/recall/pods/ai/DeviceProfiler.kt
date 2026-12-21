package app.recall.pods.ai

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs

enum class DeviceTier(val label: String) {
    LOW_RAM("Entry (<= 4 GB)"),
    MID_RANGE("Mid-range (6-8 GB)"),
    HIGH_RAM("High RAM (12+ GB)"),
}

/** Pure data snapshot of device capabilities; unit-testable on the JVM without Android APIs. */
data class DeviceFacts(
    val totalRamMb: Int,
    val availRamMb: Int,
    val freeDiskMb: Long,
    val isLowRamDevice: Boolean,
    val supportedAbis: List<String>,
    val isEmulator: Boolean,
) {
    val supportsLiteRtLm: Boolean
        get() = supportedAbis.any { it == "arm64-v8a" || it == "x86_64" }

    val primaryAbi: String
        get() = supportedAbis.firstOrNull() ?: "unknown"
}

object DeviceProfiler {
    fun inspect(context: Context): DeviceFacts {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mem = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mem)
        val stat = StatFs(context.filesDir.path)
        val freeMb = stat.availableBytes / (1024L * 1024L)
        val abis = Build.SUPPORTED_ABIS.toList()
        val emulator = Build.FINGERPRINT.contains("generic", ignoreCase = true) ||
            Build.FINGERPRINT.contains("emulator", ignoreCase = true) ||
            Build.MODEL.contains("sdk_gphone", ignoreCase = true) ||
            Build.HARDWARE.contains("ranchu", ignoreCase = true) ||
            Build.HARDWARE.contains("goldfish", ignoreCase = true) ||
            abis.firstOrNull() == "x86_64"
        return DeviceFacts(
            totalRamMb = (mem.totalMem / (1024L * 1024L)).toInt(),
            availRamMb = (mem.availMem / (1024L * 1024L)).toInt(),
            freeDiskMb = freeMb,
            isLowRamDevice = am.isLowRamDevice,
            supportedAbis = abis,
            isEmulator = emulator,
        )
    }

    fun classifyTier(facts: DeviceFacts): DeviceTier = when {
        facts.isLowRamDevice || facts.totalRamMb <= 4800 -> DeviceTier.LOW_RAM
        facts.totalRamMb >= 10_500 -> DeviceTier.HIGH_RAM
        else -> DeviceTier.MID_RANGE
    }

    fun assess(facts: DeviceFacts, spec: ModelSpec, aiCoreAvailable: Boolean = false, aiCoreSupported: Boolean = aiCoreAvailable): Compatibility {
        return when (spec.runtime) {
            RuntimeKind.LOCAL_HTTP -> Compatibility.COMPATIBLE
            RuntimeKind.MLKIT_GENAI -> when {
                aiCoreAvailable -> Compatibility.RECOMMENDED
                aiCoreSupported && !facts.isLowRamDevice && facts.totalRamMb >= spec.minRamMb -> Compatibility.COMPATIBLE
                else -> Compatibility.UNSUPPORTED
            }
            RuntimeKind.LITERT_LM -> {
                if (!facts.supportsLiteRtLm) return Compatibility.UNSUPPORTED
                val tier = classifyTier(facts)
                when {
                    facts.totalRamMb < spec.minRamMb -> Compatibility.LOW_RAM
                    tier == DeviceTier.LOW_RAM && spec.minRamMb <= 3500 -> Compatibility.RECOMMENDED
                    tier == DeviceTier.MID_RANGE && spec.id == ModelCatalog.GEMMA_4_E2B_ID -> Compatibility.RECOMMENDED
                    tier == DeviceTier.HIGH_RAM && (spec.id == ModelCatalog.GEMMA_4_E2B_ID || spec.id == ModelCatalog.GEMMA_4_E4B_ID) ->
                        Compatibility.RECOMMENDED
                    else -> Compatibility.COMPATIBLE
                }
            }
        }
    }

    /** Context window budget scaled safely to device RAM and the model's advertised window. */
    fun contextBudget(facts: DeviceFacts, spec: ModelSpec): Int {
        val cap = when (classifyTier(facts)) {
            DeviceTier.LOW_RAM -> 2048
            DeviceTier.MID_RANGE -> 4096
            DeviceTier.HIGH_RAM -> 8192
        }
        return minOf(spec.contextTokens, cap)
    }
}
