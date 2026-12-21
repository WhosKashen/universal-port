package com.universalport.device

import com.universalport.components.Compat
import com.universalport.components.ComponentCategory
import com.universalport.components.ComponentManifest
import com.universalport.components.DeviceProfile
import com.universalport.components.Resolver
import com.universalport.settings.AppSettings
import org.junit.Assert.*
import org.junit.Test

class GpuVendorTest {
    @Test fun maliMapsToArmNotQualcomm() {
        assertEquals("arm", GpuVendor.fromGlStrings("ARM", "Mali-G57 MC1"))
        assertEquals("qualcomm", GpuVendor.fromGlStrings("Qualcomm", "Adreno (TM) 650"))
        assertNull(GpuVendor.fromGlStrings(null, null))
        assertNull(GpuVendor.fromGlStrings("Acme", "Widget GPU"))
    }

    @Test fun turnipStyleComponentIsIncompatibleOnMali() {
        val turnip = ComponentManifest("turnip", "Turnip", "1.0", ComponentCategory.GRAPHICS, "d", "arm64-v8a", 26,
            listOf("qualcomm"), emptyList(), emptyList(), "https://x.invalid/t.zip", "a".repeat(64), "s", "MIT", 1, "")
        val mali = DeviceProfile(listOf("arm64-v8a"), 33, GpuVendor.fromGlStrings("ARM", "Mali-G57"), 1L shl 30)
        assertEquals(Compat.INCOMPATIBLE, Resolver.checkCompat(turnip, mali).state)
    }

    @Test fun settingsDefaultsAreSafeAndSanitized() {
        val d = AppSettings()
        assertFalse(d.lowEndEnabled)
        val s = AppSettings(concurrentDownloads = 99, fpsLimit = 37).sanitized()
        assertEquals(4, s.concurrentDownloads)
        assertEquals(30, s.fpsLimit)
    }
}
