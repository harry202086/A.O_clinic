package com.aoclinic.system

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class SavedPasswordRecord(
    val createdAt: Long,
    val passwordEncrypted: String
)

@Singleton
class BackupSecretStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    private val prefs by lazy {
        context.getSharedPreferences("ao_clinic_backup_secret_prefs", Context.MODE_PRIVATE)
    }

    private val KEY_PASSWORDS_JSON = "saved_passwords_v2"
    private val KEY_TREE_URI = "backup_tree_uri"
    private val KEY_AUTO_BACKUP_V2_ENABLED = "auto_backup_v2_enabled"
    private val KEYSTORE_ALIAS = "ao_clinic_backup_v2_secret_key"

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!keyStore.containsAlias(KEYSTORE_ALIAS)) {
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            val spec = KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        }
        return keyStore.getKey(KEYSTORE_ALIAS, null) as SecretKey
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val data = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        return "$iv:$data"
    }

    private fun decrypt(combined: String): String? {
        return try {
            val parts = combined.split(":", limit = 2)
            if (parts.size < 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val data = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    private fun getSavedRecords(): List<SavedPasswordRecord> {
        val jsonStr = prefs.getString(KEY_PASSWORDS_JSON, null) ?: return emptyList()
        return try {
            json.decodeFromString<List<SavedPasswordRecord>>(jsonStr)
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun hasPassword(): Boolean {
        return getSavedRecords().isNotEmpty()
    }

    fun getPasswordsNewestFirst(): List<CharArray> {
        val records = getSavedRecords().sortedByDescending { it.createdAt }
        val result = mutableListOf<CharArray>()
        for (rec in records) {
            val decrypted = decrypt(rec.passwordEncrypted)
            if (!decrypted.isNullOrBlank()) {
                result.add(decrypted.toCharArray())
            }
        }
        return result
    }

    fun addPassword(password: CharArray) {
        val pwdStr = String(password).trim()
        if (pwdStr.length < 8) {
            throw IllegalArgumentException("Password must be at least 8 characters long")
        }

        val records = getSavedRecords().toMutableList()
        val encryptedPwd = encrypt(pwdStr)

        records.add(0, SavedPasswordRecord(createdAt = System.currentTimeMillis(), passwordEncrypted = encryptedPwd))

        val trimmedRecords = records.take(5)

        val jsonStr = json.encodeToString(trimmedRecords)
        prefs.edit().putString(KEY_PASSWORDS_JSON, jsonStr).apply()
    }

    fun getTreeUri(): String? {
        return prefs.getString(KEY_TREE_URI, null)
    }

    fun setTreeUri(uri: String?) {
        if (uri == null) {
            prefs.edit().remove(KEY_TREE_URI).apply()
        } else {
            prefs.edit().putString(KEY_TREE_URI, uri).apply()
        }
    }

    fun isAutoBackupV2Enabled(): Boolean {
        return prefs.getBoolean(KEY_AUTO_BACKUP_V2_ENABLED, hasPassword() && getTreeUri() != null)
    }

    fun setAutoBackupV2Enabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_BACKUP_V2_ENABLED, enabled).apply()
    }
}
