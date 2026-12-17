package com.aoclinic.data.db

import androidx.room.*
import com.aoclinic.domain.ProcedureLifecycle
import com.aoclinic.domain.ProcedureType

@Entity(
    tableName = "clinical_procedures",
    foreignKeys = [
        ForeignKey(
            entity = VisitEntity::class,
            parentColumns = ["id"],
            childColumns = ["visitId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("visitId")]
)
data class ClinicalProcedureEntity(
    @PrimaryKey val id: String,
    val visitId: String,
    val toothNumber: Int,
    val procedureType: ProcedureType,
    val lifecycle: ProcedureLifecycle,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "treatment_sessions",
    foreignKeys = [
        ForeignKey(
            entity = ToothRecordEntity::class,
            parentColumns = ["id"],
            childColumns = ["procedureId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("procedureId")]
)
data class TreatmentSessionEntity(
    @PrimaryKey val id: String,
    val procedureId: String,
    val visitId: String,
    val timestamp: Long,
    val notes: String,
    val clinicalSnapshotJson: String? = null
)

@Entity(
    tableName = "canals",
    foreignKeys = [
        ForeignKey(
            entity = TreatmentSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class CanalEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val name: String,
    val workingLengthMm: String?,
    val obturated: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)



@Dao
interface TreatmentSessionDao {
    @Query("SELECT * FROM treatment_sessions WHERE id = :id")
    suspend fun getByIdOnce(id: String): TreatmentSessionEntity?

    @Upsert
    suspend fun upsert(session: TreatmentSessionEntity)

    @Query("SELECT * FROM treatment_sessions WHERE procedureId = :procedureId")
    suspend fun getForProcedure(procedureId: String): List<TreatmentSessionEntity>

    @Query("DELETE FROM treatment_sessions")
    suspend fun deleteAll()
}

@Dao
interface CanalDao {
    @Query("SELECT * FROM canals WHERE id = :id")
    suspend fun getByIdOnce(id: String): CanalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(canal: CanalEntity)

    @Query("SELECT * FROM canals WHERE sessionId = :sessionId")
    suspend fun getForSession(sessionId: String): List<CanalEntity>

    @Query("DELETE FROM canals WHERE sessionId = :sessionId")
    suspend fun deleteForSession(sessionId: String)

    @Query("DELETE FROM canals")
    suspend fun deleteAll()
}
