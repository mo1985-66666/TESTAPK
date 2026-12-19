package com.myrouter.app.data.router

import android.net.http.SslCertificate
import android.os.Build
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

object CertificateHelper {

    fun sha256Fingerprint(sslCertificate: SslCertificate?): String? {
        if (sslCertificate == null) return null
        val x509: X509Certificate = extractX509(sslCertificate) ?: return null
        val digest = MessageDigest.getInstance("SHA-256").digest(x509.encoded)
        return digest.joinToString(":") { "%02X".format(it) }
    }

    @Suppress("DEPRECATION")
    private fun extractX509(sslCertificate: SslCertificate): X509Certificate? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return sslCertificate.x509Certificate
        }
        val bundle = SslCertificate.saveState(sslCertificate)
        val bytes = bundle.getByteArray("x509-certificate") ?: return null
        return runCatching {
            CertificateFactory.getInstance("X.509")
                .generateCertificate(ByteArrayInputStream(bytes)) as? X509Certificate
        }.getOrNull()
    }
}
