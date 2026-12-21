package com.supernova.launcher.k4cher.campo.centralita

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.spec.ECGenParameterSpec

// k4cher CAMPO: this phone's key for the Centralita, an EC P-256 pair made
// inside the Android Keystore. The private half signs there and can't be
// read out; the Centralita keeps only the public half (SPKI DER). Pairing
// again makes a new pair; disconnecting deletes it.
object DeviceKey {

    private const val STORE = "AndroidKeyStore"
    private const val ALIAS = "k4cher_centralita"
    private const val CURVE = "secp256r1"

    // A fresh pair in place of any old one: its public key, SPKI DER.
    @Throws(GeneralSecurityException::class)
    fun create(): ByteArray {
        delete()
        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, STORE)
        generator.initialize(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                .setAlgorithmParameterSpec(ECGenParameterSpec(CURVE))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .build()
        )
        return generator.generateKeyPair().public.encoded
    }

    // Null once deleted, or if the Keystore lost it.
    fun privateKey(): PrivateKey? = try {
        keyStore().getKey(ALIAS, null) as? PrivateKey
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: java.io.IOException) {
        null
    }

    fun publicKey(): ByteArray? = try {
        keyStore().getCertificate(ALIAS)?.publicKey?.encoded
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: java.io.IOException) {
        null
    }

    fun delete() {
        try {
            keyStore().deleteEntry(ALIAS)
        } catch (_: GeneralSecurityException) {
            // Nothing there to delete.
        } catch (_: java.io.IOException) {
            // The Keystore could not be opened: nothing of ours is in it.
        }
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(STORE).apply { load(null) }
}
