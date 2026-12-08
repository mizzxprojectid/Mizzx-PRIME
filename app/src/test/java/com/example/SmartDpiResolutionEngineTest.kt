package com.example

import com.example.smartdpi.PhysicalDisplayInfo
import com.example.smartdpi.SmartDpiResolutionEngine
import com.example.smartdpi.SmartSwitchProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartDpiResolutionEngineTest {

    // 720x1600 @ 320dpi -> 360dp
    private val display = PhysicalDisplayInfo(720, 1600, 320, 360)

    @Test
    fun parsePhysicalDisplay_ignoresOverrideLines() {
        val parsed = SmartDpiResolutionEngine.parsePhysicalDisplay(
            "Physical size: 720x1600\nOverride size: 1260x2800\n",
            "Physical density: 320\nOverride density: 197\n"
        )
        assertNotNull(parsed)
        assertEquals(720, parsed!!.widthPx)
        assertEquals(1600, parsed.heightPx)
        assertEquals(320, parsed.densityDpi)
        assertEquals(360, parsed.defaultSmallestWidthDp)
    }

    @Test
    fun parsePhysicalDisplay_returnsNullOnGarbage() {
        assertNull(SmartDpiResolutionEngine.parsePhysicalDisplay("error", "error"))
        assertNull(SmartDpiResolutionEngine.parsePhysicalDisplay("Physical size: 720x1600", ""))
    }

    @Test
    fun calculateTargetDensity_followsWidthAndClampsSw() {
        assertEquals(177, SmartDpiResolutionEngine.calculateTargetDensity(650, 720)) // 720*160/650
        assertEquals(288, SmartDpiResolutionEngine.calculateTargetDensity(400, 720))
        // sw di luar 400..1100 dijepit
        assertEquals(
            SmartDpiResolutionEngine.calculateTargetDensity(400, 720),
            SmartDpiResolutionEngine.calculateTargetDensity(100, 720)
        )
        assertEquals(
            SmartDpiResolutionEngine.calculateTargetDensity(1100, 720),
            SmartDpiResolutionEngine.calculateTargetDensity(5000, 720)
        )
    }

    @Test
    fun presets_keepAspectRatioWithEvenHeights() {
        val presets = SmartDpiResolutionEngine.getPresets(display)
        assertEquals("default", presets.first().id)
        assertNull(presets.first().width)
        presets.drop(1).forEach { p ->
            assertTrue(p.height!! % 2 == 0)
        }
        val p720 = presets.first { it.id == "res_720" }
        assertEquals(720, p720.width)
        assertEquals(1600, p720.height)
    }

    @Test
    fun openCommand_defaultPreset_resetsSizeAndUsesPhysicalWidth() {
        val cmd = SmartDpiResolutionEngine.buildOpenGameCommand(display, SmartSwitchProfile(openGameSwDp = 650))
        assertEquals("wm size reset && wm density 177", cmd)
    }

    @Test
    fun openCommand_customResolution_usesCustomWidthForDensity() {
        val profile = SmartSwitchProfile(
            selectedPresetId = "res_1260",
            customWidth = 1260,
            customHeight = 2800,
            openGameSwDp = 650
        )
        val cmd = SmartDpiResolutionEngine.buildOpenGameCommand(display, profile)
        assertEquals("wm size 1260x2800 && wm density 310", cmd) // 1260*160/650
    }

    @Test
    fun closeCommand_nullOrDefaultSw_isFullReset() {
        assertEquals(
            "wm size reset && wm density reset",
            SmartDpiResolutionEngine.buildCloseGameCommand(display, SmartSwitchProfile(closeGameSwDp = null))
        )
        assertEquals(
            "wm size reset && wm density reset",
            SmartDpiResolutionEngine.buildCloseGameCommand(display, SmartSwitchProfile(closeGameSwDp = 360))
        )
    }

    @Test
    fun closeCommand_customSw_resetsSizeThenSetsDensityFromPhysicalWidth() {
        val cmd = SmartDpiResolutionEngine.buildCloseGameCommand(display, SmartSwitchProfile(closeGameSwDp = 480))
        assertEquals("wm size reset && wm density 240", cmd)
    }

    @Test
    fun swRange_is400To1100() {
        assertTrue(SmartDpiResolutionEngine.isValidSw(400))
        assertTrue(SmartDpiResolutionEngine.isValidSw(1100))
        assertFalse(SmartDpiResolutionEngine.isValidSw(399))
        assertFalse(SmartDpiResolutionEngine.isValidSw(1101))
    }

    @Test
    fun targetPackages_defaultsToFreeFirePairWhenNothingPinned() {
        assertEquals(
            setOf("com.dts.freefireth", "com.dts.freefiremax"),
            SmartDpiResolutionEngine.resolveTargetPackages(emptySet())
        )
        assertEquals(
            setOf("com.mobile.legends"),
            SmartDpiResolutionEngine.resolveTargetPackages(setOf("com.mobile.legends"))
        )
    }
}
