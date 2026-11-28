package com.aoclinic.usecase.clinical

import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.domain.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SaveProcedureUseCase @Inject constructor(
    private val clinicalRepository: ClinicalRepository
) {
    suspend operator fun invoke(
        patientId: String,
        explicitVisitId: String? = null,
        explicitAppointmentId: String? = null,
        toothNumber: Int,
        procedureType: ProcedureType,
        status: RecordStatus,
        details: ProcedureDetails,
        cost: Double,
        discount: Double = 0.0,
        snapshotVariant: String = "DEFAULT",
        groupId: String? = null,
        existingRecordId: String? = null,
        doctorId: String = "",
        doctorShare: Double = 0.0,
        labFee: Double = 0.0,
        labOrderId: String? = null,
        selectedCaseId: String? = null,
        forceNewCase: Boolean = false,
        plannedTreatmentId: String? = null
    ): AppResult<Pair<VisitEntity, ToothRecordEntity>> {
        return clinicalRepository.saveProcedureWithFinancialConsequence(
            patientId = patientId,
            explicitVisitId = explicitVisitId,
            explicitAppointmentId = explicitAppointmentId,
            toothNumber = toothNumber,
            procedureType = procedureType,
            status = status,
            details = details,
            cost = cost,
            discount = discount,
            snapshotVariant = snapshotVariant,
            groupId = groupId,
            existingRecordId = existingRecordId,
            doctorId = doctorId,
            doctorShare = 0.0,
            labFee = labFee,
            labOrderId = labOrderId,
            selectedCaseId = selectedCaseId,
            forceNewCase = forceNewCase,
            plannedTreatmentId = plannedTreatmentId
        )
    }
}
