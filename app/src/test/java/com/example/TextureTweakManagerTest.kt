package com.example

import com.example.tweak.TextureTweakManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextureTweakManagerTest {

    private val ff = "com.dts.freefireth"
    private val max = "com.dts.freefiremax"

    @Test
    fun singlePackage_stillWorksForFreeFireMax() {
        val cmds = TextureTweakManager.buildTextureCommands(max, 4.5f, true, true, 0.85f)
        assertTrue(cmds.contains("settings put global angle_gl_driver_selection_pkgs $max"))
        assertTrue(cmds.any { it.contains("--downscale 0.85 $max") })
    }

    @Test
    fun bothFreeFire_appliesAngleAndGameModeToEachPackage() {
        val cmds = TextureTweakManager.buildTextureCommands(
            TextureTweakManager.FREE_FIRE_PACKAGES, 4.5f, true, true, 0.75f
        )
        assertTrue(cmds.contains("settings put global angle_gl_driver_selection_pkgs $ff,$max"))
        assertTrue(cmds.contains("settings put global angle_gl_driver_selection_values angle,angle"))
        assertTrue(cmds.any { it.endsWith("--downscale 0.75 $ff") })
        assertTrue(cmds.any { it.endsWith("--downscale 0.75 $max") })
    }

    @Test
    fun resetBothFreeFire_restoresStandardModeForEach() {
        val cmds = TextureTweakManager.buildTextureCommands(
            TextureTweakManager.FREE_FIRE_PACKAGES, 0f, false, false, 1.0f
        )
        assertTrue(cmds.contains("cmd game set --mode standard $ff"))
        assertTrue(cmds.contains("cmd game set --mode standard $max"))
        assertTrue(cmds.contains("settings delete global angle_gl_driver_selection_pkgs"))
    }

    @Test
    fun lightMode_standardWhenScaleIsOne_andEmptyListIsNoop() {
        assertEquals(
            listOf("cmd game set --mode standard $max"),
            TextureTweakManager.buildLightModeCommands(listOf(max), 1.0f)
        )
        assertTrue(TextureTweakManager.buildTextureCommands(emptyList(), 3f, true, true).isEmpty())
    }
}
