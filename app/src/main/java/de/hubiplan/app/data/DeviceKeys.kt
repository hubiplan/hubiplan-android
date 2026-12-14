package de.hubiplan.app.data

import android.content.pm.PackageManager
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec

/**
 * Schlüsselpaare im Android-Keystore (Härtung H7). Sie lassen sich nicht aus dem Gerät
 * herauslesen; StrongBox, wenn vorhanden.
 *
 * - Geräteschlüsselpaar: unterschreibt die Erneuerung des Geräteschlüssels.
 * - Vorstands-Schlüsselpaar: unterschreibt jede Anfrage der Verwaltung; nur nutzbar, solange
 *   das Telefon entsperrt ist.
 *
 * Post-Quanten-Anteil: Ab Android 17 kann der Keystore ML-DSA-65 (FIPS 204). Dann entsteht zu
 * jedem P-256-Schlüsselpaar ein zweites unter „<alias>-mldsa“; HUBIplan verlangt danach beide
 * Unterschriften. Geräte ohne ML-DSA bleiben bei P-256.
 */
object DeviceKeys {
    private const val PROVIDER = "AndroidKeyStore"

    private const val PQ_SUFFIX = "-mldsa"
    private const val MLDSA_PUBLIC_LEN = 1952

    // Name im Keystore (Android 17, API 37); die Unterschrift heißt je nach Gerät so oder „ML-DSA“
    private const val MLDSA_65 = "ML-DSA-65"

    class Unavailable(cause: Throwable? = null) : Exception(cause)

    /** Öffentliche Teile: P-256 (immer) und ML-DSA-65 (leer, wenn das Gerät es nicht kann). */
    data class PublicKeys(val key: String = "", val pq: String = "")

    private fun keyStore() = KeyStore.getInstance(PROVIDER).apply { load(null) }

    fun newAlias(): String = "hubiplan-geraet-" + java.util.UUID.randomUUID().toString()

    fun adminAlias(deviceAlias: String): String = "$deviceAlias-vorstand"

    /** Neues Schlüsselpaar unter [alias] (ein altes fällt weg); liefert die öffentlichen Teile. */
    fun create(alias: String, admin: Boolean, strongBox: Boolean): PublicKeys {
        delete(alias)
        val key = try {
            generate(alias, admin, strongBox)
        } catch (e: java.security.GeneralSecurityException) {
            if (strongBox) generate(alias, admin, false) else throw Unavailable(e)
        } catch (e: java.security.ProviderException) {
            // u. a. StrongBoxUnavailableException: dann ohne StrongBox
            if (strongBox) generate(alias, admin, false) else throw Unavailable(e)
        }
        return PublicKeys(key, createPq(alias, admin, strongBox))
    }

    /** ML-DSA-65 dazu, wenn der Keystore es kann (sonst leer; die App bleibt dann bei P-256). */
    private fun createPq(alias: String, admin: Boolean, strongBox: Boolean): String {
        if (Build.VERSION.SDK_INT < 37) return ""
        val pqAlias = alias + PQ_SUFFIX
        for (box in if (strongBox) listOf(true, false) else listOf(false)) {
            val public = runCatching { generatePq(pqAlias, admin, box) }.getOrNull()
            // Probe: Nur ein Schlüssel, der auch unterschreibt, wird gemeldet
            if (public != null && runCatching { signWithPq(pqAlias, PROBE) }.isSuccess) return public
            delete(pqAlias)
        }
        return ""
    }

    private fun generatePq(alias: String, admin: Boolean, strongBox: Boolean): String? {
        val builder = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
        if (strongBox) builder.setIsStrongBoxBacked(true)
        if (admin) builder.setUnlockedDeviceRequired(true)
        val generator = KeyPairGenerator.getInstance(MLDSA_65, PROVIDER)
        generator.initialize(builder.build())
        return rawPq(generator.generateKeyPair().public.encoded)
    }

    private val PROBE = "hubiplan-probe".toByteArray()

    /**
     * Roher ML-DSA-65-Schlüssel (1952 Byte) aus der Form des Keystores: entweder schon roh oder
     * X.509 (SubjectPublicKeyInfo, Schlüssel am Ende). Null bei unbekannter Form.
     */
    internal fun rawPq(encoded: ByteArray?): String? {
        if (encoded == null || encoded.size < MLDSA_PUBLIC_LEN) return null
        if (encoded.size == MLDSA_PUBLIC_LEN) return SignedFormat.b64(encoded)
        // SubjectPublicKeyInfo: SEQUENCE { SEQUENCE { OID }, BIT STRING (00 + 1952 Byte) }
        val tail = encoded.size - MLDSA_PUBLIC_LEN
        if (encoded[0] != 0x30.toByte() || encoded[tail - 1] != 0.toByte()) return null
        return SignedFormat.b64(encoded.copyOfRange(tail, encoded.size))
    }

    private fun generate(alias: String, admin: Boolean, strongBox: Boolean): String {
        val builder = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
        // StrongBox und Bindung an das entsperrte Telefon gibt es seit Android 9 (Fachfrage 19)
        if (strongBox) builder.setIsStrongBoxBacked(true)
        if (admin) builder.setUnlockedDeviceRequired(true)
        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, PROVIDER)
        generator.initialize(builder.build())
        val pair = generator.generateKeyPair()
        val pub = pair.public as ECPublicKey
        return SignedFormat.b64(SignedFormat.uncompressedPoint(pub.w.affineX, pub.w.affineY))
    }

    fun hasStrongBox(pm: PackageManager): Boolean =
        pm.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)

    fun exists(alias: String): Boolean = runCatching { keyStore().containsAlias(alias) }.getOrDefault(false)

    fun delete(alias: String) {
        runCatching { keyStore().deleteEntry(alias) }
        runCatching { keyStore().deleteEntry(alias + PQ_SUFFIX) }
    }

    /**
     * ML-DSA-65-Unterschrift (roh, base64url) oder leer, wenn zu [alias] kein ML-DSA-Schlüssel
     * existiert. Wirft [Unavailable], wenn er existiert, aber nicht unterschreiben kann.
     */
    fun signPq(alias: String, message: ByteArray): String {
        val pqAlias = alias + PQ_SUFFIX
        if (Build.VERSION.SDK_INT < 37 || !exists(pqAlias)) return ""
        return try {
            signWithPq(pqAlias, message)
        } catch (e: Exception) {
            throw Unavailable(e)
        }
    }

    private fun signWithPq(pqAlias: String, message: ByteArray): String {
        val key = keyStore().getKey(pqAlias, null) as? PrivateKey ?: throw Unavailable()
        val signature = runCatching { Signature.getInstance(MLDSA_65) }.getOrElse { Signature.getInstance("ML-DSA") }
        signature.initSign(key)
        signature.update(message)
        return SignedFormat.b64(signature.sign())
    }

    /** Unterschrift (DER, base64url). Wirft [Unavailable], wenn der Schlüssel fehlt oder gesperrt ist. */
    fun sign(alias: String, message: ByteArray): String = try {
        val key = keyStore().getKey(alias, null) as? PrivateKey ?: throw Unavailable()
        val signature = Signature.getInstance("SHA256withECDSA")
        signature.initSign(key)
        signature.update(message)
        SignedFormat.b64(signature.sign())
    } catch (e: Unavailable) {
        throw e
    } catch (e: Exception) {
        throw Unavailable(e)
    }
}
