package com.aoclinic.system

import com.aoclinic.data.sync.SyncPolicy
import com.aoclinic.data.sync.SyncTables
import org.junit.Assert.*
import org.junit.Test

class SyncTablesTest {

    @Test
    fun testCollectionsCountAndNoDuplicates() {
        assertEquals(37, SyncTables.COLLECTIONS.size)
        assertEquals(SyncTables.COLLECTIONS.size, SyncTables.COLLECTIONS.toSet().size)
    }

    @Test
    fun testCollectionsSet() {
        val expected = setOf(
            "patients", "appointments", "visits",
            "tooth_records", "ledger_entries",
            "lab_orders", "expenses", "memos",
            "price_list", "medical_reports", "media",
            "treatment_cases", "treatment_recommendations",
            "lab_order_history", "lab_order_visits",
            "clinical_facts", "canonical_clinical_findings", "canonical_tooth_states",
            "canonical_clinical_procedures",
            "patient_allergies", "patient_allergy_history",
            "patient_medications", "patient_medication_history",
            "patient_conditions", "patient_condition_history",
            "patient_risks", "patient_risk_history",
            "patient_surgical_history", "patient_surgical_history_history",
            "tooth_diagnoses", "clinic_diagnosis_catalog", "diagnosis_procedure_links",
            "clinical_procedures", "treatment_sessions", "canals", "audit_logs", "labs"
        )
        assertEquals(expected, SyncTables.COLLECTIONS.toSet())
    }

    @Test
    fun testPolicyEntries() {
        for (col in SyncTables.COLLECTIONS) {
            assertTrue(SyncTables.POLICY.containsKey(col))
        }
    }

    @Test
    fun testSpecificPolicies() {
        val appendOnlyCollections = listOf(
            "ledger_entries", "audit_logs", "lab_order_history",
            "patient_allergy_history", "patient_medication_history",
            "patient_condition_history", "patient_risk_history",
            "patient_surgical_history_history"
        )
        for (col in appendOnlyCollections) {
            assertEquals(SyncPolicy.APPEND_ONLY, SyncTables.POLICY[col])
        }

        val versionWinsCollections = listOf("patients", "visits", "expenses", "price_list")
        for (col in versionWinsCollections) {
            assertEquals(SyncPolicy.VERSION_WINS, SyncTables.POLICY[col])
        }
    }

    @Test
    fun testCollectionsForRoles() {
        // (a) collectionsFor(OWNER) and SPECIALIST == COLLECTIONS
        assertEquals(SyncTables.COLLECTIONS, SyncTables.collectionsFor(UserRole.OWNER))
        assertEquals(SyncTables.COLLECTIONS, SyncTables.collectionsFor(UserRole.SPECIALIST))

        // (b) ASSISTANT and RECEPTION return exactly the 8 names, all contained in COLLECTIONS
        val assistantCols = SyncTables.collectionsFor(UserRole.ASSISTANT)
        val receptionCols = SyncTables.collectionsFor(UserRole.RECEPTION)
        assertEquals(8, assistantCols.size)
        assertEquals(8, receptionCols.size)
        assertEquals(SyncTables.ASSISTANT_READABLE, assistantCols.toSet())
        assertEquals(SyncTables.ASSISTANT_READABLE, receptionCols.toSet())
        assertTrue(SyncTables.COLLECTIONS.containsAll(assistantCols))
        assertTrue(SyncTables.COLLECTIONS.containsAll(receptionCols))

        // (c) NONE is empty
        assertTrue(SyncTables.collectionsFor(UserRole.NONE).isEmpty())

        // (d) every name in ASSISTANT_READABLE exists in COLLECTIONS
        for (name in SyncTables.ASSISTANT_READABLE) {
            assertTrue(SyncTables.COLLECTIONS.contains(name))
        }
    }

    @Test
    fun testAppliesRemoval() {
        val expectedTrue = setOf("appointments", "expenses", "memos", "lab_orders", "price_list", "tooth_diagnoses")
        for (col in SyncTables.COLLECTIONS) {
            if (col in expectedTrue) {
                assertTrue("Expected appliesRemoval to be true for $col", SyncTables.appliesRemoval(col))
            } else {
                assertFalse("Expected appliesRemoval to be false for $col", SyncTables.appliesRemoval(col))
            }
        }
    }

    @Test
    fun testShouldApplyRemoteDecisionTable() {
        // no local -> true
        assertTrue(SyncTables.shouldApplyRemote(null, 100L, 1L, 100L))

        // remote higher -> true
        assertTrue(SyncTables.shouldApplyRemote(2L, 100L, 3L, 50L))

        // remote lower -> false
        assertFalse(SyncTables.shouldApplyRemote(3L, 100L, 2L, 200L))

        // equal version, remote newer -> true
        assertTrue(SyncTables.shouldApplyRemote(2L, 100L, 2L, 150L))

        // equal version, remote older -> false
        assertFalse(SyncTables.shouldApplyRemote(2L, 100L, 2L, 50L))

        // equal both -> true
        assertTrue(SyncTables.shouldApplyRemote(2L, 100L, 2L, 100L))
    }

    @Test
    fun testDeniedMessage() {
        assertNull(SyncTables.deniedMessage(emptySet()))
        assertEquals("Not allowed to read: b", SyncTables.deniedMessage(setOf("b")))
        val six = setOf("f", "e", "d", "c", "b", "a")
        assertEquals("Not allowed to read: a, b, c, d, e +1 more", SyncTables.deniedMessage(six))
    }

    @Test
    fun testFriendlyName() {
        assertEquals("Patients", SyncTables.friendlyName("patients"))
        assertEquals("Appointments", SyncTables.friendlyName("appointments"))
        assertEquals("some_unknown", SyncTables.friendlyName("some_unknown"))
    }
}
