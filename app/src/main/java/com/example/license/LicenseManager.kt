package com.example.license

import android.content.Context
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.util.UUID

/**
 * Penyimpanan + pemeriksaan lisensi di perangkat.
 * Key SELALU diverifikasi ulang tanda tangannya setiap check(), jadi mengubah
 * isi SharedPreferences tidak bisa memalsukan lisensi.
 *
 * [state] selalu berisi hasil pemeriksaan terakhir; UI cukup mengamatinya, sehingga
 * aktivasi/penonaktifan dari layar mana pun langsung tercermin di LicenseGate.
 */
class LicenseManager private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("mizzx_license", Context.MODE_PRIVATE)

    /** 8 byte identitas perangkat untuk pengikatan key. */
    val deviceId: ByteArray by lazy { computeDeviceId() }

    /** Tampilan untuk pengguna: A1B2-C3D4-E5F6-0718 */
    val deviceIdDisplay: String
        get() = deviceId.joinToString("") { "%02X".format(it) }.chunked(4).joinToString("-")

    private val _state = MutableStateFlow<LicenseResult>(LicenseResult.Invalid(LicenseError.MISSING))
    val state: StateFlow<LicenseResult> = _state.asStateFlow()

    init {
        check()
    }

    /** Key tersimpan dalam bentuk ternormalisasi (tanpa tanda hubung). */
    fun storedKey(): String? = prefs.getString(KEY_LICENSE, null)

    /** Key tersimpan dalam bentuk tampilan MZX1-AAAAAA-..., atau null. */
    fun storedKeyDisplay(): String? = storedKey()?.let { LicenseVerifier.formatKey(it) }

    fun check(nowMs: Long = System.currentTimeMillis()): LicenseResult {
        val key = storedKey()
        if (key == null) {
            val missing = LicenseResult.Invalid(LicenseError.MISSING)
            _state.value = missing
            return missing
        }
        // Anti-mundur jam: waktu efektif tidak pernah lebih kecil dari waktu terakhir yang terlihat
        // (selisih kecil ditoleransi), sehingga memundurkan jam tidak memperpanjang masa berlaku.
        val lastSeen = prefs.getLong(KEY_LAST_SEEN, 0L)
        val effective = if (nowMs + LicenseConfig.CLOCK_ROLLBACK_TOLERANCE_MS < lastSeen) lastSeen else nowMs
        val result = LicenseVerifier.verify(key, LicenseConfig.PUBLIC_KEY_HEX, deviceId, effective)
        if (result.isValid && effective > lastSeen) {
            prefs.edit().putLong(KEY_LAST_SEEN, effective).apply()
        }
        _state.value = result
        return result
    }

    /** Verifikasi key; bila valid simpan dan aktifkan. */
    fun activate(rawKey: String, nowMs: Long = System.currentTimeMillis()): LicenseResult {
        val result = LicenseVerifier.verify(rawKey, LicenseConfig.PUBLIC_KEY_HEX, deviceId, nowMs)
        if (result.isValid) {
            prefs.edit()
                .putString(KEY_LICENSE, LicenseVerifier.normalize(rawKey))
                .putLong(KEY_LAST_SEEN, nowMs) // mengaktifkan ulang mereset penanda jam
                .apply()
            _state.value = result
        }
        return result
    }

    /**
     * Menghapus lisensi dari perangkat ini. Key TIDAK dicabut (tidak ada server):
     * pemilik tetap bisa memasukkannya lagi selama masih berlaku untuk perangkat ini.
     */
    fun deactivate() {
        prefs.edit().remove(KEY_LICENSE).apply()
        _state.value = LicenseResult.Invalid(LicenseError.MISSING)
    }

    private fun computeDeviceId(): ByteArray {
        val androidId = Settings.Secure.getString(appContext.contentResolver, Settings.Secure.ANDROID_ID)
        val base = if (androidId.isNullOrBlank() || androidId == BROKEN_ANDROID_ID) {
            // Fallback: ID acak yang disimpan (berubah jika data aplikasi dihapus).
            prefs.getString(KEY_FALLBACK_ID, null) ?: UUID.randomUUID().toString().also {
                prefs.edit().putString(KEY_FALLBACK_ID, it).apply()
            }
        } else {
            androidId
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("mizzx-prime|$base|${appContext.packageName}".toByteArray(Charsets.UTF_8))
        return digest.copyOfRange(0, 8)
    }

    companion object {
        private const val KEY_LICENSE = "license_key"
        private const val KEY_LAST_SEEN = "last_seen_ms"
        private const val KEY_FALLBACK_ID = "fallback_id"
        private const val BROKEN_ANDROID_ID = "9774d56d682e549c"

        @Volatile private var instance: LicenseManager? = null

        fun get(context: Context): LicenseManager =
            instance ?: synchronized(this) {
                instance ?: LicenseManager(context).also { instance = it }
            }
    }
}
