package com.aoclinic.data.repo

import com.aoclinic.BuildConfig
import com.aoclinic.domain.AppError
import com.aoclinic.domain.AppResult
import com.aoclinic.system.SessionManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ClinicBootstrapRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val sessionManager: SessionManager
) {
    suspend fun createClinic(name: String, clinicId: String): AppResult<String> {
        val trimmedName = name.trim()
        if (trimmedName.isBlank() || trimmedName.length > 100) {
            return AppResult.Error(AppError.ValidationError("اسم العيادة يجب أن يكون بين 1 و 100 حرف"))
        }

        if (clinicId.length < 20) {
            return AppResult.Error(AppError.ValidationError("معرف العيادة قصير جداً"))
        }

        val currentUser = FirebaseAuth.getInstance().currentUser
            ?: return AppResult.Error(AppError.AuthError("المستخدم غير مسجل دخول"))
        val uid = currentUser.uid
        val email = (currentUser.email ?: "").lowercase()
        val displayName = currentUser.displayName?.trim() ?: ""

        val now = System.currentTimeMillis()

        return try {
            withTimeout(20_000) {
                // 1. ensureUserDoc & Idempotency check: Separate read/write before the batch
                val userRef = firestore.collection("users").document(uid)
                val userDoc = userRef.get().await()
                val oldClinicIds = if (userDoc.exists()) {
                    @Suppress("UNCHECKED_CAST")
                    (userDoc.get("clinicIds") as? List<String>) ?: emptyList()
                } else {
                    val userMap = mapOf(
                        "uid" to uid,
                        "email" to email,
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                    userRef.set(userMap).await()
                    emptyList()
                }

                // Idempotency: if oldClinicIds already contains clinicId, skip batch and resolve session
                if (oldClinicIds.contains(clinicId)) {
                    val session = sessionManager.session.value
                    if (session.uid.isNotBlank()) {
                        sessionManager.resolveSession(session.uid, session.email, candidateClinicIdOverride = clinicId)
                    }
                    return@withTimeout
                }

                // 2. Single WriteBatch
                val batch = firestore.batch()

                val clinicRef = firestore.collection("clinics").document(clinicId)
                val clinicMap = mapOf(
                    "id" to clinicId,
                    "name" to trimmedName,
                    "ownerUid" to uid,
                    "createdAt" to now,
                    "updatedAt" to now
                )
                batch.set(clinicRef, clinicMap)

                val memberRef = clinicRef.collection("members").document(uid)
                val memberMap = mutableMapOf<String, Any>(
                    "uid" to uid,
                    "clinicId" to clinicId,
                    "role" to "OWNER",
                    "status" to "ACTIVE",
                    "createdAt" to now,
                    "updatedAt" to now,
                    "createdBy" to uid,
                    "source" to "CLINIC_BOOTSTRAP",
                    "email" to email
                )
                if (displayName.isNotBlank()) {
                    memberMap["name"] = displayName
                }
                batch.set(memberRef, memberMap)

                val updatedClinicIds = (oldClinicIds + clinicId).distinct()
                val userUpdateMap = mapOf(
                    "clinicIds" to updatedClinicIds,
                    "updatedAt" to now
                )
                batch.update(userRef, userUpdateMap)

                batch.commit().await()
            }

            // After success: call SessionManager to re-resolve session and activate the new clinic
            val session = sessionManager.session.value
            if (session.uid.isNotBlank()) {
                sessionManager.resolveSession(session.uid, session.email, candidateClinicIdOverride = clinicId)
            }

            AppResult.Success(clinicId)
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            AppResult.Error(AppError.NetworkError("لا يوجد اتصال، حاول مرة أخرى", e))
        } catch (e: com.google.firebase.firestore.FirebaseFirestoreException) {
            val debugInfo = if (BuildConfig.DEBUG) " [Code: ${e.code}, Msg: ${e.message}]" else ""
            val userMsg = when (e.code) {
                com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED -> "ليس لديك صلاحية لتنفيذ هذا الإجراء$debugInfo"
                com.google.firebase.firestore.FirebaseFirestoreException.Code.UNAVAILABLE,
                com.google.firebase.firestore.FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> "لا يوجد اتصال، حاول مرة أخرى$debugInfo"
                else -> "حدث خطأ أثناء إنشاء العيادة.$debugInfo"
            }
            AppResult.Error(AppError.DatabaseError(userMsg, e))
        } catch (e: Exception) {
            val debugInfo = if (BuildConfig.DEBUG) " [Msg: ${e.message}]" else ""
            AppResult.Error(AppError.UnknownError("حدث خطأ غير متوقع$debugInfo", e))
        }
    }
}
