package com.aoclinic.ui

import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.ui.screens.comingNext
import com.aoclinic.ui.screens.homeCounters
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeV2LogicTest {

    @Test
    fun testCountersIgnoreCancelledNoShowAndCountCompletedAsDone() {
        val appts = listOf(
            AppointmentEntity(id = "1", date = 1000L, contactStatus = "PENDING"),
            AppointmentEntity(id = "2", date = 2000L, contactStatus = "ARRIVED"),
            AppointmentEntity(id = "3", date = 3000L, contactStatus = "COMPLETED"),
            AppointmentEntity(id = "4", date = 4000L, isCompleted = true, contactStatus = "PENDING"),
            AppointmentEntity(id = "5", date = 5000L, contactStatus = "CANCELLED"),
            AppointmentEntity(id = "6", date = 6000L, contactStatus = "NO_SHOW"),
            AppointmentEntity(id = "7", date = 7000L, isDeleted = true, contactStatus = "PENDING")
        )

        val (total, remaining, done) = homeCounters(appts)
        assertEquals(4, total)
        assertEquals(2, done)
        assertEquals(2, remaining)
    }

    @Test
    fun testComingNextAscendingAndExcludesDone() {
        val appts = listOf(
            AppointmentEntity(id = "1", date = 3000L, contactStatus = "PENDING"),
            AppointmentEntity(id = "2", date = 1000L, contactStatus = "ARRIVED"),
            AppointmentEntity(id = "3", date = 2000L, contactStatus = "COMPLETED"),
            AppointmentEntity(id = "4", date = 4000L, contactStatus = "CANCELLED")
        )

        val next = comingNext(appts)
        assertEquals(2, next.size)
        assertEquals("2", next[0].id) // 1000L ARRIVED
        assertEquals("1", next[1].id) // 3000L PENDING
    }

    @Test
    fun testEmptyListGivesZeroCounters() {
        val (total, remaining, done) = homeCounters(emptyList())
        assertEquals(0, total)
        assertEquals(0, remaining)
        assertEquals(0, done)
        assertEquals(emptyList<AppointmentEntity>(), comingNext(emptyList()))
    }
}
