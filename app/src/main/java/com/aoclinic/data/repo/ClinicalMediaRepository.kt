package com.aoclinic.data.repo

import androidx.room.withTransaction
import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import com.aoclinic.system.*
import dagger.Lazy
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ClinicalMediaRepository @Inject constructor(
    private val db: AppDatabase,
    private val mediaDao: MediaDao,
    private val mediaManager: MediaStoreManager,
    private val sessionManager: SessionManager,
    private val accessPolicy: AccessPolicy,
    private val clock: ClockProvider,
    private val syncManagerLazy: Lazy<SyncManager>
) {
    private val syncManager: SyncManager get() = syncManagerLazy.get()

    fun mediaFlow(patientId: String): Flow<List<MediaEntity>> = mediaDao.allMediaForPatient("", patientId)

    fun visitMediaFlow(visitId: String): Flow<List<MediaEntity>> = mediaDao.mediaForVisit("", visitId)

    fun allMediaForPatientFlow(patientId: String): Flow<List<MediaEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized) mediaDao.allMediaForPatient(session.activeClinicId, patientId)
        else flowOf(emptyList())
    }

    fun photoFile(visitId: String, fileName: String): File {
        val file = mediaManager.fileForVisit(visitId, fileName)
        if (!file.exists() && visitId.isNotBlank() && fileName.isNotBlank()) {
            val clinicId = sessionManager.session.value.activeClinicId
            if (clinicId.isNotBlank()) {
                CoroutineScope(Dispatchers.IO).launch {
                    mediaManager.downloadFromCloud(clinicId, visitId, fileName)
                }
            }
        }
        return file
    }

    suspend fun getAllMediaOnce(): List<MediaEntity> = mediaDao.getAllOnce()

    suspend fun getMediaByIdOnce(id: String): MediaEntity? = mediaDao.getById(id)

    suspend fun upsertMedia(media: MediaEntity): AppResult<Unit> {
        val session = sessionManager.session.value
        if (!accessPolicy.can(Capability.MEDIA_MANAGE, session)) {
            return AppResult.Error(AppError.AuthError("PERMISSION_DENIED: User lacks Capability.MEDIA_MANAGE"))
        }
        val targetClinicId = media.clinicId.ifBlank { session.activeClinicId }
        if (session.activeClinicId.isNotBlank() && targetClinicId != session.activeClinicId) {
            return AppResult.Error(AppError.AuthError("SECURITY_VIOLATION: Cannot create media for another clinic."))
        }
        if (media.patientId.isBlank()) {
            return AppResult.Error(AppError.ValidationError("PATIENT_REQUIRED: patientId cannot be blank for media."))
        }

        return try {
            val now = clock.now()
            val updated = media.copy(
                clinicId = targetClinicId,
                createdAt = if (media.createdAt == 0L) now else media.createdAt,
                updatedAt = now,
                lastModifiedBy = syncManager.deviceId
            )

            withContext(NonCancellable) {
                db.withTransaction {
                    mediaDao.upsert(updated)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "media",
                            documentId = updated.id,
                            clinicId = updated.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            }
            try {
                syncManager.pushMedia(updated, null)
                db.pendingPushDao().delete(updated.id)
            } catch (_: Exception) {}
            CoroutineScope(Dispatchers.IO).launch {
                mediaManager.uploadToCloud(updated.clinicId, updated.visitId, updated.fileName)
            }
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Upsert media failed: ${e.message}", e))
        }
    }

    suspend fun upsertMediaLocallyOnly(media: MediaEntity): AppResult<Unit> = try {
        mediaDao.upsert(media)
        AppResult.Success(Unit)
    } catch (e: Exception) {
        AppResult.Error(AppError.DatabaseError("Local upsert media failed", e))
    }

    suspend fun deleteMedia(id: String): AppResult<Unit> {
        val session = sessionManager.session.value
        if (!accessPolicy.can(Capability.MEDIA_MANAGE, session)) {
            return AppResult.Error(AppError.AuthError("PERMISSION_DENIED: User lacks Capability.MEDIA_MANAGE"))
        }

        return try {
            val media = mediaDao.getById(id) ?: return AppResult.Success(Unit)
            if (session.activeClinicId.isNotBlank() && media.clinicId != session.activeClinicId) {
                return AppResult.Error(AppError.AuthError("SECURITY_VIOLATION: Cannot delete media from another clinic."))
            }

            val now = clock.now()
            val userId = syncManager.getCurrentUserUid()
            val updated = media.copy(
                isDeleted = true,
                deletedAt = now,
                deletedBy = userId,
                updatedAt = now,
                version = media.version + 1
            )
            withContext(NonCancellable) {
                db.withTransaction {
                    mediaDao.upsert(updated)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = media.id,
                            collection = "media",
                            documentId = media.id,
                            clinicId = media.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = true
                        )
                    )
                }
            }
            try {
                try {
                syncManager.pushMedia(updated, null)
                db.pendingPushDao().delete(media.id)
            } catch (_: Exception) {}
                db.pendingPushDao().delete(updated.id)
            } catch (_: Exception) {}
            CoroutineScope(Dispatchers.IO).launch {
                mediaManager.deleteFromCloud(updated.clinicId, updated.visitId, updated.fileName)
            }
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Soft delete media failed: ${e.message}", e))
        }
    }

    suspend fun deleteMediaLocallyOnly(id: String): AppResult<Unit> = try {
        mediaDao.deleteById(id)
        AppResult.Success(Unit)
    } catch (e: Exception) {
        AppResult.Error(AppError.DatabaseError("Local delete media failed", e))
    }
}
