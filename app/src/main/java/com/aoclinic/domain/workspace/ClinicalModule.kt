package com.aoclinic.domain.workspace

import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureType
import com.aoclinic.data.db.ToothRecordEntity

interface ClinicalModule {
    val supportedTypes: Set<ProcedureType>
    val domainName: String

    fun validate(details: ProcedureDetails): List<String>
    fun createDefaultDetails(): ProcedureDetails

    fun validateProtectedFields(original: ToothRecordEntity, proposed: ToothRecordEntity) {
        require(original.id == proposed.id) { "PROTECTED_FIELD_VIOLATION: id cannot be mutated" }
        require(original.clinicId == proposed.clinicId) { "PROTECTED_FIELD_VIOLATION: clinicId cannot be mutated" }
        require(original.procedureType == proposed.procedureType) { "PROTECTED_FIELD_VIOLATION: procedureType cannot be mutated" }
        require(original.toothNumber == proposed.toothNumber) { "PROTECTED_FIELD_VIOLATION: toothNumber cannot be mutated" }
        require(original.creationTimestamp == proposed.creationTimestamp) { "PROTECTED_FIELD_VIOLATION: creationTimestamp cannot be mutated" }
    }
}
