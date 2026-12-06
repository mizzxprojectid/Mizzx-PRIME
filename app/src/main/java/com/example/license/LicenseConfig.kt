package com.example.license

/**
 * Konfigurasi lisensi.
 *
 * Isi PUBLIC_KEY_HEX dengan keluaran `python tools/license_keygen.py init`
 * (64 karakter hex). Ini PUBLIC key: aman ada di dalam APK.
 * Kunci PRIVAT tidak boleh pernah masuk ke project ini.
 */
object LicenseConfig {
    const val PUBLIC_KEY_HEX = "4e4f7b7c39a7b8ab596d0805a16750a7efc1639fa881c632dd9d545e4c0d0177"   // <-- GANTI setelah menjalankan `init`

    /** Toleransi mundur jam (ms) sebelum dianggap manipulasi jam. */
    const val CLOCK_ROLLBACK_TOLERANCE_MS = 24L * 60 * 60 * 1000
}
