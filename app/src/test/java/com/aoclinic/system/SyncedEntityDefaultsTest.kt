package com.aoclinic.system

import com.aoclinic.data.db.*
import com.aoclinic.ui.screens.appointments.AppointmentsBoardLogic
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class SyncedEntityDefaultsTest {

    @Test
    fun testAllTenSyncedEntitiesHaveNoArgConstructors() {
        val classes = listOf(
            CanonicalClinicalProcedureEntity::class.java,
            CanonicalClinicalFindingEntity::class.java,
            CanonicalToothStateEntity::class.java,
            CanalEntity::class.java,
            ClinicalFactEntity::class.java,
            ClinicalProcedureEntity::class.java,
            DiagnosisProcedureLinkEntity::class.java,
            ToothDiagnosisEntity::class.java,
            TreatmentSessionEntity::class.java,
            ClinicDiagnosisCatalogEntity::class.java
        )

        for (clazz in classes) {
            val constructor = clazz.getDeclaredConstructor()
            assertNotNull("Class ${clazz.simpleName} must have a no-arg constructor", constructor)
            val instance = constructor.newInstance()
            assertNotNull("Instance of ${clazz.simpleName} must not be null", instance)
        }
    }

    @Test
    fun testNoFormScaffoldContainsLazyList() {
        val uiDir = File("app/src/main/java/com/aoclinic/ui")
        val kotlinFiles = uiDir.walkTopDown().filter { it.extension == "kt" }.toList()

        for (file in kotlinFiles) {
            val content = file.readText()
            if (content.contains("FormScaffold(")) {
                val hasLazyColumn = content.contains("LazyColumn")
                val hasLazyRow = content.contains("LazyRow")
                assertFalse(
                    "File ${file.name} calls FormScaffold and contains LazyColumn/LazyRow. FormScaffold handles scrolling.",
                    hasLazyColumn || hasLazyRow
                )
            }
        }
    }

    @Test
    fun testOpenDurationText() {
        val now = 1000000000L
        val underHour = now - 30 * 60_000L
        val hoursMins = now - (3 * 3600_000L + 15 * 60_000L)
        val daysHours = now - (26 * 3600_000L)

        val text1 = AppointmentsBoardLogic.openDurationText(underHour, now, "أقل من ساعة", "%1\$d ساعة و %2\$d دقيقة", "%1\$d يوم و %2\$d ساعة")
        assertEquals("أقل من ساعة", text1)

        val text2 = AppointmentsBoardLogic.openDurationText(hoursMins, now, "أقل من ساعة", "%1\$d ساعة و %2\$d دقيقة", "%1\$d يوم و %2\$d ساعة")
        assertEquals("3 ساعة و 15 دقيقة", text2)

        val text3 = AppointmentsBoardLogic.openDurationText(daysHours, now, "أقل من ساعة", "%1\$d ساعة و %2\$d دقيقة", "%1\$d يوم و %2\$d ساعة")
        assertEquals("1 يوم و 2 ساعة", text3)
    }
}
