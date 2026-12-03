package com.aoclinic.system

import com.aoclinic.data.db.AuditLogEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class AuditClinicStampTest {

    @Test
    fun testBlankClinicIdGetsStamped() {
        val entity = AuditLogEntity(id = "aud-1", clinicId = "", doctorId = "doc-1", action = "TEST")
        val stamped = stampAuditClinicId(entity, "clinic-A")
        assertEquals("clinic-A", stamped.clinicId)
    }

    @Test
    fun testNonBlankClinicIdIsKeptUnchanged() {
        val entity = AuditLogEntity(id = "aud-2", clinicId = "clinic-B", doctorId = "doc-1", action = "TEST")
        val stamped = stampAuditClinicId(entity, "clinic-A")
        assertEquals("clinic-B", stamped.clinicId)
    }

    @Test
    fun testOtherFieldsUnchangedAfterStamping() {
        val entity = AuditLogEntity(id = "aud-3", clinicId = "", doctorId = "doc-99", action = "LOGIN")
        val stamped = stampAuditClinicId(entity, "clinic-A")
        assertEquals("aud-3", stamped.id)
        assertEquals("doc-99", stamped.doctorId)
        assertEquals("LOGIN", stamped.action)
    }
}
