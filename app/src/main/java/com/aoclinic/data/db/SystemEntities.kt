package com.aoclinic.data.db

import android.os.Build
import androidx.room.*
import kotlinx.serialization.Serializable
import com.aoclinic.domain.*
import com.aoclinic.system.IdGenerator
import kotlinx.serialization.Contextual

@Serializable
@Entity(
    tableName = "audit_logs",
    indices = [Index("clinicId"), Index("patientId"), Index("doctorId")]
)
data class AuditLogEntity(
    @PrimaryKey val id: String = IdGenerator.audit(),
    val clinicId: String = "",
    val doctorId: String = "",
    val doctorName: String = "",
    val patientId: String? = null,
    val action: String = "",
    val entityType: String = "",
    val entityId: String = "",
    val oldValue: String? = null,
    val newValue: String? = null,
    val timestamp: Long = 0,
    val deviceName: String = try { Build.MODEL } catch (e: Throwable) { "TestDevice" },
    var version: Long = 0
)

enum class PendingPushStatus {
    PENDING,
    RETRYABLE,
    AUTHORIZATION_BLOCKED,
    PERMANENT_FAILURE,
    SYNCED
}

@Serializable
@Entity(
    tableName = "pending_pushes",
    indices = [Index(value = ["collection", "documentId"], unique = true)]
)
data class PendingPushEntity(
    @PrimaryKey val id: String = IdGenerator.generate("PUSH_"),
    val uid: String = "",
    val collection: String = "",
    val documentId: String = "",
    val dataJson: String = "",
    val clinicId: String = "",
    val createdAt: Long = 0,
    val retryCount: Int = 0,
    val lastAttemptAt: Long = 0,
    val isDelete: Boolean = false,
    val attempts: Int = 0,
    val status: PendingPushStatus = PendingPushStatus.PENDING
)

@Serializable
@Entity(tableName = "clinic_policies")
data class ClinicPolicyEntity(
    @PrimaryKey val clinicId: String,
    val configJson: String = "{}",
    val updatedAt: Long = System.currentTimeMillis()
)
