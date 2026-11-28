package com.aoclinic.nav

import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.ProcedureSerializer
import com.aoclinic.ui.nav.Routes
import org.junit.Assert.*
import org.junit.Test

class RoutesProcedureNavigationTest {

    @Test
    fun testKnownTypesNavigateToWorkspace() {
        val types = listOf("FILLING", "CROWN", "MISSING", "EXISTING_PROSTHO", "HOSPITAL_REFERRAL", "DRUG_PRESCRIPTION", "RCT", "SCALING")
        for (typeStr in types) {
            val route = Routes.resolveProcedureNavigation("v1", 16, typeStr)
            assertTrue("Expected workspace route for $typeStr but got $route", route.startsWith("procedure_workspace/"))
        }
    }

    @Test
    fun testUnknownTypeStringNavigatesToWorkspace() {
        val route = Routes.resolveProcedureNavigation("v1", 16, "NOPE")
        assertTrue("Expected workspace route for NOPE but got $route", route.startsWith("procedure_workspace/"))
    }

    @Test
    fun testEveryEnumValueNavigatesToWorkspace() {
        for (type in ProcedureType.values()) {
            val route = Routes.resolveProcedureNavigation("v1", 16, type.name)
            assertTrue("Expected workspace route for ${type.name} but got $route", route.startsWith("procedure_workspace/"))
        }
    }

    @Test
    fun testProcedureDetailsDefaults() {
        assertTrue(ProcedureSerializer.default(ProcedureType.DRUG_PRESCRIPTION) is ProcedureDetails.PrescriptionDetails)
        assertTrue(ProcedureSerializer.default(ProcedureType.HOSPITAL_REFERRAL) is ProcedureDetails.ReferralDetails)
        assertTrue(ProcedureSerializer.default(ProcedureType.MISSING) is ProcedureDetails.GeneralProcedureDetails)
        assertTrue(ProcedureSerializer.default(ProcedureType.EXISTING_PROSTHO) is ProcedureDetails.GeneralProcedureDetails)
    }
}
