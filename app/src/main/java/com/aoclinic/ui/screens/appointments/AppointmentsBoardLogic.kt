package com.aoclinic.ui.screens.appointments

import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.domain.AppointmentSchedule
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.RecordStatus
import com.aoclinic.domain.scheduledEnd
import java.util.Calendar

enum class BoardStatus { BOOKED, ARRIVED, CHAIR, DONE }

data class BoardCounters(
    val booked: Int = 0,
    val arrived: Int = 0,
    val chair: Int = 0,
    val done: Int = 0
)

object AppointmentsBoardLogic {
    const val DAY_START_MINUTE = 12 * 60
    const val DAY_END_MINUTE = 20 * 60
    const val SLOT_MINUTES = 30
    const val SLOT_HEIGHT_DP = 52
    const val SLOT_COUNT = (DAY_END_MINUTE - DAY_START_MINUTE) / SLOT_MINUTES

    fun statusOf(contactStatus: String): BoardStatus? {
        return when (contactStatus) {
            "ARRIVED" -> BoardStatus.ARRIVED
            "SEATED" -> BoardStatus.CHAIR
            "COMPLETED" -> BoardStatus.DONE
            "NO_SHOW", "CANCELLED" -> null
            else -> BoardStatus.BOOKED
        }
    }

    fun dayStartOf(millis: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun dayAppointments(all: List<AppointmentEntity>, dayStart: Long): List<AppointmentEntity> {
        val dayEnd = dayStart + 86_400_000L
        return all.filter { appt ->
            !appt.isDeleted && appt.date >= dayStart && appt.date < dayEnd && statusOf(appt.contactStatus) != null
        }
    }

    fun counters(day: List<AppointmentEntity>): BoardCounters {
        var booked = 0
        var arrived = 0
        var chair = 0
        var done = 0
        for (appt in day) {
            when (statusOf(appt.contactStatus)) {
                BoardStatus.BOOKED -> booked++
                BoardStatus.ARRIVED -> arrived++
                BoardStatus.CHAIR -> chair++
                BoardStatus.DONE -> done++
                null -> {}
            }
        }
        return BoardCounters(booked = booked, arrived = arrived, chair = chair, done = done)
    }

    fun topDp(date: Long, dayStart: Long): Float {
        val cal = Calendar.getInstance().apply { timeInMillis = date }
        val startMinute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return (startMinute - DAY_START_MINUTE) / SLOT_MINUTES.toFloat() * SLOT_HEIGHT_DP.toFloat()
    }

    fun heightDp(durationMinutes: Int): Float {
        return (AppointmentSchedule.effectiveDuration(durationMinutes) / SLOT_MINUTES.toFloat() * SLOT_HEIGHT_DP.toFloat()) - 4f
    }

    fun slotStartMillis(dayStart: Long, index: Int): Long {
        return dayStart + (DAY_START_MINUTE + index * SLOT_MINUTES) * 60_000L
    }

    fun freeSlotIndexes(day: List<AppointmentEntity>): List<Int> {
        val activeAppts = day.filter { !it.isDeleted && statusOf(it.contactStatus) != null }
        if (activeAppts.isEmpty()) {
            return (0 until SLOT_COUNT).toList()
        }
        val dayStart = dayStartOf(day.first().date)
        val free = mutableListOf<Int>()
        for (i in 0 until SLOT_COUNT) {
            val slotStart = slotStartMillis(dayStart, i)
            val slotEnd = slotStart + SLOT_MINUTES * 60_000L
            val overlaps = activeAppts.any { appt ->
                AppointmentSchedule.overlaps(slotStart, slotEnd, appt.date, appt.scheduledEnd())
            }
            if (!overlaps) {
                free.add(i)
            }
        }
        return free
    }

    fun minutesWaited(arrivedAt: Long?, now: Long): Int {
        if (arrivedAt == null || arrivedAt <= 0) return 0
        val waitedMs = now - arrivedAt
        if (waitedMs <= 0) return 0
        val mins = (waitedMs / 60_000L).toInt()
        return if (mins <= 0) 1 else mins
    }

    fun planItems(records: List<ToothRecordEntity>, appointments: List<AppointmentEntity>, now: Long): List<ToothRecordEntity> {
        return records.filter { record ->
            record.status == RecordStatus.PROPOSED && !record.isDeleted && appointments.none { appt ->
                !appt.isDeleted && appt.procedureId == record.id && appt.date >= now &&
                        appt.contactStatus != "CANCELLED" && appt.contactStatus != "NO_SHOW"
            }
        }
    }

    fun sessionCount(record: ToothRecordEntity): Int {
        return runCatching {
            ProcedureDetails.parse(record.detailsJson, record.procedureType).sessions.size
        }.getOrDefault(1).coerceAtLeast(1)
    }
}
