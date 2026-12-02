package com.aoclinic.system

import com.aoclinic.data.sync.SyncTables
import org.junit.Assert.*
import org.junit.Test

class SyncTablesAndLongitudinalWordingTest {

    @Test
    fun testIsReadableRules() {
        assertFalse(SyncTables.isReadable(UserRole.ASSISTANT, "patient_allergies"))
        assertTrue(SyncTables.isReadable(UserRole.ASSISTANT, "patients"))

        assertTrue(SyncTables.isReadable(UserRole.OWNER, "patient_allergies"))
        assertTrue(SyncTables.isReadable(UserRole.OWNER, "patient_medications"))
        assertTrue(SyncTables.isReadable(UserRole.OWNER, "patient_conditions"))
        assertTrue(SyncTables.isReadable(UserRole.OWNER, "patient_risks"))
        assertTrue(SyncTables.isReadable(UserRole.OWNER, "patient_surgical_history"))

        assertTrue(SyncTables.isReadable(UserRole.SPECIALIST, "patient_risks"))

        assertFalse(SyncTables.isReadable(UserRole.RECEPTION, "patient_allergies"))
        assertTrue(SyncTables.isReadable(UserRole.RECEPTION, "patients"))
    }

    @Test
    fun testLongitudinalAvailableRoleLogic() {
        fun isAvailable(role: UserRole): Boolean {
            return if (role == UserRole.NONE) true
            else SyncTables.isReadable(role, "patient_allergies") &&
                 SyncTables.isReadable(role, "patient_medications") &&
                 SyncTables.isReadable(role, "patient_conditions") &&
                 SyncTables.isReadable(role, "patient_risks") &&
                 SyncTables.isReadable(role, "patient_surgical_history")
        }

        assertTrue(isAvailable(UserRole.OWNER))
        assertTrue(isAvailable(UserRole.SPECIALIST))
        assertFalse(isAvailable(UserRole.ASSISTANT))
        assertFalse(isAvailable(UserRole.RECEPTION))
        assertTrue(isAvailable(UserRole.NONE))
    }
}
