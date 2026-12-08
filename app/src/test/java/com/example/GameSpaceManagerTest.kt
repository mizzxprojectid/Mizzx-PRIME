package com.example

import com.example.data.GamePerformanceProfile
import com.example.gamespace.GameSpaceManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameSpaceManagerTest {

    @Test
    fun buildTuningScript_proGamingIncludesPerformanceModeAndFastAnimations() {
        val script = GameSpaceManager.buildTuningScript(
            profile = GamePerformanceProfile.PRO_GAMING,
            fastAnimations = true,
            targetGamePackage = "com.mobile.legends",
            enableGameMode = true
        )

        assertTrue(script.contains("set-fixed-performance-mode-enabled true"))
        assertTrue(script.contains("window_animation_scale 0.5"))
        assertTrue(script.contains("cmd game mode performance \"com.mobile.legends\""))
    }

    @Test
    fun buildTuningScript_disabledRestoresStandardScalesAndMode() {
        val script = GameSpaceManager.buildTuningScript(
            profile = GamePerformanceProfile.PRO_GAMING,
            fastAnimations = true,
            targetGamePackage = "com.mobile.legends",
            enableGameMode = false
        )

        assertTrue(script.contains("set-fixed-performance-mode-enabled false"))
        assertTrue(script.contains("window_animation_scale 1.0"))
        assertTrue(script.contains("cmd game mode standard \"com.mobile.legends\""))
        assertFalse(script.contains("am kill-all"))
    }

    @Test
    fun buildTuningScript_smoothUiAppliesBlurAndRefreshAndRestoresBlur() {
        val on = GameSpaceManager.buildTuningScript(
            profile = GamePerformanceProfile.BALANCED,
            fastAnimations = false,
            targetGamePackage = "com.mobile.legends",
            enableGameMode = true,
            smoothUi = true
        )
        assertTrue(on.contains("disable_window_blurs 1"))
        assertTrue(on.contains("peak_refresh_rate 120.0"))
        assertTrue(on.contains("orig_blur="))

        val userHz = GameSpaceManager.buildTuningScript(
            profile = GamePerformanceProfile.BALANCED,
            fastAnimations = false,
            enableGameMode = true,
            refreshRateHz = "60",
            smoothUi = true
        )
        assertFalse(userHz.contains("peak_refresh_rate 120.0"))

        val off = GameSpaceManager.buildTuningScript(
            profile = GamePerformanceProfile.BALANCED,
            fastAnimations = false,
            targetGamePackage = "com.mobile.legends",
            enableGameMode = false
        )
        assertTrue(off.contains("has_blur"))
        assertFalse(off.contains("disable_window_blurs 1"))
    }

    @Test
    fun isGameApplication_recognizesPopularGamePackages() {
        assertTrue(GameSpaceManager.isGameApplication(null, "com.mobile.legends"))
        assertTrue(GameSpaceManager.isGameApplication(null, "com.dts.freefireth"))
        assertTrue(GameSpaceManager.isGameApplication(null, "com.dts.freefiremax"))
        assertFalse(GameSpaceManager.isGameApplication(null, "com.android.settings"))
    }
}
