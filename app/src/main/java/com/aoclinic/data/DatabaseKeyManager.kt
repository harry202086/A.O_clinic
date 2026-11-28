package com.aoclinic.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

object DatabaseKeyManager {

    private const val KEY_ALIAS = "ao_clinic_master_key"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val PREFS_NAME = "ao_clinic_secure_meta"
    private const val ENCRYPTED_KEY_PREF = "db_enc_key_v2"
    private const val LEGACY_KEY_PREF = "db_encryption_key"
    private const val IV_PREF = "db_enc_iv"
    private const val MIGRATION_DONE_PREF = "db_migration_done_v3"

    fun getOrCreateKey(context: Context): ByteArray {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val encryptedKey = prefs.getString(ENCRYPTED_KEY_PREF, null)
        val iv = prefs.getString(IV_PREF, null)
        val legacyKey = prefs.getString(LEGACY_KEY_PREF, null)

        return when {
            encryptedKey != null && iv != null -> {
                try {
                    decryptKey(encryptedKey, iv)
                } catch (e: Exception) {
                    Log.e("DBKeyManager", "Failed to decrypt stored key, generating new one", e)
                    generateAndStoreNewKey(context)
                }
            }
            legacyKey != null -> {
                val rawKey = Base64.decode(legacyKey, Base64.DEFAULT)
                migrateLegacyKey(context, rawKey)
                rawKey
            }
            else -> {
                generateAndStoreNewKey(context)
            }
        }
    }

    /**
     * Derives a tenant-specific database key using a cryptographic KDF.
     * Binding: DeviceMasterKey (Keystore) + ClinicID + UserID.
     * Domain Separation: Used as a salt/info parameter.
     */
    fun getTenantKey(context: Context, clinicId: String, userId: String): ByteArray {
        val masterKey = getMasterKey()
        
        // Use HKDF-like construction: HMAC-SHA256(masterKey, clinicId + userId + domain)
        val hmac = javax.crypto.Mac.getInstance("HmacSHA256")
        hmac.init(masterKey)
        val info = "AO_Clinic_V2_Tenant_DB_Key_v1".toByteArray() + clinicId.toByteArray() + userId.toByteArray()
        return hmac.doFinal(info)
    }

    private fun migrateLegacyKey(context: Context, rawKey: ByteArray) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val (encrypted, iv) = encryptKey(rawKey)
        
        prefs.edit()
            .putString(ENCRYPTED_KEY_PREF, encrypted)
            .putString(IV_PREF, iv)
            .remove(LEGACY_KEY_PREF) // Clear insecure key
            .apply()
            
        Log.i("DBKeyManager", "Legacy key migrated to Keystore protection")
    }

    private fun generateAndStoreNewKey(context: Context): ByteArray {
        val rawKey = ByteArray(32).apply { java.security.SecureRandom().nextBytes(this) }
        val (encrypted, iv) = encryptKey(rawKey)
        
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(ENCRYPTED_KEY_PREF, encrypted)
            .putString(IV_PREF, iv)
            .apply()
            
        return rawKey
    }

    private fun getMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        
        if (!keyStore.containsAlias(KEY_ALIAS)) {
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
                
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        }
        
        return keyStore.getKey(KEY_ALIAS, null) as SecretKey
    }

    private fun encryptKey(rawKey: ByteArray): Pair<String, String> {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getMasterKey())
        
        val encryptedBytes = cipher.doFinal(rawKey)
        val iv = Base64.encodeToString(cipher.iv, Base64.DEFAULT)
        val encrypted = Base64.encodeToString(encryptedBytes, Base64.DEFAULT)
        
        return Pair(encrypted, iv)
    }

    private fun decryptKey(encryptedKey: String, iv: String): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val spec = GCMParameterSpec(128, Base64.decode(iv, Base64.DEFAULT))
        cipher.init(Cipher.DECRYPT_MODE, getMasterKey(), spec)
        
        return cipher.doFinal(Base64.decode(encryptedKey, Base64.DEFAULT))
    }

    fun migrateToEncryptedDatabase(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(MIGRATION_DONE_PREF, false)) return

        val unencryptedFile = context.getDatabasePath("ao_clinic_core.db")
        if (!unencryptedFile.exists()) {
            prefs.edit().putBoolean(MIGRATION_DONE_PREF, true).apply()
            return
        }

        val encryptedFile = context.getDatabasePath("ao_clinic_core_migrating.db")
        if (encryptedFile.exists()) encryptedFile.delete()

        try {
            val passphrase = getOrCreateKey(context)
            val passphraseHex = passphrase.joinToString("") { "%02x".format(it) }

            // 1. Check if the existing ao_clinic_core.db is ALREADY encrypted with SQLCipher
            if (verifyEncryptedFile(unencryptedFile, passphraseHex)) {
                Log.i("DBEncryption", "Database ao_clinic_core.db is already encrypted and verified. Skipping migration.")
                prefs.edit().putBoolean(MIGRATION_DONE_PREF, true).apply()
                passphrase.fill(0)
                return
            }

            // 2. Test if it's a valid plaintext database before attempting export
            try {
                val testDb = SQLiteDatabase.openDatabase(
                    unencryptedFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY
                )
                testDb.version
                testDb.close()
            } catch (e: Exception) {
                Log.e("DBEncryption", "Existing database is corrupted or not a valid SQLite database. Triggering recovery.", e)
                passphrase.fill(0)
                handleRecovery(context, "ao_clinic_core.db")
                prefs.edit().putBoolean(MIGRATION_DONE_PREF, true).apply()
                return
            }

            // 3. Export plaintext database to encrypted temp database
            val unencrypted = android.database.sqlite.SQLiteDatabase.openDatabase(
                unencryptedFile.absolutePath,
                null,
                android.database.sqlite.SQLiteDatabase.OPEN_READWRITE
            )

            unencrypted.execSQL("ATTACH DATABASE '${encryptedFile.absolutePath}' AS encrypted KEY '$passphraseHex'")
            unencrypted.execSQL("SELECT sqlcipher_export('encrypted')")
            unencrypted.execSQL("DETACH DATABASE encrypted")
            unencrypted.close()

            val verificationKey = passphraseHex
            passphrase.fill(0) // Zero out the raw byte array

            // 4. Verify encrypted file output before replacing the live DB
            if (verifyEncryptedFile(encryptedFile, verificationKey)) {
                unencryptedFile.delete()
                if (encryptedFile.renameTo(unencryptedFile)) {
                    prefs.edit().putBoolean(MIGRATION_DONE_PREF, true).apply()
                    Log.i("DBEncryption", "Migration successful and verified")
                } else {
                    Log.e("DBEncryption", "Failed to rename encrypted file")
                    encryptedFile.delete()
                }
            } else {
                Log.e("DBEncryption", "Verification failed! Encrypted file was corrupted or invalid. Preserving original DB.")
                encryptedFile.delete()
            }
            
        } catch (e: Exception) {
            Log.e("DBEncryption", "Migration failed: ${e.message}", e)
            if (e.message?.contains("not a database") == true || e is SQLiteDatabaseCorruptException) {
                handleRecovery(context, "ao_clinic_core.db")
                prefs.edit().putBoolean(MIGRATION_DONE_PREF, true).apply()
            }
        }
    }

    private fun verifyEncryptedFile(file: File, key: String): Boolean {
        return try {
            val db = net.sqlcipher.database.SQLiteDatabase.openDatabase(
                file.absolutePath, key, null, net.sqlcipher.database.SQLiteDatabase.OPEN_READONLY
            )
            db.version
            db.close()
            true
        } catch (e: Exception) {
            Log.e("DBEncryption", "Verification failed", e)
            false
        }
    }

    /**
     * Handles catastrophic database failure (corruption or key loss).
     * Backs up the bad file and removes it to allow Room to recreate a fresh DB.
     */
    fun handleRecovery(context: Context, dbName: String) {
        val dbFile = context.getDatabasePath(dbName)
        if (dbFile.exists()) {
            val timestamp = System.currentTimeMillis()
            val backupFile = File(dbFile.parent, "${dbFile.name}.corrupted_$timestamp")
            
            try {
                // Attempt to rename the bad file to a backup name
                if (dbFile.renameTo(backupFile)) {
                    // Also try to move journals if they exist
                    File(dbFile.absolutePath + "-shm").renameTo(File(backupFile.absolutePath + "-shm"))
                    File(dbFile.absolutePath + "-wal").renameTo(File(backupFile.absolutePath + "-wal"))
                    Log.e("DBKeyManager", "CRITICAL: Database $dbName was unreadable. Backed up to ${backupFile.name}")
                } else {
                    // Fallback to deletion if rename fails
                    dbFile.delete()
                    Log.e("DBKeyManager", "CRITICAL: Could not backup $dbName, deleted file to prevent crash loop.")
                }
            } catch (e: Exception) {
                dbFile.delete()
            }
        }
    }
}
