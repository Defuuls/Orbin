package com.orbin.data.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator

/**
 * A settings-specific marker outside the writable app files. The database's encryption key is
 * unsuitable: opening the database can create it before a fresh install reads any settings.
 * The old app-lock alias also identifies an existing locked install during the first upgrade.
 */
internal object SettingsInitializationMarker {
    private const val PROVIDER = "AndroidKeyStore"
    private const val ALIAS = "orbin_settings_initialized"
    private const val LEGACY_LOCK_ALIAS = "orbin_app_lock_key"

    fun exists(): Boolean =
        withRetry { keyStore().let { it.containsAlias(ALIAS) || it.containsAlias(LEGACY_LOCK_ALIAS) } }

    @Synchronized
    fun create() {
        withRetry {
            if (keyStore().containsAlias(ALIAS)) return@withRetry
            KeyGenerator
                .getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
                .apply {
                    init(
                        KeyGenParameterSpec
                            .Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT)
                            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                            .build(),
                    )
                }.generateKey()
        }
    }

    @Synchronized
    fun clear() {
        withRetry {
            val ks = keyStore()
            if (ks.containsAlias(ALIAS)) ks.deleteEntry(ALIAS)
            if (ks.containsAlias(LEGACY_LOCK_ALIAS)) ks.deleteEntry(LEGACY_LOCK_ALIAS)
        }
    }

    private fun <T> withRetry(block: () -> T): T {
        var lastError: Throwable? = null
        repeat(2) {
            try {
                return block()
            } catch (e: java.security.KeyStoreException) {
                lastError = e
            } catch (e: java.security.ProviderException) {
                lastError = e
            }
        }
        throw checkNotNull(lastError)
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }
}
