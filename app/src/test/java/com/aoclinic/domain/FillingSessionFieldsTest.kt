package com.aoclinic.domain

import org.junit.Assert.*
import org.junit.Test

class FillingSessionFieldsTest {

    @Test
    fun testFillingSessionFields() {
        // 1. Parsing a filling JSON that has none of the new keys gives the five defaults
        val jsonWithoutKeys = "{}"
        val parsed1 = ProcedureSerializer.parse(jsonWithoutKeys, ProcedureType.FILLING) as ProcedureDetails.FillingDetails
        assertEquals("", parsed1.cariesRemovalMethod)
        assertEquals("", parsed1.isolation)
        assertEquals("", parsed1.matrix)
        assertTrue(parsed1.complications.isEmpty())
        assertNull(parsed1.followUpReviewDate)

        // 2. Parsing a filling JSON whose session has no restorativeSteps key gives an empty list
        val jsonWithSessionWithoutSteps = """{"sessions":[{"id":"1","workDone":"Filling done"}]}"""
        val parsed2 = ProcedureSerializer.parse(jsonWithSessionWithoutSteps, ProcedureType.FILLING) as ProcedureDetails.FillingDetails
        assertEquals(1, parsed2.sessions.size)
        assertTrue(parsed2.sessions[0].restorativeSteps.isEmpty())

        // 3. Round trip through ProcedureSerializer.encode then parse keeping expected values
        val session = TreatmentSession(restorativeSteps = listOf("ANESTHESIA", "ISOLATION"))
        val fillingDetails = ProcedureDetails.FillingDetails(
            cariesRemovalMethod = "BUR",
            isolation = "RUBBER_DAM",
            matrix = "Sectional",
            complications = listOf(ProcedureDetails.FillingDetails.ComplicationTag(tag = "PULP_EXPOSURE", detail = "pinpoint")),
            followUpReviewDate = 1767225600000L,
            sessions = listOf(session)
        )
        val encoded = ProcedureSerializer.encode(fillingDetails)
        val parsed3 = ProcedureSerializer.parse(encoded, ProcedureType.FILLING) as ProcedureDetails.FillingDetails

        assertEquals("BUR", parsed3.cariesRemovalMethod)
        assertEquals("RUBBER_DAM", parsed3.isolation)
        assertEquals("Sectional", parsed3.matrix)
        assertEquals(1, parsed3.complications.size)
        assertEquals("PULP_EXPOSURE", parsed3.complications[0].tag)
        assertEquals("pinpoint", parsed3.complications[0].detail)
        assertEquals(1767225600000L, parsed3.followUpReviewDate)
        assertEquals(1, parsed3.sessions.size)
        assertEquals(listOf("ANESTHESIA", "ISOLATION"), parsed3.sessions[0].restorativeSteps)
    }
}
