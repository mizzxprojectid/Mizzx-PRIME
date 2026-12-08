package com.example.adb

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date

class MyAdbManager private constructor(context: Context) : AbsAdbConnectionManager() {
    private val privateKey: PrivateKey
    private val certificate: Certificate

    init {
        api = Build.VERSION.SDK_INT
        val privFile = File(context.filesDir, "adb_key.pem")
        val certFile = File(context.filesDir, "adb_cert.crt")

        var loadedPrivateKey: PrivateKey? = null
        var loadedCert: Certificate? = null

        if (privFile.exists() && certFile.exists()) {
            runCatching {
                val privBytes = privFile.readBytes()
                val kf = KeyFactory.getInstance("RSA")
                loadedPrivateKey = kf.generatePrivate(PKCS8EncodedKeySpec(privBytes))

                val cf = CertificateFactory.getInstance("X.509")
                FileInputStream(certFile).use { fis ->
                    loadedCert = cf.generateCertificate(fis)
                }
            }
        }

        if (loadedPrivateKey != null && loadedCert != null) {
            privateKey = loadedPrivateKey
            certificate = loadedCert
        } else {
            val keyGen = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }
            val keyPair = keyGen.generateKeyPair()
            privateKey = keyPair.private

            val owner = X500Name("CN=MizzxPRIME_ADB")
            val builder = JcaX509v3CertificateBuilder(
                owner, BigInteger.ONE,
                Date(System.currentTimeMillis() - 86400000L),
                Date(System.currentTimeMillis() + 315360000000L),
                owner, keyPair.public
            )
            val signer = JcaContentSignerBuilder("SHA256withRSA").build(privateKey)
            certificate = JcaX509CertificateConverter().getCertificate(builder.build(signer))

            runCatching {
                privFile.writeBytes(privateKey.encoded)
                FileOutputStream(certFile).use { fos ->
                    fos.write(certificate.encoded)
                }
            }
        }
    }

    override fun getPrivateKey(): PrivateKey = privateKey
    override fun getCertificate(): Certificate = certificate
    override fun getDeviceName(): String = "MizzxPRIME_Client"

    companion object {
        @Volatile
        private var instance: MyAdbManager? = null
        fun getInstance(context: Context): MyAdbManager =
            instance ?: synchronized(this) {
                instance ?: MyAdbManager(context.applicationContext).also { instance = it }
            }
    }
}
