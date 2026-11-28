package com.aoclinic.data.repo

import android.util.Log
import com.aoclinic.domain.AppError
import com.aoclinic.domain.AppResult
import com.aoclinic.system.UserRole
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

data class InvitationModel(
    val invitationId: String = "",
    val clinicId: String = "",
    val role: String = "",
    val status: String = "PENDING",
    val createdAt: Long = 0,
    val expiresAt: Long = 0,
    val createdBy: String = "",
    val targetEmailNormalized: String = ""
)

data class InvitationPreviewModel(
    val clinicName: String,
    val targetEmailNormalized: String,
    val role: UserRole,
    val status: String,
    val expiresAt: Long
)

sealed class InvitationsUiState {
    object Loading : InvitationsUiState()
    data class Success(val invitations: List<InvitationModel>) : InvitationsUiState()
    data class Error(val message: String) : InvitationsUiState()
}

@Singleton
class BackendAuthorityRepository @Inject constructor(
    private val firestore: FirebaseFirestore
) {
    // NOTE: createClinic has been migrated to ClinicBootstrapRepository (direct Firestore write, no Cloud Functions).

    suspend fun createInvitation(clinicId: String, role: String, targetEmail: String): AppResult<Map<String, Any>> {
        Log.d("AO_INVITE_TRACE", "BackendAuthorityRepository.createInvitation entry: clinicId='$clinicId', role='$role', targetEmail='$targetEmail'")
        return try {
            val normalizedEmail = targetEmail.trim().lowercase()
            if (normalizedEmail.isBlank()) {
                return AppResult.Error(AppError.ValidationError("Target email cannot be blank"))
            }
            if (role == "OWNER") {
                return AppResult.Error(AppError.ValidationError("OWNER role cannot be granted via staff invitation"))
            }

            val docRef = firestore
                .collection("clinics")
                .document(clinicId)
                .collection("invitations")
                .document()

            val invitationId = docRef.id
            val now = System.currentTimeMillis()
            val expiresAt = now + (7L * 24 * 60 * 60 * 1000)

            val callerUid = FirebaseAuth.getInstance().currentUser?.uid
                ?: return AppResult.Error(AppError.AuthError("Caller is not authenticated"))

            val clinicName = try {
                val clinicDoc = firestore.collection("clinics").document(clinicId).get().await()
                if (clinicDoc.exists()) clinicDoc.getString("name") ?: clinicId else clinicId
            } catch (e: Exception) {
                clinicId
            }

            val invitationMap = mapOf(
                "invitationId" to invitationId,
                "clinicId" to clinicId,
                "role" to role,
                "status" to "PENDING",
                "createdAt" to now,
                "expiresAt" to expiresAt,
                "createdBy" to callerUid,
                "targetEmailNormalized" to normalizedEmail,
                "source" to "FIRESTORE_NATIVE"
            )

            docRef.set(invitationMap).await()
            Log.d("AO_INVITE_TRACE", "BackendAuthorityRepository.createInvitation success: docId=$invitationId")

            AppResult.Success(mapOf("invitationId" to invitationId, "status" to "PENDING"))
        } catch (e: Exception) {
            Log.e("AO_INVITE_TRACE", "BackendAuthorityRepository.createInvitation error", e)
            AppResult.Error(AppError.UnknownError(e.message ?: "Unknown error", e))
        }
    }

    suspend fun previewInvitation(clinicId: String, invitationId: String): AppResult<InvitationPreviewModel> {
        return try {
            val docSnap = firestore
                .collection("clinics")
                .document(clinicId)
                .collection("invitations")
                .document(invitationId)
                .get()
                .await()

            if (!docSnap.exists()) {
                return AppResult.Error(AppError.DatabaseError("Invitation not found", null))
            }

            val data = docSnap.data ?: emptyMap()
            val status = data["status"] as? String ?: "PENDING"
            val roleStr = data["role"] as? String ?: "ASSISTANT"
            val targetEmail = data["targetEmailNormalized"] as? String ?: ""
            val expiresAt = data["expiresAt"] as? Long ?: 0L

            val role = try {
                UserRole.valueOf(roleStr)
            } catch (e: Exception) {
                UserRole.ASSISTANT
            }

            val clinicName = try {
                val clinicDoc = firestore.collection("clinics").document(clinicId).get().await()
                clinicDoc.getString("name") ?: clinicId
            } catch (e: Exception) {
                clinicId
            }

            AppResult.Success(
                InvitationPreviewModel(
                    clinicName = clinicName,
                    targetEmailNormalized = targetEmail,
                    role = role,
                    status = status,
                    expiresAt = expiresAt
                )
            )
        } catch (e: Exception) {
            AppResult.Error(AppError.UnknownError(e.message ?: "Unknown error", e))
        }
    }

    suspend fun acceptInvitation(clinicId: String, invitationId: String): AppResult<Map<String, Any>> {
        return try {
            val currentUser = FirebaseAuth.getInstance().currentUser
                ?: return AppResult.Error(AppError.AuthError("Caller is not authenticated"))
            val uid = currentUser.uid
            val email = currentUser.email ?: ""

            val now = System.currentTimeMillis()

            // 1. Ensure user document exists before running batch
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

            val memberRef = firestore
                .collection("clinics")
                .document(clinicId)
                .collection("members")
                .document(uid)

            val inviteRef = firestore
                .collection("clinics")
                .document(clinicId)
                .collection("invitations")
                .document(invitationId)

            // Idempotency: if clinicId is already in clinicIds and member is ACTIVE, return Success
            val memberDoc = memberRef.get().await()
            if (oldClinicIds.contains(clinicId) && memberDoc.exists() && memberDoc.getString("status") == "ACTIVE") {
                return AppResult.Success(mapOf("status" to "ACCEPTED"))
            }

            val inviteDoc = inviteRef.get().await()
            if (!inviteDoc.exists()) {
                return AppResult.Error(AppError.DatabaseError("Invitation not found", null))
            }
            val role = inviteDoc.getString("role") ?: "ASSISTANT"

            val batch = firestore.batch()

            // Update invitation
            batch.update(
                inviteRef, mapOf(
                    "status" to "ACCEPTED",
                    "acceptedByUid" to uid,
                    "acceptedAt" to now
                )
            )

            // Set member document
            val memberMap = mapOf(
                "uid" to uid,
                "clinicId" to clinicId,
                "invitationId" to invitationId,
                "role" to role,
                "status" to "ACTIVE",
                "createdAt" to now,
                "updatedAt" to now,
                "source" to "INVITATION_ACCEPTANCE"
            )
            batch.set(memberRef, memberMap)

            // Update user document clinicIds (append only, never set)
            val updatedClinicIds = (oldClinicIds + clinicId).distinct()
            batch.update(
                userRef, mapOf(
                    "clinicIds" to updatedClinicIds,
                    "updatedAt" to now
                )
            )

            batch.commit().await()
            AppResult.Success(mapOf("status" to "ACCEPTED"))
        } catch (e: Exception) {
            AppResult.Error(AppError.UnknownError(e.message ?: "Unknown error", e))
        }
    }

    suspend fun revokeInvitation(clinicId: String, invitationId: String): AppResult<Map<String, Any>> {
        // NOTE: Cloud Function revokeInvitation disabled as Cloud Functions are removed.
        return AppResult.Error(AppError.ValidationError("Cloud Functions removed. revokeInvitation is disabled."))
    }

    fun observePendingInvitations(clinicId: String): Flow<InvitationsUiState> = callbackFlow {
        if (clinicId.isBlank()) {
            trySend(InvitationsUiState.Success(emptyList()))
            awaitClose {}
            return@callbackFlow
        }
        trySend(InvitationsUiState.Loading)
        val listener = firestore.collection("clinics").document(clinicId).collection("invitations")
            .whereEqualTo("status", "PENDING")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(InvitationsUiState.Error(error.message ?: "Firestore error observing invitations"))
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    val id = doc.getString("invitationId") ?: doc.id
                    val cId = doc.getString("clinicId") ?: clinicId
                    val role = doc.getString("role") ?: "ASSISTANT"
                    val status = doc.getString("status") ?: "PENDING"
                    val createdAt = doc.getLong("createdAt") ?: 0L
                    val expiresAt = doc.getLong("expiresAt") ?: 0L
                    val createdBy = doc.getString("createdBy") ?: ""
                    val email = doc.getString("targetEmailNormalized") ?: doc.getString("targetEmail") ?: ""
                    InvitationModel(id, cId, role, status, createdAt, expiresAt, createdBy, email)
                } ?: emptyList()
                trySend(InvitationsUiState.Success(list))
            }
        awaitClose { listener.remove() }
    }
}
