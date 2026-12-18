package com.aoclinic.clinical

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.PatientRiskRepository
import com.aoclinic.domain.*
import com.aoclinic.system.*
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class CanonicalRiskDomainTest {

    private lateinit var db: AppDatabase
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy: AccessPolicy = DefaultAccessPolicy()
    private lateinit var riskRepo: PatientRiskRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "DOC_1",
                email = "doc@clinic.com",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        riskRepo = PatientRiskRepository(
            db = db,
            riskDao = db.patientRiskDao(),
            sessionManager = sessionManager,
            clock = mockk(relaxed = true) { every { now() } returns 1000L },
            accessPolicy = accessPolicy,
            syncManagerLazy = mockk(relaxed = true) {
                every { get() } returns mockk(relaxed = true) { every { deviceId } returns "DEV_1" }
            }
        )

        runBlocking {
            db.patientDao().upsert(PatientEntity(
                id = "PAT_1",
                clinicId = "clinic-A",
                name = "John Doe",
                hasHeartDisease = true,
                hasDiabetes = true,
                hasHepatitis = false,
                isOnBloodThinners = true,
                hasPregnancy = false,
                hasAllergy = true,
                medicalHistory = "Legacy medical history",
                otherChronicConditions = "Legacy chronic notes",
                forbiddenDrugs = "Legacy forbidden drugs"
            ))
            db.patientDao().upsert(PatientEntity(id = "PAT_2", clinicId = "clinic-B", name = "Other Clinic Patient"))
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testA_CreateRisk() = runBlocking {
        val res = riskRepo.createRisk("PAT_1", "Bleeding Risk", riskCategory = "BLEEDING", clinicalStatus = "ACTIVE", verificationStatus = "PROVISIONAL")
        assertTrue(res is AppResult.Success)
        val risk = (res as AppResult.Success).data
        assertEquals("Bleeding Risk", risk.riskName)
        assertEquals("BLEEDING", risk.riskCategory)
        assertEquals("ACTIVE", risk.clinicalStatus)
        assertEquals("PROVISIONAL", risk.verificationStatus)
        assertEquals("clinic-A", risk.clinicId)
        assertEquals("PAT_1", risk.patientId)
    }

    @Test
    fun testB_TenantIsolation() = runBlocking {
        riskRepo.createRisk("PAT_1", "Cardiac Risk")
        val risksA = riskRepo.getRisksForPatientOnce("clinic-A", "PAT_1")
        assertEquals(1, risksA.size)

        val risksB = riskRepo.getRisksForPatientOnce("clinic-B", "PAT_2")
        assertTrue(risksB.isEmpty())
    }

    @Test
    fun testC_AuthorizationMatrix() = runBlocking {
        // Owner allowed
        val ownerRes = riskRepo.createRisk("PAT_1", "Infection Risk")
        assertTrue(ownerRes is AppResult.Success)

        // Specialist allowed
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "SPEC_1", email = "spec@clinic.com", activeClinicId = "clinic-A", role = UserRole.SPECIALIST, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        val specRes = riskRepo.createRisk("PAT_1", "Renal Risk")
        assertTrue(specRes is AppResult.Success)

        // Assistant denied
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "ASST_1", email = "asst@clinic.com", activeClinicId = "clinic-A", role = UserRole.ASSISTANT, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        val asstRes = riskRepo.createRisk("PAT_1", "Hepatic Risk")
        assertTrue(asstRes is AppResult.Error)

        // Reception denied
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "REC_1", email = "rec@clinic.com", activeClinicId = "clinic-A", role = UserRole.RECEPTION, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        val recRes = riskRepo.createRisk("PAT_1", "Allergic Risk")
        assertTrue(recRes is AppResult.Error)
    }

    @Test
    fun testD_CurrentStatePlusImmutableHistory() = runBlocking {
        val createRes = riskRepo.createRisk("PAT_1", "Anaphylaxis Risk")
        assertTrue("Create risk failed: $createRes", createRes is AppResult.Success)
        val risk = (createRes as AppResult.Success).data
        val modRes = riskRepo.modifyRisk(risk.id, "Anaphylaxis Risk Severe", "SEVERE", "ALLERGIC", "Updated notes")
        assertTrue("Modify risk failed: $modRes", modRes is AppResult.Success)

        val history = db.patientRiskDao().historyForRiskOnce("clinic-A", risk.id)
        assertTrue("Expected history size >= 2 but was ${history.size}", history.size >= 2)
        assertEquals("CREATED", history[0].eventType)
        assertEquals("MODIFIED", history[1].eventType)
    }

    @Test
    fun testE_ClinicalLifecycleTransitions() = runBlocking {
        val risk = (riskRepo.createRisk("PAT_1", "Hypotension Risk") as AppResult.Success).data
        
        // ACTIVE -> MITIGATED
        val mitigated = (riskRepo.mitigateRisk(risk.id, "Pre-medicated") as AppResult.Success).data
        assertEquals("MITIGATED", mitigated.clinicalStatus)

        // MITIGATED -> CLEARED
        val cleared = (riskRepo.clearRisk(risk.id, "Resolved risk") as AppResult.Success).data
        assertEquals("CLEARED", cleared.clinicalStatus)
        assertNotNull(cleared.clearanceDate)

        // CLEARED -> ACTIVE via reactivateRisk
        val reactivated = (riskRepo.reactivateRisk(risk.id) as AppResult.Success).data
        assertEquals("ACTIVE", reactivated.clinicalStatus)
    }

    @Test
    fun testF_InvalidLifecycleTransitions() = runBlocking {
        val risk = (riskRepo.createRisk("PAT_1", "Thrombosis Risk", clinicalStatus = "CLEARED") as AppResult.Success).data
        // CLEARED -> MITIGATED directly is invalid
        val res = riskRepo.mitigateRisk(risk.id, "Invalid transition")
        assertTrue(res is AppResult.Error)
    }

    @Test
    fun testG_VerificationTransitions() = runBlocking {
        val risk = (riskRepo.createRisk("PAT_1", "Airway Risk", verificationStatus = "UNVERIFIED") as AppResult.Success).data
        
        val verified = (riskRepo.verifyRisk(risk.id) as AppResult.Success).data
        assertEquals("CONFIRMED", verified.verificationStatus)

        val refuted = (riskRepo.refuteRisk(risk.id, "Airway normal") as AppResult.Success).data
        assertEquals("REFUTED", refuted.verificationStatus)

        val inError = (riskRepo.enterRiskInError(risk.id, "Wrong chart") as AppResult.Success).data
        assertEquals("ENTERED_IN_ERROR", inError.verificationStatus)
    }

    @Test
    fun testH_ProvenancePersistence() = runBlocking {
        val risk = (riskRepo.createRisk("PAT_1", "Latex Risk", provenanceSource = "PATIENT_REPORTED") as AppResult.Success).data
        assertEquals("PATIENT_REPORTED", risk.provenanceSource)
    }

    @Test
    fun testI_SameRevisionIdempotency() = runBlocking {
        val risk = (riskRepo.createRisk("PAT_1", "Aspiration Risk") as AppResult.Success).data
        val historyBefore = db.patientRiskDao().historyForRiskOnce("clinic-A", risk.id).size
        db.patientRiskDao().upsertHistory(db.patientRiskDao().historyForRiskOnce("clinic-A", risk.id)[0])
        val historyAfter = db.patientRiskDao().historyForRiskOnce("clinic-A", risk.id).size
        assertEquals(historyBefore, historyAfter)
    }

    @Test
    fun testAutomation_A_SystemDerivedCreation() = runBlocking {
        val rule = AnticoagulantBleedingRiskRule
        val eval = RuleEvaluationResult(applies = true, riskName = rule.riskName, riskCategory = rule.riskCategory, severity = rule.defaultSeverity, basisFactReferences = listOf("MED_123"))
        val res = riskRepo.upsertSystemDerivedRisk("PAT_1", rule, eval)
        assertTrue(res is AppResult.Success)
        val risk = (res as AppResult.Success).data
        assertEquals("SYSTEM_DERIVED", risk.provenanceSource)
        assertEquals("RULE_BLEEDING_ANTICOAGULANT", risk.ruleId)
        assertEquals("1.0.0", risk.ruleVersion)
        assertEquals("[\"MED_123\"]", risk.basisFactReferencesJson)
    }

    @Test
    fun testAutomation_B_Idempotency() = runBlocking {
        val rule = AnticoagulantBleedingRiskRule
        val eval = RuleEvaluationResult(applies = true, riskName = rule.riskName, riskCategory = rule.riskCategory, severity = rule.defaultSeverity, basisFactReferences = listOf("MED_123"))
        val res1 = riskRepo.upsertSystemDerivedRisk("PAT_1", rule, eval)
        val risk1 = (res1 as AppResult.Success).data

        val historyBefore = db.patientRiskDao().historyForRiskOnce("clinic-A", risk1.id).size
        val res2 = riskRepo.upsertSystemDerivedRisk("PAT_1", rule, eval)
        val risk2 = (res2 as AppResult.Success).data

        assertEquals(risk1.revisionId, risk2.revisionId)
        val historyAfter = db.patientRiskDao().historyForRiskOnce("clinic-A", risk1.id).size
        assertEquals(historyBefore, historyAfter)
    }

    @Test
    fun testAutomation_C_ReevaluationWithAnticoagulantMedication() = runBlocking {
        db.patientMedicationDao().upsert(PatientMedicationEntity(id = "MED_WARFARIN", clinicId = "clinic-A", patientId = "PAT_1", medicationName = "Warfarin", status = "ACTIVE"))
        val reevalRes = riskRepo.reevaluateRisksForPatient("PAT_1")
        assertTrue(reevalRes is AppResult.Success)
        val list = (reevalRes as AppResult.Success).data
        assertTrue(list.any { it.ruleId == "RULE_BLEEDING_ANTICOAGULANT" && it.clinicalStatus == "ACTIVE" })
    }

    @Test
    fun testAutomation_D_SourceFactRemovalClearsDerivedRisk() = runBlocking {
        db.patientMedicationDao().upsert(PatientMedicationEntity(id = "MED_WARFARIN", clinicId = "clinic-A", patientId = "PAT_1", medicationName = "Warfarin", status = "ACTIVE"))
        riskRepo.reevaluateRisksForPatient("PAT_1")

        // Stop medication
        db.patientMedicationDao().upsert(PatientMedicationEntity(id = "MED_WARFARIN", clinicId = "clinic-A", patientId = "PAT_1", medicationName = "Warfarin", status = "STOPPED"))
        val reevalRes = riskRepo.reevaluateRisksForPatient("PAT_1")
        assertTrue(reevalRes is AppResult.Success)

        val risk = db.patientRiskDao().getDerivedRiskByRuleIdOnce("clinic-A", "PAT_1", "RULE_BLEEDING_ANTICOAGULANT")!!
        assertEquals("CLEARED", risk.clinicalStatus)
        assertFalse(risk.isDeleted)

        val history = db.patientRiskDao().historyForRiskOnce("clinic-A", risk.id)
        assertTrue(history.any { it.eventType == "SYSTEM_DERIVED_CLEARED" })
    }

    @Test
    fun testAutomation_E_ClinicianConfirmationPreservesOrigin() = runBlocking {
        val rule = AnticoagulantBleedingRiskRule
        val eval = RuleEvaluationResult(applies = true, riskName = rule.riskName, riskCategory = rule.riskCategory, severity = rule.defaultSeverity, basisFactReferences = listOf("MED_123"))
        val risk = (riskRepo.upsertSystemDerivedRisk("PAT_1", rule, eval) as AppResult.Success).data

        val confirmRes = riskRepo.confirmRisk(risk.id)
        assertTrue(confirmRes is AppResult.Success)
        val confirmed = (confirmRes as AppResult.Success).data

        assertEquals("CONFIRMED", confirmed.verificationStatus)
        assertEquals("SYSTEM_DERIVED", confirmed.provenanceSource)
        assertEquals("RULE_BLEEDING_ANTICOAGULANT", confirmed.ruleId)
        assertEquals("DOC_1", confirmed.reviewedByActorId)
    }

    @Test
    fun testAutomation_F_ClinicianSuppressionSemantics() = runBlocking {
        db.patientMedicationDao().upsert(PatientMedicationEntity(id = "MED_WARFARIN", clinicId = "clinic-A", patientId = "PAT_1", medicationName = "Warfarin", status = "ACTIVE"))
        riskRepo.reevaluateRisksForPatient("PAT_1")
        val risk = db.patientRiskDao().getDerivedRiskByRuleIdOnce("clinic-A", "PAT_1", "RULE_BLEEDING_ANTICOAGULANT")!!

        val suppressRes = riskRepo.suppressRisk(risk.id, "Patient on low dose under monitoring")
        assertTrue(suppressRes is AppResult.Success)
        val suppressed = (suppressRes as AppResult.Success).data
        assertTrue(suppressed.isSuppressed)
        assertEquals("CLEARED", suppressed.clinicalStatus)
        assertEquals("SYSTEM_DERIVED", suppressed.provenanceSource)

        // Re-evaluate with unchanged facts -> remains suppressed
        riskRepo.reevaluateRisksForPatient("PAT_1")
        val reloaded = db.patientRiskDao().getDerivedRiskByRuleIdOnce("clinic-A", "PAT_1", "RULE_BLEEDING_ANTICOAGULANT")!!
        assertTrue(reloaded.isSuppressed)
        assertEquals("CLEARED", reloaded.clinicalStatus)
    }

    @Test
    fun testW_X_Y_LegacyPreservation() = runBlocking {
        val patient = db.patientDao().getByIdOnce("clinic-A", "PAT_1")!!
        assertTrue(patient.hasHeartDisease)
        assertTrue(patient.hasDiabetes)
        assertFalse(patient.hasHepatitis)
        assertTrue(patient.isOnBloodThinners)
        assertFalse(patient.hasPregnancy)
        assertTrue(patient.hasAllergy)
        assertEquals("Legacy medical history", patient.medicalHistory)
        assertEquals("Legacy chronic notes", patient.otherChronicConditions)
        assertEquals("Legacy forbidden drugs", patient.forbiddenDrugs)
    }

    @Test
    fun testRisk_StaleVersionConditionalWriteIsRejected() = runBlocking {
        val risk = (riskRepo.createRisk("PAT_1", "Stale Risk") as AppResult.Success).data
        assertEquals(1L, risk.version)

        // Simulate concurrent modification in DB
        val concurrent = risk.copy(version = 2L, severity = "SEVERE")
        db.patientRiskDao().upsert(concurrent)

        val updatedRows = db.patientRiskDao().updateConditional(
            id = risk.id,
            clinicId = "clinic-A",
            expectedVersion = risk.version,
            riskName = risk.riskName,
            normalizedName = risk.normalizedName,
            riskCategory = risk.riskCategory,
            clinicalStatus = risk.clinicalStatus,
            verificationStatus = "CONFIRMED",
            severity = risk.severity,
            onsetDate = risk.onsetDate,
            clearanceDate = risk.clearanceDate,
            notes = risk.notes,
            provenanceSource = risk.provenanceSource,
            updatedAt = 2000L,
            newVersion = risk.version + 1,
            newRevisionId = "REV_STALE_RISK",
            parentRevisionId = risk.revisionId,
            sourceDeviceId = "DEV_1",
            basisFactReferencesJson = risk.basisFactReferencesJson,
            ruleId = risk.ruleId,
            ruleVersion = risk.ruleVersion,
            evaluatedAt = risk.evaluatedAt,
            reviewedByActorId = risk.reviewedByActorId,
            reviewedByActorName = risk.reviewedByActorName,
            reviewedAt = risk.reviewedAt,
            isSuppressed = risk.isSuppressed,
            suppressionReason = risk.suppressionReason
        )
        assertEquals(0, updatedRows)
        val persisted = db.patientRiskDao().getByIdOnce("clinic-A", risk.id)!!
        assertEquals(2L, persisted.version)
        assertEquals("SEVERE", persisted.severity)
    }

    @Test
    fun testRisk_SuccessfulUpdateAtomicAndVersionIncremented() = runBlocking {
        val risk = (riskRepo.createRisk("PAT_1", "Success Risk") as AppResult.Success).data
        assertEquals(1L, risk.version)

        val res = riskRepo.confirmRisk(risk.id)
        assertTrue(res is AppResult.Success)
        val updated = (res as AppResult.Success).data
        assertEquals(2L, updated.version)
        assertEquals("CONFIRMED", updated.verificationStatus)
        assertEquals(risk.revisionId, updated.parentRevisionId)
    }
}
