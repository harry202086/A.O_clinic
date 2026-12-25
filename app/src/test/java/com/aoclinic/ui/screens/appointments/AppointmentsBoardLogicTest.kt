package com.aoclinic.ui.screens.appointments

import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AppointmentsBoardLogicTest {

    @Test
    fun testStatusOf() {
        assertEquals(BoardStatus.BOOKED, AppointmentsBoardLogic.statusOf("PENDING"))
        assertEquals(BoardStatus.BOOKED, AppointmentsBoardLogic.statusOf("CONFIRMED"))
        assertEquals(BoardStatus.ARRIVED, AppointmentsBoardLogic.statusOf("ARRIVED"))
        assertEquals(BoardStatus.CHAIR, AppointmentsBoardLogic.statusOf("SEATED"))
        assertEquals(BoardStatus.DONE, AppointmentsBoardLogic.statusOf("COMPLETED"))
        assertNull(AppointmentsBoardLogic.statusOf("NO_SHOW"))
        assertNull(AppointmentsBoardLogic.statusOf("CANCELLED"))
    }

    @Test
    fun testCounters() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val t = cal.timeInMillis

        val dayApps = listOf(
            AppointmentEntity(id = "1", patientId = "p1", date = t, contactStatus = "PENDING"),
            AppointmentEntity(id = "2", patientId = "p2", date = t + 1800000, contactStatus = "ARRIVED"),
            AppointmentEntity(id = "3", patientId = "p3", date = t + 3600000, contactStatus = "SEATED"),
            AppointmentEntity(id = "4", patientId = "p4", date = t + 5400000, contactStatus = "COMPLETED"),
            AppointmentEntity(id = "5", patientId = "p5", date = t + 7200000, contactStatus = "NO_SHOW"),
            AppointmentEntity(id = "6", patientId = "p6", date = t + 9000000, contactStatus = "CANCELLED")
        )

        val counters = AppointmentsBoardLogic.counters(dayApps)
        assertEquals(1, counters.booked)
        assertEquals(1, counters.arrived)
        assertEquals(1, counters.chair)
        assertEquals(1, counters.done)
    }

    @Test
    fun testWindowForAndTopDp() {
        // 1. windowFor(emptyList()) is DayWindow(480, 1200) with slotCount 24
        val emptyWindow = AppointmentsBoardLogic.windowFor(emptyList())
        assertEquals(480, emptyWindow.startMinute)
        assertEquals(1200, emptyWindow.endMinute)
        assertEquals(24, emptyWindow.slotCount)

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStart = cal.timeInMillis

        // 2. Day holding only a 10:00 appointment of 30 minutes: window 480..1200, topDp 208f
        val cal1000 = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
        }
        val appt1000 = AppointmentEntity(id = "1", patientId = "p1", date = cal1000.timeInMillis, durationMinutes = 30, contactStatus = "PENDING")
        val window1000 = AppointmentsBoardLogic.windowFor(listOf(appt1000))
        assertEquals(480, window1000.startMinute)
        assertEquals(1200, window1000.endMinute)
        val top1000 = AppointmentsBoardLogic.topDp(cal1000.timeInMillis, dayStart, window1000)
        assertEquals(208f, top1000, 0.001f)

        // 3. Day whose last appointment starts 19:30 for 45 minutes: window endMinute 1230, slotCount 25, topDp 1196f
        val cal1930 = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 19)
            set(Calendar.MINUTE, 30)
        }
        val appt1930 = AppointmentEntity(id = "2", patientId = "p2", date = cal1930.timeInMillis, durationMinutes = 45, contactStatus = "PENDING")
        val window1930 = AppointmentsBoardLogic.windowFor(listOf(appt1930))
        assertEquals(1230, window1930.endMinute)
        assertEquals(25, window1930.slotCount)
        val top1930 = AppointmentsBoardLogic.topDp(cal1930.timeInMillis, dayStart, window1930)
        assertEquals(1196f, top1930, 0.001f)

        // 4. topDp never returns a negative value: an appointment at 09:15 gives 130f
        val cal0915 = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 15)
        }
        val top0915 = AppointmentsBoardLogic.topDp(cal0915.timeInMillis, dayStart, window1000)
        assertEquals(130f, top0915, 0.001f)
    }

    @Test
    fun testFreeSlotIndexes() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        // 13:00 - 14:00 (duration 60 min)
        val cal1300 = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 13)
            set(Calendar.MINUTE, 0)
        }
        val apptTaken = AppointmentEntity(id = "1", patientId = "p1", date = cal1300.timeInMillis, durationMinutes = 60, contactStatus = "PENDING")

        // 15:00 NO_SHOW
        val cal1500 = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 15)
            set(Calendar.MINUTE, 0)
        }
        val apptNoShow = AppointmentEntity(id = "2", patientId = "p2", date = cal1500.timeInMillis, durationMinutes = 30, contactStatus = "NO_SHOW")

        val dayApps = listOf(apptTaken, apptNoShow)
        val window = AppointmentsBoardLogic.windowFor(dayApps)
        val free = AppointmentsBoardLogic.freeSlotIndexes(dayApps, window)

        // 12:30 is index 9 (startMinute 480 -> 12:30 is 750 -> (750-480)/30 = 9) -> free
        val idx1230 = (12 * 60 + 30 - window.startMinute) / 30
        assertTrue(free.contains(idx1230))
        // 13:00 is index 10 -> taken
        val idx1300 = (13 * 60 - window.startMinute) / 30
        assertFalse(free.contains(idx1300))
        // 13:30 is index 11 -> taken
        val idx1330 = (13 * 60 + 30 - window.startMinute) / 30
        assertFalse(free.contains(idx1330))
        // 14:00 is index 12 -> free
        val idx1400 = (14 * 60 - window.startMinute) / 30
        assertTrue(free.contains(idx1400))
        // 15:00 is index 14 -> free because NO_SHOW
        val idx1500 = (15 * 60 - window.startMinute) / 30
        assertTrue(free.contains(idx1500))
    }

    @Test
    fun testMinutesWaited() {
        val now = 1000000L
        assertEquals(12, AppointmentsBoardLogic.minutesWaited(now - 12 * 60000L, now))
        assertEquals(0, AppointmentsBoardLogic.minutesWaited(null, now))
        assertEquals(1, AppointmentsBoardLogic.minutesWaited(now - 30000L, now))
    }

    @Test
    fun testPlanItems() {
        val now = 1000000L
        val tomorrow = now + 86400000L

        val proposedRecord = ToothRecordEntity(
            id = "rec1",
            clinicId = "c1",
            visitId = "v1",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.PROPOSED
        )

        val completedRecord = ToothRecordEntity(
            id = "rec2",
            clinicId = "c1",
            visitId = "v1",
            toothNumber = 17,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.COMPLETED
        )

        val records = listOf(proposedRecord, completedRecord)

        // 1. Proposed record with no appointment -> listed
        val plan1 = AppointmentsBoardLogic.planItems(records, emptyList(), now)
        assertEquals(1, plan1.size)
        assertEquals("rec1", plan1[0].id)

        // 2. Proposed record with BOOKED appointment tomorrow -> not listed
        val apptTomorrow = AppointmentEntity(id = "a1", patientId = "p1", procedureId = "rec1", date = tomorrow, contactStatus = "PENDING")
        val plan2 = AppointmentsBoardLogic.planItems(records, listOf(apptTomorrow), now)
        assertTrue(plan2.isEmpty())

        // 3. Appointment updated to NO_SHOW -> listed again
        val apptNoShow = apptTomorrow.copy(contactStatus = "NO_SHOW")
        val plan3 = AppointmentsBoardLogic.planItems(records, listOf(apptNoShow), now)
        assertEquals(1, plan3.size)
        assertEquals("rec1", plan3[0].id)

        // 4. Completed record is never listed
        val plan4 = AppointmentsBoardLogic.planItems(listOf(completedRecord), emptyList(), now)
        assertTrue(plan4.isEmpty())
    }

    @Test
    fun testPlanItemPatient() {
        val visitMap = mapOf("V1" to VisitEntity(id = "V1", patientId = "P1", patientName = "Mona"))
        val patients = listOf(PatientEntity(id = "P1", name = "Mona Live"))
        val record1 = ToothRecordEntity(id = "R1", clinicId = "c1", visitId = "V1")

        // 1. visit "V1" mapped to VisitEntity(patientId = "P1", patientName = "Mona") gives ("P1", "Mona")
        val (pid1, name1) = AppointmentsBoardLogic.planItemPatient(record1, visitMap, patients)
        assertEquals("P1", pid1)
        assertEquals("Mona", name1)

        // 2. a blank visit name falls back to the live patient name
        val visitBlank = mapOf("V2" to VisitEntity(id = "V2", patientId = "P1", patientName = ""))
        val record2 = ToothRecordEntity(id = "R2", clinicId = "c1", visitId = "V2")
        val (pid2, name2) = AppointmentsBoardLogic.planItemPatient(record2, visitBlank, patients)
        assertEquals("P1", pid2)
        assertEquals("Mona Live", name2)

        // 3. an unknown visit gives ("", "")
        val recordUnknown = ToothRecordEntity(id = "R3", clinicId = "c1", visitId = "UNKNOWN")
        val (pid3, name3) = AppointmentsBoardLogic.planItemPatient(recordUnknown, emptyMap(), emptyList())
        assertEquals("", pid3)
        assertEquals("", name3)
    }

    @Test
    fun testHasPainAndClinicalLine() {
        val recordPain = ToothRecordEntity(
            id = "R1",
            clinicId = "c1",
            toothNumber = 36,
            detailsJson = """{"painLevel":3}"""
        )

        // hasPain is true
        assertTrue(AppointmentsBoardLogic.hasPain(recordPain))

        // clinicalLine with pain
        val line1 = AppointmentsBoardLogic.clinicalLine(recordPain, "حشو", "جلسة 1", "ألم", "عام")
        assertEquals("#36 · حشو · جلسة 1 · ألم", line1)

        // toothNumber 0 uses general label
        val recordGeneral = ToothRecordEntity(
            id = "R2",
            clinicId = "c1",
            toothNumber = 0,
            detailsJson = "{}"
        )
        assertFalse(AppointmentsBoardLogic.hasPain(recordGeneral))
        val line2 = AppointmentsBoardLogic.clinicalLine(recordGeneral, "تنظيف", "جلسة 1", "ألم", "عام")
        assertEquals("عام · تنظيف · جلسة 1", line2)

        // null record with blank label gives null
        val lineNull = AppointmentsBoardLogic.clinicalLine(null, "", "", "ألم", "عام")
        assertNull(lineNull)
    }
}
