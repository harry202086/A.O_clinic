package com.aoclinic.domain

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ClinicalContextRegistry @Inject constructor() {
    private data class StoredContext(
        val context: ClinicalSemanticContext,
        val clinicId: String,
        val patientId: String,
        val timestamp: Long = System.currentTimeMillis()
    )

    private val registry = ConcurrentHashMap<String, StoredContext>()

    fun register(clinicId: String, patientId: String, context: ClinicalSemanticContext): String {
        require(clinicId.isNotBlank()) { "SECURITY_VIOLATION: clinicId cannot be blank for context registration" }
        require(patientId.isNotBlank()) { "AUTHORITATIVE_CONTEXT_ERROR: patientId cannot be blank for context registration" }
        val contextId = UUID.randomUUID().toString()
        registry[contextId] = StoredContext(context, clinicId, patientId)
        return contextId
    }

    fun retrieve(clinicId: String, patientId: String, contextId: String?): ClinicalSemanticContext? {
        if (contextId.isNullOrBlank()) return null
        val stored = registry.remove(contextId) ?: return null
        if (stored.clinicId != clinicId || stored.patientId != patientId) {
            return null
        }
        return stored.context
    }
}
