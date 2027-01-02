package com.aoclinic.ui.screens.appointments

import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.domain.EncounterStatus
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import com.aoclinic.ui.theme.ArabicStrings
import com.aoclinic.ui.theme.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class BoardGeometryAndMarkerTest {

    @Test
    fun testLateMinutes() {
        val now = 1_000_000_000L

        val futureAppt = AppointmentEntity(
            id = "a1",
            clinicId = "c1",
            patientId = "p1",
            date = now + 600_000L,
            contactStatus = "PENDING"
        )
        assertEquals(0, AppointmentsBoardLogic.lateMinutes(futureAppt, now))

        val lateAppt = AppointmentEntity(
            id = "a2",
            clinicId = "c1",
            patientId = "p1",
            date = now - 30 * 60_000L,
            contactStatus = "PENDING"
        )
        assertEquals(30, AppointmentsBoardLogic.lateMinutes(lateAppt, now))

        val arrivedAppt = AppointmentEntity(
            id = "a3",
            clinicId = "c1",
            patientId = "p1",
            date = now - 30 * 60_000L,
            arrivedAt = now - 30 * 60_000L,
            contactStatus = "ARRIVED"
        )
        assertEquals(0, AppointmentsBoardLogic.lateMinutes(arrivedAppt, now))

        val lateArrivedAppt = AppointmentEntity(
            id = "a4",
            clinicId = "c1",
            patientId = "p1",
            date = now - 30 * 60_000L,
            arrivedAt = now - 10 * 60_000L,
            contactStatus = "ARRIVED"
        )
        assertEquals(20, AppointmentsBoardLogic.lateMinutes(lateArrivedAppt, now))
    }

    @Test
    fun testNowTopDp() {
        val window = DayWindow(10 * 60, 22 * 60) // 10:00 to 22:00

        val cal0900 = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        assertNull(AppointmentsBoardLogic.nowTopDp(cal0900.timeInMillis, window))

        val cal1000 = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 10); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val top1000 = AppointmentsBoardLogic.nowTopDp(cal1000.timeInMillis, window)
        assertNotNull(top1000)
        assertEquals(0f, top1000!!, 0.001f)

        val cal2200 = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 22); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        assertNull(AppointmentsBoardLogic.nowTopDp(cal2200.timeInMillis, window))

        val cal1500 = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 15); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val top1500 = AppointmentsBoardLogic.nowTopDp(cal1500.timeInMillis, window)
        assertNotNull(top1500)
        assertEquals(520f, top1500!!, 0.001f)
    }

    @Test
    fun testOpenVisitAppointmentIds() {
        val openVisit = VisitEntity(
            id = "v1",
            clinicId = "c1",
            patientId = "p1",
            objectiveId = "A1",
            isClosed = false,
            isDeleted = false,
            status = EncounterStatus.OPEN
        )
        val closedVisit = VisitEntity(
            id = "v2",
            clinicId = "c1",
            patientId = "p2",
            objectiveId = "A2",
            isClosed = true,
            isDeleted = false,
            status = EncounterStatus.COMPLETED
        )
        val nullObjVisit = VisitEntity(
            id = "v3",
            clinicId = "c1",
            patientId = "p3",
            objectiveId = null,
            isClosed = false,
            isDeleted = false,
            status = EncounterStatus.OPEN
        )
        val deletedVisit = VisitEntity(
            id = "v4",
            clinicId = "c1",
            patientId = "p4",
            objectiveId = "A4",
            isClosed = false,
            isDeleted = true,
            status = EncounterStatus.OPEN
        )

        val set = AppointmentsBoardLogic.openVisitAppointmentIds(listOf(openVisit, closedVisit, nullObjVisit, deletedVisit))
        assertEquals(1, set.size)
        assertTrue(set.contains("A1"))
    }

    @Test
    fun testDayCountText() {
        val arStrings = ArabicStrings.appointmentGroup
        val enStrings = EnglishStrings.appointmentGroup

        assertEquals("1 موعد", AppointmentsBoardLogic.dayCountText(1, arStrings, true))
        assertEquals("2 موعدين", AppointmentsBoardLogic.dayCountText(2, arStrings, true))
        assertEquals("0 موعد", AppointmentsBoardLogic.dayCountText(0, arStrings, true))
        assertEquals("5 مواعيد", AppointmentsBoardLogic.dayCountText(5, arStrings, true))
        assertEquals("11 موعدًا", AppointmentsBoardLogic.dayCountText(11, arStrings, true))
        assertEquals("100 موعدًا", AppointmentsBoardLogic.dayCountText(100, arStrings, true))

        assertEquals("1 appointment", AppointmentsBoardLogic.dayCountText(1, enStrings, false))
        assertEquals("2 appointments", AppointmentsBoardLogic.dayCountText(2, enStrings, false))
        assertEquals("11 appointments", AppointmentsBoardLogic.dayCountText(11, enStrings, false))
    }

    @Test
    fun testNeedsBookingPatientResolution() {
        val now = 5000L
        val visit = VisitEntity(
            id = "VIS_1",
            clinicId = "c1",
            patientId = "P1",
            patientName = "Patient One",
            isClosed = false
        )
        val recordWithVisit = ToothRecordEntity(
            id = "REC_1",
            clinicId = "c1",
            visitId = "VIS_1",
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.PROPOSED
        )
        val recordNoPatient = ToothRecordEntity(
            id = "REC_2",
            clinicId = "c1",
            visitId = "VIS_NONE",
            procedureType = ProcedureType.CROWN,
            status = RecordStatus.PROPOSED
        )

        val entries = AppointmentsBoardLogic.needsBooking(
            appointments = emptyList(),
            planItems = listOf(recordWithVisit, recordNoPatient),
            now = now,
            visitById = mapOf("VIS_1" to visit)
        )

        assertEquals(1, entries.size)
        assertEquals("P1", entries[0].patientId)
        assertEquals("Patient One", entries[0].patientName)
        assertEquals("REC_1", entries[0].procedureId)
    }

    @Test
    fun testDayStateAndBookingDays() {
        val todayStart = 100_000_000L
        val days = AppointmentsBoardLogic.dayStarts(todayStart, 5)
        val today = days[0]
        val tomorrow = days[1]

        val now = today + 23 * 3600_000L // 23:00 today

        // Yesterday is OVER
        assertEquals(AppointmentsBoardLogic.BookingDayState.OVER, AppointmentsBoardLogic.dayState(emptyList(), today - 86400000L, today, now))

        // Today with slots in past is OVER
        assertEquals(AppointmentsBoardLogic.BookingDayState.OVER, AppointmentsBoardLogic.dayState(emptyList(), today, today, now))

        // Tomorrow (empty -> OPEN)
        assertEquals(AppointmentsBoardLogic.BookingDayState.OPEN, AppointmentsBoardLogic.dayState(emptyList(), tomorrow, today, now))

        // initialBookingDay falls forward from today (OVER/FULL) to tomorrow (OPEN)
        val initialDay = AppointmentsBoardLogic.initialBookingDay(today, days, emptyList(), today, now)
        assertEquals(tomorrow, initialDay)
    }
}
