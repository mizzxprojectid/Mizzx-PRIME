package com.example.tweak

/** Game yang bisa dijadikan target tweak tekstur / Mode Ringan. */
data class TextureTarget(val packageName: String, val appName: String)

enum class TextureLevel(
    val label: String,
    val lodBias: Float,
    val sharpPixel: Boolean,
    val hardMipBoundary: Boolean
) {
    ASLI("Asli", 0.0f, false, false),
    RINGAN("Ringan", 1.5f, false, false),
    RETRO("Retro", 3.0f, true, false),
    KOTAK("Kotak", 4.5f, true, true),
    EKSTREM("Ekstrem", 6.0f, true, true)
}

enum class LightModeScale(val label: String, val scaleFactor: Float, val desc: String) {
    NORMAL("100% (Asli)", 1.0f, "Resolusi render bawaan game."),
    HEMAT("85% (Ringan)", 0.85f, "Sedikit menurunkan resolusi render agar FPS stabil."),
    PERFORMA("75% (Kentang)", 0.75f, "Mengurangi beban GPU secara signifikan."),
    ULTRA_RINGAN("60% (Ekstrem)", 0.60f, "Maksimal FPS untuk HP RAM kecil / GPU lemah.")
}

object TextureTweakManager {

    /** Package Free Fire ori & Free Fire MAX, dipakai sebagai target gabungan. */
    val FREE_FIRE_PACKAGES: List<String> = listOf(
        "com.dts.freefireth",   // Free Fire (ori)
        "com.dts.freefiremax"   // Free Fire MAX
    )

    /** Kompatibel dengan pemanggil lama: satu package. */
    fun buildTextureCommands(
        packageName: String,
        lodBias: Float,
        sharpPixel: Boolean,
        hardMipBoundary: Boolean,
        renderScale: Float = 1.0f
    ): List<String> = buildTextureCommands(
        packageNames = listOf(packageName),
        lodBias = lodBias,
        sharpPixel = sharpPixel,
        hardMipBoundary = hardMipBoundary,
        renderScale = renderScale
    )

    /** Satu atau beberapa package sekaligus (mis. FF ori + FF MAX). */
    fun buildTextureCommands(
        packageNames: List<String>,
        lodBias: Float,
        sharpPixel: Boolean,
        hardMipBoundary: Boolean,
        renderScale: Float = 1.0f
    ): List<String> {
        val pkgs = packageNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (pkgs.isEmpty()) return emptyList()

        val cmds = mutableListOf<String>()

        val isDefault = lodBias == 0.0f && !sharpPixel && !hardMipBoundary && renderScale == 1.0f
        if (isDefault) {
            cmds.add("setprop debug.angle.feature_overrides_enabled \"\"")
            cmds.add("setprop debug.angle.feature_overrides_disabled \"\"")
            cmds.add("setprop debug.hwui.texture_lod_bias 0")
            cmds.add("setprop debug.gles.texture_lod_bias 0")
            cmds.add("setprop debug.gles.force_nearest_mipmap 0")
            cmds.add("settings delete global angle_gl_driver_selection_pkgs")
            cmds.add("settings delete global angle_gl_driver_selection_values")
            pkgs.forEach { cmds.add("cmd game set --mode standard $it") }
            return cmds
        }

        // 1. Aktifkan driver ANGLE pada semua game target (daftar dipisah koma, nilai sejajar per package)
        cmds.add("settings put global angle_gl_driver_selection_pkgs ${pkgs.joinToString(",")}")
        cmds.add("settings put global angle_gl_driver_selection_values ${pkgs.joinToString(",") { "angle" }}")

        // 2. Atur LOD Bias (semakin besar nilainya, semakin besar kotak teksturnya)
        cmds.add("setprop debug.hwui.texture_lod_bias $lodBias")
        cmds.add("setprop debug.gles.texture_lod_bias $lodBias")

        // 3. Atur Piksel Tajam (Nearest Neighbor) & Batas Jarak Tegas (No Trilinear)
        val disabledOverrides = mutableListOf<String>()
        if (sharpPixel) {
            disabledOverrides.add("supports_linear_filtering")
            cmds.add("setprop debug.hwui.filter_trilinear false")
        }
        if (hardMipBoundary) {
            disabledOverrides.add("supports_trilinear_filtering")
            cmds.add("setprop debug.gles.force_nearest_mipmap 1")
        } else {
            cmds.add("setprop debug.gles.force_nearest_mipmap 0")
        }

        cmds.add(
            if (disabledOverrides.isNotEmpty())
                "setprop debug.angle.feature_overrides_disabled ${disabledOverrides.joinToString(":")}"
            else
                "setprop debug.angle.feature_overrides_disabled \"\""
        )

        // 4. Mode Ringan (Game Intervention API Android 12+ untuk render scale)
        cmds.addAll(buildLightModeCommands(pkgs, renderScale))

        return cmds
    }

    /** Perintah Mode Ringan (downscale resolusi) untuk satu atau beberapa package. */
    fun buildLightModeCommands(packageNames: List<String>, renderScale: Float): List<String> {
        val pkgs = packageNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        return pkgs.flatMap { pkg ->
            if (renderScale < 1.0f) {
                listOf(
                    "cmd game mode performance $pkg",
                    "cmd game set --mode performance --downscale $renderScale $pkg"
                )
            } else {
                listOf("cmd game set --mode standard $pkg")
            }
        }
    }
}
