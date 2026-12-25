package com.aoclinic.domain

import com.aoclinic.data.db.AppointmentEntity

object AppointmentSchedule {
    const val DEFAULT_DURATION_MINUTES = 30

    fun effectiveDuration(durationMinutes: Int): Int =
        if (durationMinutes > 0) durationMinutes else DEFAULT_DURATION_MINUTES

    fun endAt(startAt: Long, durationMinutes: Int): Long =
        startAt + effectiveDuration(durationMinutes) * 60_000L

    fun overlaps(aStart: Long, aEnd: Long, bStart: Long, bEnd: Long): Boolean =
        aStart < bEnd && bStart < aEnd

    fun floorToMinute(millis: Long): Long = millis / 60_000L * 60_000L
}

fun AppointmentEntity.withEffectiveDuration(): AppointmentEntity =
    copy(durationMinutes = AppointmentSchedule.effectiveDuration(durationMinutes))

fun AppointmentEntity.withMinuteAlignedDate(): AppointmentEntity =
    copy(date = AppointmentSchedule.floorToMinute(date))

fun AppointmentEntity.scheduledEnd(): Long = AppointmentSchedule.endAt(date, durationMinutes)
