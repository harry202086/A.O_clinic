package com.aoclinic.nav

import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.ProcedureSerializer
import com.aoclinic.ui.nav.Routes
import org.junit.Assert.*
import org.junit.Test

class RoutesProcedureNavigationTest {

    @Test
    fun testMissingAndExistingProsthoResolveToViewOnly() {
        assertEquals("procedure_view_only", Routes.resolveProcedureNavigation("v1", 16, "MISSING"))
        assertEquals("procedure_view_only", Routes.resolveProcedureNavigation("v1", 16, "EXISTING_PROSTHO"))
    }

    @Test
    fun testFillingAndDrugPrescriptionStartWithWorkspace() {
        assertTrue(Routes.resolveProcedureNavigation("v1", 16, "FILLING").startsWith("procedure_workspace/"))
        assertTrue(Routes.resolveProcedureNavigation("v1", 16, "DRUG_PRESCRIPTION").startsWith("prescription/"))
    }

    @Test
    fun testDrugPrescriptionRouteCurrentZeroTooth() {
        val route = Routes.prescription("PAT_1", "current", null)
        assertTrue(route.startsWith("prescription/"))
        assertTrue(route.contains("visitId=current"))
    }

    @Test
    fun testUnknownTypeStringNavigatesToWorkspace() {
        val route = Routes.resolveProcedureNavigation("v1", 16, "NOPE")
        assertTrue("Expected workspace route for NOPE but got $route", route.startsWith("procedure_workspace/"))
    }

    @Test
    fun testEveryEnumValueResolution() {
        for (type in ProcedureType.values()) {
            val route = Routes.resolveProcedureNavigation("v1", 16, type.name)
            if (type.name == "MISSING" || type.name == "EXISTING_PROSTHO") {
                assertEquals("procedure_view_only", route)
            } else if (type.name == "DRUG_PRESCRIPTION") {
                assertTrue("Expected prescription route for DRUG_PRESCRIPTION but got $route", route.startsWith("prescription/"))
            } else {
                assertTrue("Expected workspace route for ${type.name} but got $route", route.startsWith("procedure_workspace/"))
            }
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
