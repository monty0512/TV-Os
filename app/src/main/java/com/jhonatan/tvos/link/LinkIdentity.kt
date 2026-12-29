package com.jhonatan.tvos.link

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/**
 * Certificado propio de la TV: se crea una vez y se guarda en los archivos privados de la app.
 * El móvil lo recuerda al vincularse y no acepta otro después. Clave EC: el saludo TLS es más ligero que con RSA.
 */
class LinkIdentity private constructor(val tls: SSLContext, val fingerprint: String) {

    companion object {
        // Solo cierra el contenedor PKCS12; lo que protege la clave es el almacenamiento privado de la app.
        private val PASS = "tvdeck".toCharArray()
        private const val ALIAS = "tv"

        fun load(file: File): LinkIdentity {
            val store = KeyStore.getInstance("PKCS12")
            val read = file.exists() && runCatching { file.inputStream().use { store.load(it, PASS) } }.isSuccess && store.containsAlias(ALIAS)
            if (!read) {
                store.load(null, PASS)
                val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1"), SecureRandom()) }.generateKeyPair()
                store.setKeyEntry(ALIAS, pair.private, PASS, arrayOf(selfSigned(pair)))
                val tmp = File(file.path + ".tmp")
                tmp.outputStream().use { store.store(it, PASS) }
                check(tmp.renameTo(file)) { "no se pudo guardar el certificado" }
            }
            val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store, PASS) }
            val tls = SSLContext.getInstance("TLS").apply { init(keys.keyManagers, null, null) }
            return LinkIdentity(tls, sha256(store.getCertificate(ALIAS).encoded))
        }

        fun sha256(data: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }

        // Certificado X.509 autofirmado, escrito en DER: Android no tiene una API pública para crearlo.
        private val ECDSA_SHA256 = byteArrayOf(0x06, 0x08, 0x2a, 0x86.toByte(), 0x48, 0xce.toByte(), 0x3d, 0x04, 0x03, 0x02)
        private val COMMON_NAME = byteArrayOf(0x06, 0x03, 0x55, 0x04, 0x03)

        private fun selfSigned(pair: KeyPair): X509Certificate {
            val algorithm = der(0x30, ECDSA_SHA256)
            val name = der(0x30, der(0x31, der(0x30, COMMON_NAME, der(0x0c, "TV Deck".toByteArray()))))
            val now = System.currentTimeMillis()
            // El reloj de la TV puede estar mal al encenderla: el certificado vale desde mucho antes.
            val validity = der(0x30, time(minOf(now, 1_700_000_000_000L) - YEAR_MS), time(maxOf(now, 1_800_000_000_000L) + 15 * YEAR_MS))
            val serial = BigInteger(120, SecureRandom()).setBit(110).toByteArray()
            val body = der(
                0x30, der(0xa0, der(0x02, byteArrayOf(2))), der(0x02, serial), algorithm,
                name, validity, name, pair.public.encoded,
            )
            val signature = Signature.getInstance("SHA256withECDSA").run {
                initSign(pair.private)
                update(body)
                sign()
            }
            val whole = der(0x30, body, algorithm, der(0x03, byteArrayOf(0), signature))
            return CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(whole)) as X509Certificate
        }

        private const val YEAR_MS = 365L * 86_400_000L

        /** UTCTime: sirve hasta 2049. */
        private fun time(ms: Long): ByteArray {
            val f = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }
            return der(0x17, f.format(Date(ms)).toByteArray())
        }

        private fun der(tag: Int, vararg parts: ByteArray): ByteArray {
            val n = parts.sumOf { it.size }
            val out = ByteArrayOutputStream()
            out.write(tag)
            when {
                n < 0x80 -> out.write(n)
                n < 0x100 -> { out.write(0x81); out.write(n) }
                else -> { out.write(0x82); out.write(n shr 8); out.write(n and 0xff) }
            }
            parts.forEach { out.write(it) }
            return out.toByteArray()
        }
    }
}
