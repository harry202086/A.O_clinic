package com.aoclinic.ui

import com.aoclinic.system.UserRole
import com.aoclinic.ui.nav.Routes
import com.aoclinic.ui.nav.isTabRoute
import com.aoclinic.ui.nav.shellTabs
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellTabsTest {

    @Test
    fun testOwnerTabsIncludeFinancialCenterAndMore() {
        val tabs = shellTabs(UserRole.OWNER)
        val routes = tabs.map { it.route }
        assertTrue(routes.contains(Routes.FINANCIAL_CENTER))
        assertTrue(routes.contains(Routes.MORE))
    }

    @Test
    fun testReceptionTabsDoNotIncludeDailySettlement() {
        val tabs = shellTabs(UserRole.RECEPTION)
        val routes = tabs.map { it.route }
        assertFalse(routes.contains(Routes.DAILY_SETTLEMENT))
    }

    @Test
    fun testSpecialistTabsDoNotIncludeFinancialCenter() {
        val tabs = shellTabs(UserRole.SPECIALIST)
        val routes = tabs.map { it.route }
        assertFalse(routes.contains(Routes.FINANCIAL_CENTER))
    }

    @Test
    fun testIsTabRouteWithQueryMatchesCleanRoute() {
        val tabRoutes = listOf("patients", "dashboard")
        assertTrue(isTabRoute("patients?walletsOnly=true", tabRoutes))
    }

    @Test
    fun testIsTabRouteNonMatchingDoesNotMatch() {
        val tabRoutes = listOf("patients", "dashboard")
        assertFalse(isTabRoute("add_patient", tabRoutes))
    }

    @Test
    fun testIsTabRouteNullDoesNotMatch() {
        val tabRoutes = listOf("patients", "dashboard")
        assertFalse(isTabRoute(null, tabRoutes))
    }
}
