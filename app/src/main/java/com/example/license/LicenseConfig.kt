package com.example.license

/**
 * Konfigurasi lisensi.
 *
 * Isi PUBLIC_KEY_HEX dengan keluaran `python tools/license_keygen.py init`
 * (64 karakter hex). Ini PUBLIC key: aman ada di dalam APK.
 * Kunci PRIVAT tidak boleh pernah masuk ke project ini.
 */
object LicenseConfig {
    const val PUBLIC_KEY_HEX = "26af5deff0185caca72609c7268d15250dbaf8256f490245dc4ea88c7162fa3c"   // <-- GANTI setelah menjalankan `init`

    /** Toleransi mundur jam (ms) sebelum dianggap manipulasi jam. */
    const val CLOCK_ROLLBACK_TOLERANCE_MS = 24L * 60 * 60 * 1000
}
