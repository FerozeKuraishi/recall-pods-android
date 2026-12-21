package app.recall.pods

import app.recall.pods.ai.Compatibility
import app.recall.pods.ai.DeviceFacts
import app.recall.pods.ai.DeviceProfiler
import app.recall.pods.ai.DeviceTier
import app.recall.pods.ai.ModelCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceProfilerTest {
    private val lowRam = DeviceFacts(
        totalRamMb = 4096, availRamMb = 1200, freeDiskMb = 8000,
        isLowRamDevice = false, supportedAbis = listOf("arm64-v8a"), isEmulator = false,
    )
    private val midRange = DeviceFacts(
        totalRamMb = 8192, availRamMb = 3500, freeDiskMb = 32000,
        isLowRamDevice = false, supportedAbis = listOf("arm64-v8a"), isEmulator = false,
    )
    private val flagship16g = DeviceFacts(
        totalRamMb = 16384, availRamMb = 9000, freeDiskMb = 120000,
        isLowRamDevice = false, supportedAbis = listOf("arm64-v8a"), isEmulator = false,
    )
    private val arm32 = DeviceFacts(
        totalRamMb = 6144, availRamMb = 2000, freeDiskMb = 16000,
        isLowRamDevice = false, supportedAbis = listOf("armeabi-v7a"), isEmulator = false,
    )

    @Test fun classifiesDeviceTiers() {
        assertEquals(DeviceTier.LOW_RAM, DeviceProfiler.classifyTier(lowRam))
        assertEquals(DeviceTier.MID_RANGE, DeviceProfiler.classifyTier(midRange))
        assertEquals(DeviceTier.HIGH_RAM, DeviceProfiler.classifyTier(flagship16g))
        assertEquals(DeviceTier.LOW_RAM, DeviceProfiler.classifyTier(midRange.copy(isLowRamDevice = true)))
    }

    @Test fun checksAbiSupportForLiteRt() {
        assertTrue(midRange.supportsLiteRtLm)
        assertTrue(midRange.copy(supportedAbis = listOf("x86_64")).supportsLiteRtLm)
        assertFalse(arm32.supportsLiteRtLm)
    }

    @Test fun assessesModelCompatibilityAcrossTiers() {
        val e2b = ModelCatalog.builtIn.first { it.id == ModelCatalog.GEMMA_4_E2B_ID }
        val e4b = ModelCatalog.builtIn.first { it.id == ModelCatalog.GEMMA_4_E4B_ID }
        val granite350 = ModelCatalog.builtIn.first { it.id == ModelCatalog.GRANITE_4_350M_ID }
        val nano = ModelCatalog.builtIn.first { it.id == ModelCatalog.GEMINI_NANO_ID }
        val http = ModelCatalog.builtIn.first { it.id == ModelCatalog.LOCAL_HTTP_ID }

        assertEquals(Compatibility.RECOMMENDED, DeviceProfiler.assess(lowRam, granite350))
        assertEquals(Compatibility.LOW_RAM, DeviceProfiler.assess(lowRam, e2b))
        assertEquals(Compatibility.RECOMMENDED, DeviceProfiler.assess(midRange, e2b))
        assertEquals(Compatibility.LOW_RAM, DeviceProfiler.assess(midRange, e4b))
        assertEquals(Compatibility.RECOMMENDED, DeviceProfiler.assess(flagship16g, e4b))
        assertEquals(Compatibility.UNSUPPORTED, DeviceProfiler.assess(arm32, e2b))
        assertEquals(Compatibility.RECOMMENDED, DeviceProfiler.assess(flagship16g, nano, aiCoreAvailable = true))
        assertEquals(Compatibility.COMPATIBLE, DeviceProfiler.assess(arm32, http))
    }

    @Test fun scalesContextBudgetToDeviceRam() {
        val e2b = ModelCatalog.builtIn.first { it.id == ModelCatalog.GEMMA_4_E2B_ID }
        assertEquals(2048, DeviceProfiler.contextBudget(lowRam, e2b))
        assertEquals(4096, DeviceProfiler.contextBudget(midRange, e2b))
        assertEquals(8192, DeviceProfiler.contextBudget(flagship16g, e2b))
    }
}
