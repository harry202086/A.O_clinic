package com.aoclinic.system

import android.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton
import java.security.SecureRandom

/**
 * SHARED CRYPTO MANAGER.
 * Provides field-level encryption for Cloud Sync using a key derived from the Clinic Invite Code.
 * Ensures privacy in Firestore while maintaining cross-device accessibility.
 */
@Singleton
class SharedCryptoManager @Inject constructor() {
    private val TAG = "SharedCrypto"
    private val ITERATIONS = 1000 // Lower iterations for performance in sync pipeline
    private val KEY_LEN = 256
    private val SALT = "AO_CLINIC_SHARED_SALT_V1".toByteArray() // Fixed salt for shared derivation

    private var cachedKey: SecretKeySpec? = null
    private var lastInviteCode: String? = null

    private fun getSharedKey(inviteCode: String): SecretKeySpec {
        if (inviteCode == lastInviteCode && cachedKey != null) return cachedKey!!
        
        val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(inviteCode.toCharArray(), SALT, ITERATIONS, KEY_LEN)
        val keyBytes = skf.generateSecret(spec).encoded
        val key = SecretKeySpec(keyBytes, "AES")
        
        cachedKey = key
        lastInviteCode = inviteCode
        return key
    }

    /**
     * Encrypts a string field for Firestore.
     * Format: "ENC_V1:[IV_BASE64]:[CT_BASE64]"
     */
    fun encryptField(plainText: String?, inviteCode: String?): String? {
        if (plainText.isNullOrBlank() || inviteCode.isNullOrBlank()) return plainText
        
        return try {
            val key = getSharedKey(inviteCode)
            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
            
            val encryptedBytes = cipher.doFinal(plainText.toByteArray())
            val ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val ctBase64 = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
            
            "ENC_V1:$ivBase64:$ctBase64"
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Encryption failed", e)
            plainText
        }
    }

    /**
     * Decrypts a string field from Firestore.
     * Fallback: Returns original text if not encrypted or decryption fails.
     */
    fun decryptField(encryptedText: String?, inviteCode: String?): String? {
        if (encryptedText == null || inviteCode.isNullOrBlank()) return encryptedText
        if (!encryptedText.startsWith("ENC_V1:")) return encryptedText // Plain text fallback
        
        return try {
            val parts = encryptedText.split(":")
            if (parts.size != 3) return encryptedText
            
            val iv = Base64.decode(parts[1], Base64.DEFAULT)
            val ct = Base64.decode(parts[2], Base64.DEFAULT)
            
            val key = getSharedKey(inviteCode)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            
            val decryptedBytes = cipher.doFinal(ct)
            String(decryptedBytes)
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Decryption failed - returning original", e)
            encryptedText
        }
    }
}
