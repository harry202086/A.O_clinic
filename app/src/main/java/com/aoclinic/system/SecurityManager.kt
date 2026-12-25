package com.aoclinic.system

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.dataStore by preferencesDataStore(name = "security_prefs")

class SecurityManager(private val context: Context) {
    private val PASSCODE_KEY = stringPreferencesKey("app_passcode")
    private val BIOMETRIC_ENABLED_KEY = booleanPreferencesKey("biometric_enabled")
    private val LOCK_ENABLED_KEY = booleanPreferencesKey("lock_enabled")
    private val LOCK_DURATION_KEY = longPreferencesKey("lock_duration_ms")
    private val DARK_MODE_KEY = booleanPreferencesKey("dark_mode_enabled")
    
    private val FAILED_ATTEMPTS_KEY = androidx.datastore.preferences.core.intPreferencesKey("failed_pin_attempts")
    private val LOCKED_UNTIL_KEY = androidx.datastore.preferences.core.longPreferencesKey("pin_locked_until")
    
    // Auto Backup Keys
    private val AUTO_BACKUP_ENABLED_KEY = booleanPreferencesKey("auto_backup_enabled")
    private val AUTO_BACKUP_URI_KEY = stringPreferencesKey("auto_backup_uri")
    private val AUTO_BACKUP_PASSWORD_KEY = stringPreferencesKey("auto_backup_password")
    private val AUTO_BACKUP_FREQUENCY_KEY = stringPreferencesKey("auto_backup_frequency")
    
    private val LAST_BACKUP_TIME_KEY = longPreferencesKey("last_backup_time")
    private val LAST_BACKUP_SIZE_KEY = longPreferencesKey("last_backup_size")

    private val AUTO_BACKUP_LAST_ATTEMPT_TIME_KEY = longPreferencesKey("auto_backup_last_attempt_time")
    private val AUTO_BACKUP_LAST_SUCCESS_TIME_KEY = longPreferencesKey("auto_backup_last_success_time")
    private val AUTO_BACKUP_LAST_FAILURE_TIME_KEY = longPreferencesKey("auto_backup_last_failure_time")
    private val AUTO_BACKUP_LAST_ERROR_KEY = stringPreferencesKey("auto_backup_last_error")

    private val KEYSTORE_ALIAS = "ao_clinic_backup_pw_key"

    private fun getOrCreateBackupPwKey(): SecretKey {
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

    private fun encryptBackupPassword(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateBackupPwKey())
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val data = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        return "$iv:$data"
    }

    private fun decryptBackupPassword(combined: String): String? {
        return try {
            val (ivPart, dataPart) = combined.split(":", limit = 2)
            val iv = Base64.decode(ivPart, Base64.NO_WRAP)
            val data = Base64.decode(dataPart, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateBackupPwKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    private fun hashPasscodePbkdf2(raw: String, existingSalt: ByteArray? = null): String {
        val salt = existingSalt ?: ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
        val spec = javax.crypto.spec.PBEKeySpec(raw.toCharArray(), salt, 100_000, 256)
        val skf = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val hash = skf.generateSecret(spec).encoded
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashB64 = Base64.encodeToString(hash, Base64.NO_WRAP)
        return "pbkdf2:v1:$saltB64:$hashB64"
    }

    private fun legacySha256Hash(raw: String): String {
        val bytes = java.security.MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    val passcodeFlow: Flow<String?> = context.dataStore.data.map { it[PASSCODE_KEY] }
    val hasPasscodeFlow: Flow<Boolean> = context.dataStore.data.map { !it[PASSCODE_KEY].isNullOrBlank() }

    suspend fun verifyPasscode(input: String): Boolean = withContext(Dispatchers.Default) {
        val stored = context.dataStore.data.map { it[PASSCODE_KEY] }.first() ?: return@withContext false
        if (stored.startsWith("pbkdf2:v1:")) {
            val parts = stored.split(":")
            if (parts.size == 4) {
                val salt = Base64.decode(parts[2], Base64.NO_WRAP)
                val expectedHash = parts[3]
                val computedFormatted = hashPasscodePbkdf2(input, salt)
                val computedHash = computedFormatted.split(":")[3]
                return@withContext expectedHash == computedHash
            }
        }
        
        // Legacy SHA-256 fallback with automatic seamless upgrade to PBKDF2
        val isLegacyValid = legacySha256Hash(input) == stored
        if (isLegacyValid) {
            setPasscode(input)
        }
        return@withContext isLegacyValid
    }
    val biometricEnabledFlow: Flow<Boolean> = context.dataStore.data.map { it[BIOMETRIC_ENABLED_KEY] ?: false }
    val lockEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        val isEnabled = prefs[LOCK_ENABLED_KEY] ?: false
        val code = prefs[PASSCODE_KEY] ?: ""
        isEnabled && code.isNotBlank()
    }
    
    val lockDurationFlow: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[LOCK_DURATION_KEY] ?: (5 * 60 * 1000L)
    }
    
    val darkModeFlow: Flow<Boolean?> = context.dataStore.data.map { it[DARK_MODE_KEY] }

    val autoBackupEnabledFlow: Flow<Boolean> = context.dataStore.data.map { it[AUTO_BACKUP_ENABLED_KEY] ?: false }
    val autoBackupUriFlow: Flow<String?> = context.dataStore.data.map { it[AUTO_BACKUP_URI_KEY] }
    val autoBackupPasswordFlow: Flow<String?> = context.dataStore.data.map { it[AUTO_BACKUP_PASSWORD_KEY] }
    val autoBackupFrequencyFlow: Flow<String> = context.dataStore.data.map { it[AUTO_BACKUP_FREQUENCY_KEY] ?: "Daily" }

    val lastBackupTimeFlow: Flow<Long> = context.dataStore.data.map { it[LAST_BACKUP_TIME_KEY] ?: 0L }
    val lastBackupSizeFlow: Flow<Long> = context.dataStore.data.map { it[LAST_BACKUP_SIZE_KEY] ?: 0L }

    val autoBackupLastAttemptTimeFlow: Flow<Long> = context.dataStore.data.map { it[AUTO_BACKUP_LAST_ATTEMPT_TIME_KEY] ?: 0L }
    val autoBackupLastSuccessTimeFlow: Flow<Long> = context.dataStore.data.map { it[AUTO_BACKUP_LAST_SUCCESS_TIME_KEY] ?: 0L }
    val autoBackupLastFailureTimeFlow: Flow<Long> = context.dataStore.data.map { it[AUTO_BACKUP_LAST_FAILURE_TIME_KEY] ?: 0L }
    val autoBackupLastErrorFlow: Flow<String?> = context.dataStore.data.map { it[AUTO_BACKUP_LAST_ERROR_KEY] }

    val failedAttemptsFlow: Flow<Int> = context.dataStore.data.map { it[FAILED_ATTEMPTS_KEY] ?: 0 }
    val lockedUntilFlow: Flow<Long> = context.dataStore.data.map { it[LOCKED_UNTIL_KEY] ?: 0L }

    suspend fun recordFailedPinAttempt(): Int {
        var newCount = 0
        context.dataStore.edit { prefs ->
            newCount = (prefs[FAILED_ATTEMPTS_KEY] ?: 0) + 1
            prefs[FAILED_ATTEMPTS_KEY] = newCount
            val lockUntil = when {
                newCount >= 10 -> System.currentTimeMillis() + 300_000L
                newCount >= 5 -> System.currentTimeMillis() + 30_000L
                newCount >= 3 -> System.currentTimeMillis() + 5_000L
                else -> prefs[LOCKED_UNTIL_KEY] ?: 0L
            }
            prefs[LOCKED_UNTIL_KEY] = lockUntil
        }
        return newCount
    }

    suspend fun resetFailedPinAttempts() {
        context.dataStore.edit { prefs ->
            prefs[FAILED_ATTEMPTS_KEY] = 0
            prefs[LOCKED_UNTIL_KEY] = 0L
        }
    }

    suspend fun setPasscode(passcode: String?) {
        val hashed = if (passcode == null || passcode.length != 4) null else withContext(Dispatchers.Default) {
            hashPasscodePbkdf2(passcode)
        }
        context.dataStore.edit { prefs ->
            if (hashed == null) prefs.remove(PASSCODE_KEY)
            else prefs[PASSCODE_KEY] = hashed
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[BIOMETRIC_ENABLED_KEY] = enabled }
    }

    suspend fun setLockEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[LOCK_ENABLED_KEY] = enabled }
    }

    suspend fun setLockDuration(durationMs: Long) {
        context.dataStore.edit { prefs -> prefs[LOCK_DURATION_KEY] = durationMs }
    }

    suspend fun setDarkMode(enabled: Boolean?) {
        context.dataStore.edit { prefs ->
            if (enabled == null) prefs.remove(DARK_MODE_KEY)
            else prefs[DARK_MODE_KEY] = enabled
        }
    }

    suspend fun setAutoBackupSettings(enabled: Boolean, uri: String?, password: String?, frequency: String = "Daily") {
        context.dataStore.edit { prefs ->
            prefs[AUTO_BACKUP_ENABLED_KEY] = enabled
            if (uri != null) prefs[AUTO_BACKUP_URI_KEY] = uri else prefs.remove(AUTO_BACKUP_URI_KEY)
            if (password != null) prefs[AUTO_BACKUP_PASSWORD_KEY] = encryptBackupPassword(password) else prefs.remove(AUTO_BACKUP_PASSWORD_KEY)
            prefs[AUTO_BACKUP_FREQUENCY_KEY] = frequency
        }
    }

    suspend fun getDecryptedAutoBackupPassword(): String? {
        val encrypted = context.dataStore.data.map { it[AUTO_BACKUP_PASSWORD_KEY] }.first() ?: return null
        return decryptBackupPassword(encrypted)
    }

    suspend fun updateLastBackupInfo(time: Long, size: Long) {
        context.dataStore.edit { prefs ->
            prefs[LAST_BACKUP_TIME_KEY] = time
            prefs[LAST_BACKUP_SIZE_KEY] = size
        }
    }

    suspend fun updateAutoBackupAttempt(time: Long) {
        context.dataStore.edit { prefs ->
            prefs[AUTO_BACKUP_LAST_ATTEMPT_TIME_KEY] = time
        }
    }

    suspend fun updateAutoBackupSuccess(time: Long) {
        context.dataStore.edit { prefs ->
            prefs[AUTO_BACKUP_LAST_ATTEMPT_TIME_KEY] = time
            prefs[AUTO_BACKUP_LAST_SUCCESS_TIME_KEY] = time
            prefs[AUTO_BACKUP_LAST_ERROR_KEY] = ""
        }
    }

    suspend fun updateAutoBackupFailure(time: Long, errorCategory: String) {
        context.dataStore.edit { prefs ->
            prefs[AUTO_BACKUP_LAST_ATTEMPT_TIME_KEY] = time
            prefs[AUTO_BACKUP_LAST_FAILURE_TIME_KEY] = time
            prefs[AUTO_BACKUP_LAST_ERROR_KEY] = errorCategory
        }
    }
}
