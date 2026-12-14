package com.aoclinic.ui.screens

import com.aoclinic.data.db.AppointmentEntity

fun homeCounters(appts: List<AppointmentEntity>): Triple<Int, Int, Int> {
    val valid = appts.filter { !it.isDeleted && it.contactStatus != "CANCELLED" && it.contactStatus != "NO_SHOW" }
    val total = valid.size
    val done = valid.count { it.isCompleted || it.contactStatus == "COMPLETED" }
    val remaining = total - done
    return Triple(total, remaining, done)
}

fun comingNext(appts: List<AppointmentEntity>): List<AppointmentEntity> {
    return appts.filter {
        !it.isDeleted &&
        it.contactStatus != "CANCELLED" &&
        it.contactStatus != "NO_SHOW" &&
        !it.isCompleted &&
        it.contactStatus != "COMPLETED" &&
        it.contactStatus != "SEATED"
    }
    .distinctBy { it.patientId to it.date }
    .sortedBy { it.date }
}
