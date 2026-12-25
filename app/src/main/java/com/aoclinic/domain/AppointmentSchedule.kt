package com.aoclinic.domain

import com.aoclinic.data.db.AppointmentEntity

object AppointmentSchedule {
    const val DEFAULT_DURATION_MINUTES = 30
    fun endAt(startAt: Long, durationMinutes: Int): Long = startAt + durationMinutes.coerceAtLeast(1) * 60_000L
    fun overlaps(aStart: Long, aEnd: Long, bStart: Long, bEnd: Long): Boolean = aStart < bEnd && bStart < aEnd
}

fun AppointmentEntity.scheduledEnd(): Long = AppointmentSchedule.endAt(date, durationMinutes)
