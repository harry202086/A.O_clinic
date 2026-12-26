package com.aoclinic.ui.screens.appointments

import com.aoclinic.data.db.AppointmentEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class ReceptionHomeLogicTest {

    @Test
    fun testCountersOverDay() {
        val now = System.currentTimeMillis()
        val dayStart = AppointmentsBoardLogic.dayStartOf(now)
        val appts = listOf(
            AppointmentEntity(id = "1", date = dayStart + 1000L, contactStatus = "BOOKED"),
            AppointmentEntity(id = "2", date = dayStart + 2000L, contactStatus = "ARRIVED"),
            AppointmentEntity(id = "3", date = dayStart + 3000L, contactStatus = "SEATED"),
            AppointmentEntity(id = "4", date = dayStart + 4000L, contactStatus = "COMPLETED"),
            AppointmentEntity(id = "5", date = dayStart + 5000L, contactStatus = "CANCELLED"),
            AppointmentEntity(id = "6", date = dayStart + 6000L, contactStatus = "NO_SHOW")
        )
        val day = AppointmentsBoardLogic.dayAppointments(appts, dayStart)
        val counters = AppointmentsBoardLogic.counters(day)
        assertEquals(1, counters.booked)
        assertEquals(1, counters.arrived)
        assertEquals(1, counters.chair)
        assertEquals(1, counters.done)
    }

    @Test
    fun testWaitingOrderArrivalOrder() {
        val dayStart = System.currentTimeMillis()
        val a1 = AppointmentEntity(id = "1", date = dayStart + 1000L, contactStatus = "ARRIVED", arrivedAt = 100L)
        val a2 = AppointmentEntity(id = "2", date = dayStart + 500L, contactStatus = "ARRIVED", arrivedAt = 50L)
        val waiting = AppointmentsBoardLogic.waitingOrder(listOf(a1, a2))
        assertEquals("2", waiting[0].id)
        assertEquals("1", waiting[1].id)
    }

    @Test
    fun testDayAppointmentsExcludesInvalidAndOtherDays() {
        val dayStart = 1000000L
        val a1 = AppointmentEntity(id = "1", date = dayStart + 1000L, contactStatus = "BOOKED")
        val a2 = AppointmentEntity(id = "2", date = dayStart + 86400000L + 1000L, contactStatus = "BOOKED")
        val a3 = AppointmentEntity(id = "3", date = dayStart + 1000L, contactStatus = "CANCELLED")
        val a4 = AppointmentEntity(id = "4", date = dayStart + 1000L, isDeleted = true, contactStatus = "BOOKED")
        val day = AppointmentsBoardLogic.dayAppointments(listOf(a1, a2, a3, a4), dayStart)
        assertEquals(1, day.size)
        assertEquals("1", day[0].id)
    }
}
