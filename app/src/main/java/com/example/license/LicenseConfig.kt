package com.example.license

/**
 * Konfigurasi lisensi.
 *
 * Isi PUBLIC_KEY_HEX dengan keluaran `python tools/license_keygen.py init`
 * (64 karakter hex). Ini PUBLIC key: aman ada di dalam APK.
 * Kunci PRIVAT tidak boleh pernah masuk ke project ini.
 */
object LicenseConfig {
    const val PUBLIC_KEY_HEX = "b1503c929985273d07f6704f9e794f1acd1379f591e968441eca58a2c433d6ee"   // <-- GANTI setelah menjalankan `init`

    /** Toleransi mundur jam (ms) sebelum dianggap manipulasi jam. */
    const val CLOCK_ROLLBACK_TOLERANCE_MS = 24L * 60 * 60 * 1000
}
