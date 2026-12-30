package io.teleflow.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Manages the 256-bit random database encryption key for TDLib using Android Keystore.
 *
 * Security properties:
 * - Master key resides in Android Keystore (hardware-backed when supported by the device).
 * - Wrapped DEK is stored in [Context.getNoBackupFilesDir] so it is excluded from Auto Backup.
 * - Never logged, never placed in SharedPreferences/DataStore, and never exposed to the Python runtime.
 */
class KeystoreKeyManager(private val context: Context) {

    @Synchronized
    fun getOrCreateTdlibDatabaseKey(): ByteArray {
        val keyFile = File(context.noBackupFilesDir, KEY_FILE_NAME)
        if (keyFile.exists()) {
            return decryptWrappedKey(keyFile.readBytes())
        }
        val dek = ByteArray(DEK_SIZE_BYTES)
        SecureRandom().nextBytes(dek)
        val wrapped = encryptWrappedKey(dek)
        keyFile.parentFile?.mkdirs()
        keyFile.writeBytes(wrapped)
        return dek
    }

    @Synchronized
    fun rotateAndWipeTdlibKey() {
        val keyFile = File(context.noBackupFilesDir, KEY_FILE_NAME)
        if (keyFile.exists()) {
            keyFile.delete()
        }
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encryptWrappedKey(plaintext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext)
        return byteArrayOf(iv.size.toByte()) + iv + ciphertext
    }

    private fun decryptWrappedKey(blob: ByteArray): ByteArray {
        require(blob.size > 1 + GCM_TAG_BYTES) { "Stored key blob is corrupted." }
        val ivLen = blob[0].toInt() and 0xFF
        require(ivLen in 12..16 && blob.size > 1 + ivLen) { "Invalid IV length in stored key blob." }
        val iv = blob.copyOfRange(1, 1 + ivLen)
        val ciphertext = blob.copyOfRange(1 + ivLen, blob.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext)
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "teleflow_tdlib_db_master_key_v1"
        const val KEY_FILE_NAME = "tdlib_db_key.bin"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val DEK_SIZE_BYTES = 32
        const val GCM_TAG_BYTES = 16
    }
}
