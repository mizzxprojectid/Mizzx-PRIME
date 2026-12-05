package com.example

import com.example.license.LicenseError
import com.example.license.LicenseResult
import com.example.license.LicenseTier
import com.example.license.LicenseVerifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Test vector dibuat dengan tools/license_keygen.py memakai keypair SEKALI PAKAI khusus test
 * (bukan keypair produksi). "Sekarang" dibekukan di 2026-12-05 12:00 UTC.
 */
class LicenseVerifierTest {
    private val pub = "ed210000ad12d9be6de2c426c9db5764a01b2ab41bc124b1403f72fa8d65934f"
    private val now = 1796472000000L
    private val device = hex("0102030405060708")
    private val other = hex("1111111111111111")

    private val lifetimePro = "MZX1-AEAQAA-AAAAAQ-EAYEAU-DAOCFK-XPGN22-N4MITI-C6JV3V-6OOQ7L-QWRE2T-VBN3AF-OK2ITE-C26TVU-NQGW3Z-DVY6YK-OBJ4TP-IPF7V3-SI7WYD-2OHOV5-2P4JKY-QVRFOC-JWOFSO-PLTMEQ"
    private val expiresIn10 = "MZX1-AEAAAA-CRIIAQ-EAYEAU-DAOCFK-XPGN3N-EMUM5U-YAXZZW-YNJH7E-ZWT5TH-LAI3PW-PVVRNP-EHQREM-5PLFCN-WQOG6I-TJ7VM5-U2HRIX-AFBADW-7XOF3Z-6UNBBI-GZPZPT-4R2RO5-YQ6UDQ"
    private val lastDay = "MZX1-AEAAAA-CRHAAQ-EAYEAU-DAOCFK-XPGN3C-VN6FEC-RDVULW-SWMNHD-XEYSST-ULJ24O-SH34BW-TGRULU-D3SOGR-PKDFQJ-5ZHCGI-QNWZ2P-LLXL3J-SZOISA-ANC3JS-S2QJVO-5V5CMD-OKPMDA"
    private val expired = "MZX1-AEAAAA-CRG4AQ-EAYEAU-DAOCFK-XPGN2U-QZRATX-OGBGDH-PHFUPU-7KMLVT-FH2YPU-QVVTRR-HRVSR3-KDVBXT-56WEU5-FAQQUQ-PWLYCC-K4T7HC-CDJ7KM-VHHS2T-5KT6A4-XKT7V2-EVDMBQ"
    private val anyDevice = "MZX1-AEAAAA-AAAAAA-AAAAAA-AAAAFK-XPGN2E-EDU45C-UDFPUU-ITKUO7-OHLKEB-Z4C2KY-BALMUM-JHZEOB-BPZQTW-G2UIR4-N5BUWI-PXVSVD-HSCSFT-K2YP7R-TTQPM6-AJNIPC-UYK4OG-WBWQEQ"
    private val foreign = "MZX1-AEAAAA-AAAAAQ-EAYEAU-DAOCFK-XPGN3W-GSYRMG-NBKDZS-2BEMTK-C2Y24J-ZAWP5U-QOTDXW-PPGHIS-OIQNAE-CO5HSS-O7LE6A-AYAT54-ZBK555-N6BWS3-SLFW6F-AZ6A6O-VKW56X-3SEUDA"

    private fun hex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    private fun verify(key: String, dev: ByteArray = device, at: Long = now, pk: String = pub) =
        LicenseVerifier.verify(key, pk, dev, at)
    private fun assertError(e: LicenseError, r: LicenseResult) =
        assertEquals(LicenseResult.Invalid(e), r)

    @Test fun validLifetimeKey() {
        val r = verify(lifetimePro) as LicenseResult.Valid
        assertEquals(LicenseTier.PRO, r.info.tier)
        assertTrue(r.info.isLifetime)
        assertTrue(r.info.deviceBound)
        assertEquals("aabbccdd", r.info.serial)
    }

    @Test fun keyIsCaseSpaceAndDashInsensitive() {
        val messy = " " + lifetimePro.lowercase().replace("-", " ") + "\n"
        assertTrue(verify(messy).isValid)
    }

    @Test fun expiryBoundaries() {
        assertTrue(verify(expiresIn10).isValid)
        assertTrue("hari terakhir masih berlaku", verify(lastDay).isValid)
        assertError(LicenseError.EXPIRED, verify(lastDay, at = now + 24L * 3600 * 1000))
        assertError(LicenseError.EXPIRED, verify(expired))
        assertTrue(verify(lifetimePro, at = now + 3650L * 24 * 3600 * 1000).isValid)
    }

    @Test fun wrongDeviceIsRejected() {
        assertError(LicenseError.WRONG_DEVICE, verify(lifetimePro, dev = other))
    }

    @Test fun anyDeviceKeyWorksEverywhere() {
        val r = verify(anyDevice, dev = other) as LicenseResult.Valid
        assertFalse(r.info.deviceBound)
    }

    @Test fun keyFromAnotherIssuerIsRejected() {
        assertError(LicenseError.BAD_SIGNATURE, verify(foreign))
    }

    @Test fun tamperedKeyIsRejected() {
        val i = lifetimePro.length / 2
        val c = if (lifetimePro[i] == 'A') 'B' else 'A'
        val tampered = lifetimePro.substring(0, i) + c + lifetimePro.substring(i + 1)
        assertFalse(verify(tampered).isValid)
    }

    @Test fun malformedInput() {
        assertError(LicenseError.MALFORMED, verify(""))
        assertError(LicenseError.MALFORMED, verify("hello world"))
        assertError(LicenseError.MALFORMED, verify("MZX1-AAAA"))
        assertError(LicenseError.MALFORMED, verify("MZX1-" + "!".repeat(130)))
        assertError(LicenseError.MALFORMED, verify(lifetimePro.dropLast(3)))
    }

    @Test fun missingPublicKeyIsReportedNotSilentlyAccepted() {
        assertError(LicenseError.NOT_CONFIGURED, verify(lifetimePro, pk = ""))
        assertError(LicenseError.NOT_CONFIGURED, verify(lifetimePro, pk = "zz"))
    }

    @Test fun daysLeftCountsDownAndHitsZeroOnLastDay() {
        assertEquals(10L, (verify(expiresIn10) as LicenseResult.Valid).info.daysLeft(now))
        assertEquals(0L, (verify(lastDay) as LicenseResult.Valid).info.daysLeft(now))
        assertEquals(null, (verify(lifetimePro) as LicenseResult.Valid).info.daysLeft(now))
    }

    @Test fun formatKeyRoundTripsToOriginalDisplayForm() {
        val normalized = LicenseVerifier.normalize(lifetimePro)
        assertEquals(lifetimePro, LicenseVerifier.formatKey(normalized))
        assertTrue(verify(LicenseVerifier.formatKey(normalized)).isValid)
    }
}
