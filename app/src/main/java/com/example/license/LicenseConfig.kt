package com.example.license

/**
 * Konfigurasi lisensi.
 *
 * Isi PUBLIC_KEY_HEX dengan keluaran `python tools/license_keygen.py init`
 * (64 karakter hex). Ini PUBLIC key: aman ada di dalam APK.
 * Kunci PRIVAT tidak boleh pernah masuk ke project ini.
 */
object LicenseConfig {
    const val PUBLIC_KEY_HEX = "280cea806b5a21a104797a1c3ca97b7c8570c3b2f6fb0e17a4cf3076d82280b6"   // <-- GANTI setelah menjalankan `init`

    /** Toleransi mundur jam (ms) sebelum dianggap manipulasi jam. */
    const val CLOCK_ROLLBACK_TOLERANCE_MS = 24L * 60 * 60 * 1000
}
