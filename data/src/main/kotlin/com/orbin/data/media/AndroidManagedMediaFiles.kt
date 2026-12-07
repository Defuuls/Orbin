package com.orbin.data.media

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.orbin.domain.repository.ManagedMediaFiles
import com.orbin.domain.repository.validManagedMediaKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/** Saved originals are private, authenticated encrypted files; sharing decrypts only into caller staging. */
@Singleton
class AndroidManagedMediaFiles internal constructor(
    private val directory: File,
    private val encryptionKey: () -> SecretKey,
) : ManagedMediaFiles {
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : this(File(context.filesDir, "managed-media"), ::managedMediaKey)

    override suspend fun contains(storageKey: String): Boolean = withContext(Dispatchers.IO) { file(storageKey).isFile }

    override suspend fun size(storageKey: String): Long? =
        withContext(Dispatchers.IO) {
            val source = file(storageKey)
            if (!source.isFile) return@withContext null
            runCatching {
                DataInputStream(source.inputStream().buffered()).use { input ->
                    val magic = input.readInt()
                    check(magic == MAGIC_V1 || magic == MAGIC_V2) { "Invalid saved media" }
                    input.readLong().takeIf { it >= 0 }
                }
            }.getOrNull()
        }

    override suspend fun importFile(
        storageKey: String,
        sourcePath: String,
    ) = withContext(Dispatchers.IO) {
        val target = file(storageKey)
        val source = File(sourcePath)
        require(source.isFile) { "Saved media source is not a file" }
        directory.mkdirs()
        val pending = File(directory, ".${UUID.randomUUID()}.part")
        try {
            val cipher =
                Cipher
                    .getInstance(
                        "AES/GCM/NoPadding",
                    ).apply { init(Cipher.ENCRYPT_MODE, encryptionKey()) }
            val headerBytes = buildHeader(MAGIC_V2, source.length(), cipher.iv)
            cipher.updateAAD(headerBytes)
            pending.outputStream().buffered().use { output ->
                output.write(headerBytes)
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                source.inputStream().use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        val encrypted = cipher.update(buffer, 0, read)
                        if (encrypted != null && encrypted.isNotEmpty()) {
                            output.write(encrypted)
                        }
                    }
                }
                val finalBytes = cipher.doFinal()
                if (finalBytes != null && finalBytes.isNotEmpty()) {
                    output.write(finalBytes)
                }
            }
            // Same-directory rename is atomic when supported, including replacing an imported record's previous bytes.
            moveReplacing(pending, target)
        } finally {
            pending.delete()
        }
        Unit
    }

    override suspend fun exportFile(
        storageKey: String,
        destinationPath: String,
    ): Boolean =
        withContext(Dispatchers.IO) {
            val source = file(storageKey)
            if (!source.isFile) return@withContext false
            val target = File(destinationPath)
            require(target.canonicalPath != source.canonicalPath) { "An export cannot replace its encrypted original" }
            val parent =
                target.parentFile
                    ?: throw IllegalArgumentException("Export destination has no parent directory")
            parent.mkdirs()
            val pending = File(parent, ".${UUID.randomUUID()}.part")
            try {
                DataInputStream(source.inputStream().buffered()).use { input ->
                    val magic = input.readInt()
                    check(magic == MAGIC_V1 || magic == MAGIC_V2) { "Invalid saved media" }
                    val expectedSize = input.readLong()
                    val ivSize = input.readInt()
                    check(expectedSize >= 0 && ivSize == GCM_IV_BYTES) { "Invalid saved media header" }
                    val iv = ByteArray(ivSize).also(input::readFully)
                    val cipher =
                        Cipher.getInstance("AES/GCM/NoPadding").apply {
                            init(Cipher.DECRYPT_MODE, encryptionKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
                        }
                    if (magic == MAGIC_V2) {
                        cipher.updateAAD(buildHeader(magic, expectedSize, iv))
                    }
                    var written = 0L
                    pending.outputStream().buffered().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            val plain = cipher.update(buffer, 0, read)
                            if (plain != null && plain.isNotEmpty()) {
                                output.write(plain)
                                written += plain.size
                            }
                        }
                        val finalBytes = cipher.doFinal()
                        if (finalBytes != null && finalBytes.isNotEmpty()) {
                            output.write(finalBytes)
                            written += finalBytes.size
                        }
                    }
                    check(written == expectedSize) { "Saved media length changed" }
                }
                moveReplacing(pending, target)
                true
            } finally {
                pending.delete()
            }
        }

    override suspend fun remove(storageKey: String) {
        withContext(Dispatchers.IO) {
            check(!file(storageKey).exists() || file(storageKey).delete()) { "Could not remove saved media" }
        }
    }

    private fun file(key: String): File {
        require(validManagedMediaKey(key)) { "Invalid media storage key" }
        return File(directory, key)
    }
}

private fun managedMediaKey(): SecretKey {
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
    return synchronized(AndroidManagedMediaFiles::class.java) {
        (store.getKey(KEY_ALIAS, null) as? SecretKey)
            ?: KeyGenerator
                .getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
                .apply {
                    init(
                        KeyGenParameterSpec
                            .Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                            .setKeySize(MEDIA_KEY_BITS)
                            .build(),
                    )
                }.generateKey()
    }
}

private fun buildHeader(
    magic: Int,
    size: Long,
    iv: ByteArray,
): ByteArray =
    ByteArrayOutputStream(HEADER_BYTES)
        .apply {
            DataOutputStream(this).use { header ->
                header.writeInt(magic)
                header.writeLong(size)
                header.writeInt(iv.size)
                header.write(iv)
            }
        }.toByteArray()

private fun moveReplacing(
    source: File,
    target: File,
) {
    val sourcePath = source.toPath()
    val targetPath = target.toPath()
    try {
        Files.move(
            sourcePath,
            targetPath,
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING,
        )
    } catch (_: AtomicMoveNotSupportedException) {
        Files.move(
            sourcePath,
            targetPath,
            StandardCopyOption.REPLACE_EXISTING,
        )
    }
}

private const val MAGIC_V1 = 0x4f524d31
private const val MAGIC_V2 = 0x4f524d32
private const val KEY_ALIAS = "orbin-managed-media-v1"

private const val GCM_IV_BYTES = 12
private const val GCM_TAG_BITS = 128
private const val MEDIA_KEY_BITS = 256
private const val HEADER_BYTES = 4 + 8 + 4 + GCM_IV_BYTES
