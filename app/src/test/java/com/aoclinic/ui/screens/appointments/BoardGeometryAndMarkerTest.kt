package com.aoclinic.ui.screens.appointments

import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.domain.EncounterStatus
import org.junit.Assert.assertEquals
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
            contactStatus = "ARRIVED"
        )
        assertEquals(0, AppointmentsBoardLogic.lateMinutes(arrivedAppt, now))
    }

    @Test
    fun testNowTopDp() {
        val window = DayWindow(8 * 60, 20 * 60) // 8:00 to 20:00

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 11)
            set(Calendar.MINUTE, 30)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStart = cal.clone().let {
            (it as Calendar).set(Calendar.HOUR_OF_DAY, 0)
            it.set(Calendar.MINUTE, 0)
            it.timeInMillis
        }

        val topDp = AppointmentsBoardLogic.nowTopDp(cal.timeInMillis, dayStart, window)
        assertEquals(364f, topDp, 0.001f)

        val beforeCal = (cal.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, 7) }
        val beforeTopDp = AppointmentsBoardLogic.nowTopDp(beforeCal.timeInMillis, dayStart, window)
        assertEquals(0f, beforeTopDp, 0.001f)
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
}
