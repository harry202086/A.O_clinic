package com.aoclinic.ui.screens

import com.aoclinic.system.UserRole
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsSectionsTest {

    @Test
    fun testOwnerSeesAllSections() {
        val sections = visibleSettingsSections(UserRole.OWNER)
        assertEquals(SettingsSection.entries.toSet(), sections)
    }

    @Test
    fun testAssistantSeeLimitedSections() {
        val roles = listOf(UserRole.ASSISTANT, UserRole.RECEPTION, UserRole.SPECIALIST, null)
        val expected = setOf(
            SettingsSection.PROFILE,
            SettingsSection.DATA,
            SettingsSection.SECURITY,
            SettingsSection.PREFERENCES,
            SettingsSection.LOGOUT
        )
        for (role in roles) {
            assertEquals(expected, visibleSettingsSections(role))
        }
    }

    @Test
    fun testOwnerDataRows() {
        val rows = dataRowsVisibleTo(UserRole.OWNER)
        assertEquals(SettingsDataRow.entries.toSet(), rows)
    }

    @Test
    fun testNonOwnerDataRows() {
        val roles = listOf(UserRole.ASSISTANT, UserRole.RECEPTION, UserRole.SPECIALIST, null)
        val expected = setOf(SettingsDataRow.BACKUP)
        for (role in roles) {
            assertEquals(expected, dataRowsVisibleTo(role))
        }
    }
}
