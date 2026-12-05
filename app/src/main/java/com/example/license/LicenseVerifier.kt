package com.example.license

import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.security.MessageDigest

enum class LicenseTier(val code: Int, val label: String) {
    STANDARD(0, "Standard"),
    PRO(1, "Pro");

    companion object {
        fun fromCode(code: Int): LicenseTier? = entries.firstOrNull { it.code == code }
    }
}

enum class LicenseError(val message: String) {
    MISSING("Belum ada lisensi. Masukkan key untuk mengaktifkan."),
    NOT_CONFIGURED("Public key lisensi belum diisi di LicenseConfig.kt."),
    MALFORMED("Format key tidak valid. Periksa apakah key tersalin lengkap."),
    UNSUPPORTED_VERSION("Versi key tidak didukung. Perbarui aplikasi."),
    BAD_SIGNATURE("Key tidak valid."),
    WRONG_DEVICE("Key ini untuk perangkat lain."),
    EXPIRED("Lisensi sudah kedaluwarsa.")
}

data class LicenseInfo(
    val tier: LicenseTier,
    /** Hari (sejak epoch, UTC) terakhir lisensi berlaku. 0 = seumur hidup. */
    val expiryDay: Long,
    val deviceBound: Boolean,
    val serial: String
) {
    val isLifetime: Boolean get() = expiryDay == 0L

    /**
     * Sisa hari sampai hari terakhir berlaku (0 = berakhir hari ini, UTC).
     * null untuk lisensi seumur hidup.
     */
    fun daysLeft(nowMs: Long): Long? =
        if (isLifetime) null else (expiryDay - nowMs / 86_400_000L).coerceAtLeast(0L)
}

sealed interface LicenseResult {
    data class Valid(val info: LicenseInfo) : LicenseResult
    data class Invalid(val error: LicenseError) : LicenseResult

    val isValid: Boolean get() = this is Valid
}

/**
 * Verifikasi key lisensi. Murni Kotlin/JVM (tanpa API Android) agar bisa di-unit-test.
 *
 * Format key:  MZX1-<base32 dalam kelompok 6 karakter>
 * Isi (82 byte):
 *   payload (18 byte) = ver(1) tier(1) expiryDay(4, big-endian) deviceId(8) nonce(4)
 *   signature (64 byte) = Ed25519( SIGN_CONTEXT + payload )
 * Harus identik dengan tools/license_keygen.py.
 */
object LicenseVerifier {
    const val PREFIX = "MZX1"
    private const val VERSION = 1
    private const val PAYLOAD_LEN = 18
    private const val SIG_LEN = 64
    private const val DAY_MS = 86_400_000L
    private val SIGN_CONTEXT = "mizzx-prime-license-v1".toByteArray(Charsets.US_ASCII)
    private val ANY_DEVICE = ByteArray(8)

    fun verify(
        rawKey: String,
        publicKeyHex: String,
        deviceId: ByteArray,
        nowMs: Long
    ): LicenseResult {
        val pub = decodeHex(publicKeyHex)
        if (pub == null || pub.size != 32) return LicenseResult.Invalid(LicenseError.NOT_CONFIGURED)

        val body = normalize(rawKey)
        if (!body.startsWith(PREFIX)) return LicenseResult.Invalid(LicenseError.MALFORMED)
        val blob = decodeBase32(body.substring(PREFIX.length))
        if (blob == null || blob.size != PAYLOAD_LEN + SIG_LEN) {
            return LicenseResult.Invalid(LicenseError.MALFORMED)
        }
        val payload = blob.copyOfRange(0, PAYLOAD_LEN)
        val sig = blob.copyOfRange(PAYLOAD_LEN, blob.size)

        val signatureOk = try {
            val signer = Ed25519Signer()
            signer.init(false, Ed25519PublicKeyParameters(pub, 0))
            val msg = SIGN_CONTEXT + payload
            signer.update(msg, 0, msg.size)
            signer.verifySignature(sig)
        } catch (_: Exception) {
            false
        }
        if (!signatureOk) return LicenseResult.Invalid(LicenseError.BAD_SIGNATURE)

        // Di titik ini payload asli dari penerbit; baru boleh dibaca.
        if ((payload[0].toInt() and 0xFF) != VERSION) {
            return LicenseResult.Invalid(LicenseError.UNSUPPORTED_VERSION)
        }
        val tier = LicenseTier.fromCode(payload[1].toInt() and 0xFF)
            ?: return LicenseResult.Invalid(LicenseError.UNSUPPORTED_VERSION)
        val expiryDay = ((payload[2].toLong() and 0xFF) shl 24) or
            ((payload[3].toLong() and 0xFF) shl 16) or
            ((payload[4].toLong() and 0xFF) shl 8) or
            (payload[5].toLong() and 0xFF)
        val boundDevice = payload.copyOfRange(6, 14)
        val serial = payload.copyOfRange(14, 18).joinToString("") { "%02x".format(it) }

        val deviceBound = !MessageDigest.isEqual(boundDevice, ANY_DEVICE)
        if (deviceBound && !MessageDigest.isEqual(boundDevice, deviceId)) {
            return LicenseResult.Invalid(LicenseError.WRONG_DEVICE)
        }
        if (expiryDay != 0L && nowMs / DAY_MS > expiryDay) {
            return LicenseResult.Invalid(LicenseError.EXPIRED)
        }
        return LicenseResult.Valid(LicenseInfo(tier, expiryDay, deviceBound, serial))
    }

    /** Bentuk tampilan key yang sudah dinormalisasi: MZX1-AAAAAA-BBBBBB-... */
    fun formatKey(normalized: String): String =
        PREFIX + "-" + normalized.removePrefix(PREFIX).chunked(6).joinToString("-")

    /** Huruf besar, buang spasi, tab, newline, dan tanda hubung. */
    internal fun normalize(raw: String): String =
        raw.uppercase().filter { !it.isWhitespace() && it != '-' }

    private const val B32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    /** Base32 RFC 4648 tanpa padding. Mengembalikan null bila ada karakter tidak valid. */
    internal fun decodeBase32(text: String): ByteArray? {
        val out = ArrayList<Byte>(text.length * 5 / 8)
        var buffer = 0
        var bits = 0
        for (c in text) {
            val v = B32.indexOf(c)
            if (v < 0) return null
            buffer = (buffer shl 5) or v
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out.add(((buffer shr bits) and 0xFF).toByte())
                buffer = buffer and ((1 shl bits) - 1)
            }
        }
        return out.toByteArray()
    }

    internal fun decodeHex(hex: String): ByteArray? {
        if (hex.length % 2 != 0) return null
        return try {
            ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        } catch (_: NumberFormatException) {
            null
        }
    }
}
