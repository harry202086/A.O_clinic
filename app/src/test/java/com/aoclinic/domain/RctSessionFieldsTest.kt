package com.aoclinic.domain

import org.junit.Assert.*
import org.junit.Test

class RctSessionFieldsTest {

    @Test
    fun testRctSessionFields() {
        // 1. Parsing an RCT JSON that has none of the new keys gives accessType "" and accessComplete null
        val jsonWithoutKeys = "{}"
        val parsed1 = ProcedureSerializer.parse(jsonWithoutKeys, ProcedureType.RCT) as ProcedureDetails.RctDetails
        assertEquals("", parsed1.accessType)
        assertNull(parsed1.accessComplete)

        // 2. Parsing an RCT JSON whose session has no phases key gives an empty phases list
        val jsonWithSessionWithoutPhases = """{"sessions":[{"id":"1","workDone":"RCT done"}]}"""
        val parsed2 = ProcedureSerializer.parse(jsonWithSessionWithoutPhases, ProcedureType.RCT) as ProcedureDetails.RctDetails
        assertEquals(1, parsed2.sessions.size)
        assertTrue(parsed2.sessions[0].phases.isEmpty())

        // 3. Round trip through ProcedureSerializer.encode then parse keeps accessType "Straight-line access", accessComplete true and a session with phases listOf("ACCESS", "OBTURATION")
        val session = TreatmentSession(phases = listOf("ACCESS", "OBTURATION"))
        val rctDetails = ProcedureDetails.RctDetails(
            accessType = "Straight-line access",
            accessComplete = true,
            sessions = listOf(session)
        )
        val encoded = ProcedureSerializer.encode(rctDetails)
        val parsed3 = ProcedureSerializer.parse(encoded, ProcedureType.RCT) as ProcedureDetails.RctDetails

        assertEquals("Straight-line access", parsed3.accessType)
        assertEquals(true, parsed3.accessComplete)
        assertEquals(1, parsed3.sessions.size)
        assertEquals(listOf("ACCESS", "OBTURATION"), parsed3.sessions[0].phases)
    }
}
