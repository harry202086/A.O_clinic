package com.aoclinic.domain

import com.aoclinic.data.db.ClinicalFactEntity
import com.aoclinic.data.db.ToothRecordEntity

object ClinicalHistoryProjectionAdapter {

    fun toTimelineEntry(record: ToothRecordEntity): TimelineEntry {
        return when (record.procedureType) {
            ProcedureType.CARIES -> TimelineEntry.FindingEntry(record)

            ProcedureType.MISSING,
            ProcedureType.EXISTING_RESTO,
            ProcedureType.EXISTING_PROSTHO -> TimelineEntry.ConditionEntry(record)

            ProcedureType.PERIODONTAL_CHART -> TimelineEntry.ExaminationEntry(record)

            ProcedureType.BIOPSY -> TimelineEntry.DiagnosticEntry(record)

            ProcedureType.DRUG_PRESCRIPTION,
            ProcedureType.HOSPITAL_REFERRAL -> TimelineEntry.ArtifactEntry(record)

            else -> TimelineEntry.ProcedureEntry(record)
        }
    }

    fun toTimelineEntry(fact: ClinicalFactEntity): TimelineEntry {
        return TimelineEntry.FactEntry(fact)
    }
}
