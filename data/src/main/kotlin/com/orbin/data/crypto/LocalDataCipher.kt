package com.orbin.data.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.security.InvalidAlgorithmParameterException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed AES/GCM key in the Android Keystore, used to encrypt local data at rest (the
 * SQLCipher passphrase and the settings DataStore). The key is intentionally NOT bound to user
 * authentication, so background workers and app startup can decrypt without a biometric prompt;
 * the biometric app-lock remains a separate UI gate. Because the key material never leaves the
 * TEE/StrongBox, a raw copy of the app's data directory (adb pull, backup, offline extraction)
 * yields only ciphertext.
 *
 * Blobs are `iv || ciphertext`; GCM binds its own authentication tag so tampering is detected on
 * decrypt.
 */
internal object LocalDataCipher {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "orbin_local_data_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KEY_SIZE_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_LENGTH = 12

    fun encrypt(plaintext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        return iv + cipher.doFinal(plaintext)
    }

    fun decrypt(blob: ByteArray): ByteArray {
        require(blob.size > GCM_IV_LENGTH) { "Ciphertext too short" }
        val iv = blob.copyOfRange(0, GCM_IV_LENGTH)
        val ciphertext = blob.copyOfRange(GCM_IV_LENGTH, blob.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        var lastError: Throwable? = null
        repeat(2) {
            try {
                return loadOrGenerateKey()
            } catch (e: java.security.KeyStoreException) {
                lastError = e
            } catch (e: java.security.ProviderException) {
                lastError = e
            }
        }
        throw checkNotNull(lastError)
    }

    private fun loadOrGenerateKey(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        return try {
            generateKey(strongBoxBacked = true)
        } catch (
            @Suppress("SwallowedException")
            e: StrongBoxUnavailableException,
        ) {
            generateKey(strongBoxBacked = false)
        } catch (
            @Suppress("SwallowedException")
            e: InvalidAlgorithmParameterException,
        ) {
            // Some vendor Keystore implementations report an unsupported StrongBox request as an
            // invalid parameter rather than StrongBoxUnavailableException. Retry without the flag.
            generateKey(strongBoxBacked = false)
        }
    }

    private fun generateKey(strongBoxBacked: Boolean): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val builder =
            KeyGenParameterSpec
                .Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_SIZE_BITS)
        if (strongBoxBacked) builder.setIsStrongBoxBacked(true)
        generator.init(builder.build())
        return generator.generateKey()
    }
}
