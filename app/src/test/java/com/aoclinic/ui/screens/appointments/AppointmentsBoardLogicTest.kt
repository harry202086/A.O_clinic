package com.aoclinic.ui.screens.appointments

import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.ToothRecordEntity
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
    fun testGeometry() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStart = cal.timeInMillis

        // 13:45
        val cal1345 = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 13)
            set(Calendar.MINUTE, 45)
        }
        val top1345 = AppointmentsBoardLogic.topDp(cal1345.timeInMillis, dayStart)
        assertEquals(182f, top1345, 0.001f)

        // 45 minutes duration height
        val height45 = AppointmentsBoardLogic.heightDp(45)
        assertEquals(74f, height45, 0.001f)

        // 12:00
        val cal1200 = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
        }
        val top1200 = AppointmentsBoardLogic.topDp(cal1200.timeInMillis, dayStart)
        assertEquals(0f, top1200, 0.001f)

        val height30 = AppointmentsBoardLogic.heightDp(30)
        assertEquals(48f, height30, 0.001f)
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
        val free = AppointmentsBoardLogic.freeSlotIndexes(dayApps)

        // 12:30 is index 1 -> free
        assertTrue(free.contains(1))
        // 13:00 is index 2 -> taken
        assertFalse(free.contains(2))
        // 13:30 is index 3 -> taken
        assertFalse(free.contains(3))
        // 14:00 is index 4 -> free
        assertTrue(free.contains(4))
        // 15:00 is index 6 -> free because NO_SHOW
        assertTrue(free.contains(6))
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
}
