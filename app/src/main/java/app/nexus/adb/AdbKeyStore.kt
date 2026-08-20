package app.nexus.adb

import android.content.Context
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.ByteArrayInputStream
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date

/**
 * Maintains the single ADB host identity used by this installation.
 * The private key never appears in UI state, logs, backups or plain preferences.
 */
class AdbIdentityStore(context: Context) {
    private val appContext = context.applicationContext
    private val preferences by lazy {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            appContext,
            PREFERENCES_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    @Volatile
    private var cached: AdbIdentity? = null

    fun getOrCreate(): AdbIdentity = synchronized(this) {
        cached ?: loadIdentity() ?: generateIdentity().also { identity ->
            preferences.edit()
                .putString(KEY_PRIVATE, identity.privateKey.encoded.toBase64())
                .putString(KEY_CERTIFICATE, identity.certificate.encoded.toBase64())
                .apply()
        }.also { cached = it }
    }

    fun hasIdentity(): Boolean = cached != null || (
        preferences.contains(KEY_PRIVATE) && preferences.contains(KEY_CERTIFICATE)
    )

    fun reset() = synchronized(this) {
        cached = null
        preferences.edit().clear().apply()
    }

    private fun loadIdentity(): AdbIdentity? = runCatching {
        val privateBytes = preferences.getString(KEY_PRIVATE, null)?.fromBase64() ?: return null
        val certificateBytes = preferences.getString(KEY_CERTIFICATE, null)?.fromBase64() ?: return null
        val privateKey = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(privateBytes))
        val certificate = CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(certificateBytes))
        AdbIdentity(privateKey, certificate)
    }.getOrNull()

    private fun generateIdentity(): AdbIdentity {
        val keyPair = KeyPairGenerator.getInstance("RSA").apply {
            initialize(KEY_SIZE, SecureRandom())
        }.generateKeyPair()
        val subject = X500Name("CN=Nexus ADB")
        val notBefore = Date(System.currentTimeMillis() - 60_000L)
        val notAfter = Date(System.currentTimeMillis() + CERTIFICATE_VALIDITY_MILLIS)
        val certificateBuilder = JcaX509v3CertificateBuilder(
            subject,
            BigInteger(160, SecureRandom()),
            notBefore,
            notAfter,
            subject,
            keyPair.public
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA").build(keyPair.private)
        val certificate = JcaX509CertificateConverter().getCertificate(certificateBuilder.build(signer))
        return AdbIdentity(keyPair.private, certificate)
    }

    private fun ByteArray.toBase64(): String = Base64.encodeToString(this, Base64.NO_WRAP)
    private fun String.fromBase64(): ByteArray = Base64.decode(this, Base64.NO_WRAP)

    private companion object {
        const val PREFERENCES_NAME = "nexus_adb_identity"
        const val KEY_PRIVATE = "rsa_private_pkcs8"
        const val KEY_CERTIFICATE = "rsa_certificate_x509"
        const val KEY_SIZE = 2048
        const val CERTIFICATE_VALIDITY_MILLIS = 10L * 365 * 24 * 60 * 60 * 1000
    }
}

data class AdbIdentity(
    val privateKey: PrivateKey,
    val certificate: Certificate
)
