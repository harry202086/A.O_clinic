package com.aoclinic.data.local

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureSerializer
import com.aoclinic.domain.ProcedureType
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PrescriptionDraftStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("rx_drafts", Context.MODE_PRIVATE)

    private fun key(patientId: String, visitId: String?): String {
        return "rx_draft_${patientId}_${visitId ?: "none"}"
    }

    fun load(patientId: String, visitId: String?): ProcedureDetails.PrescriptionDetails? {
        val json = prefs.getString(key(patientId, visitId), null) ?: return null
        return try {
            ProcedureSerializer.parse(json, ProcedureType.DRUG_PRESCRIPTION) as? ProcedureDetails.PrescriptionDetails
        } catch (_: Exception) {
            null
        }
    }

    fun save(patientId: String, visitId: String?, details: ProcedureDetails.PrescriptionDetails) {
        try {
            val json = ProcedureSerializer.encode(details)
            prefs.edit().putString(key(patientId, visitId), json).apply()
        } catch (_: Exception) {}
    }

    fun clear(patientId: String, visitId: String?) {
        try {
            prefs.edit().remove(key(patientId, visitId)).apply()
        } catch (_: Exception) {}
    }
}
