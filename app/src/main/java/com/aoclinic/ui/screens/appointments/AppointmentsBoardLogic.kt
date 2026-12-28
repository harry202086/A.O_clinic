package com.aoclinic.ui.screens.appointments

import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.db.TreatmentCaseEntity
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.domain.AppointmentSchedule
import com.aoclinic.domain.EncounterStatus
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.RecordStatus
import com.aoclinic.domain.ToothSymptoms
import com.aoclinic.domain.scheduledEnd
import com.aoclinic.ui.theme.AppointmentStrings
import com.aoclinic.ui.theme.ArabicStrings
import com.aoclinic.ui.theme.EnglishStrings
import com.aoclinic.ui.theme.v2.AppLanguage
import com.aoclinic.ui.theme.v2.resolveIsArabic
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class BoardStatus { BOOKED, ARRIVED, CHAIR, DONE }

data class BoardCounters(
    val booked: Int = 0,
    val arrived: Int = 0,
    val chair: Int = 0,
    val done: Int = 0
)

data class DayWindow(val startMinute: Int, val endMinute: Int) {
    val slotCount: Int get() = (endMinute - startMinute) / AppointmentsBoardLogic.SLOT_MINUTES
}

data class BookingDraft(
    val startAt: Long?,
    val planItem: ToothRecordEntity?,
    val patientId: String? = null
)

data class RescheduleDraft(
    val appointmentId: String,
    val patientId: String,
    val patientName: String,
    val procedureId: String?,
    val originalDate: Long,
    val durationMinutes: Int,
    val cancelReasonCode: String? = null
)

data class CancelOutcome(val draft: RescheduleDraft)

data class NeedsBookingEntry(
    val patientId: String,
    val patientName: String,
    val procedureId: String?,
    val lastDate: Long,
    val cancelReasonCode: String? = null,
    val originalDate: Long? = null
)

object AppointmentsBoardLogic {
    const val BASE_START_MINUTE = 8 * 60
    const val BASE_END_MINUTE = 20 * 60
    const val SLOT_MINUTES = 30
    const val SLOT_HEIGHT_DP = 52
    const val NOW_DOT_DP = 6
    const val NOW_LABEL_GAP_DP = 4

    private val json = Json { ignoreUnknownKeys = true }

    fun appointmentStringsFor(appLanguage: AppLanguage, deviceLanguage: String): AppointmentStrings {
        return if (resolveIsArabic(appLanguage, deviceLanguage)) ArabicStrings.appointmentGroup else EnglishStrings.appointmentGroup
    }

    fun dayCountText(count: Int, strings: AppointmentStrings, isArabic: Boolean): String {
        val template = when (count) {
            1 -> strings.day_count_one
            2 -> strings.day_count_two
            0 -> strings.day_count_few
            in 3..10 -> strings.day_count_few
            else -> strings.day_count_many
        }
        return String.format(Locale.getDefault(), template, count)
    }

    enum class BookingDayState { OPEN, FULL, OVER }

    fun dayState(
        dayApps: List<AppointmentEntity>,
        dayStart: Long,
        todayStart: Long,
        now: Long
    ): BookingDayState {
        if (dayStart < todayStart) return BookingDayState.OVER
        val window = windowFor(dayApps)
        val freeIndexes = freeSlotIndexes(dayApps, window)
        val bookable = bookableIndexes(freeIndexes, dayStart, window, now, dayStart == todayStart)
        if (bookable.isNotEmpty()) return BookingDayState.OPEN
        if (freeIndexes.isNotEmpty()) return BookingDayState.OVER
        return BookingDayState.FULL
    }

    fun firstBookableDay(
        days: List<Long>,
        appointments: List<AppointmentEntity>,
        todayStart: Long,
        now: Long
    ): Long? {
        for (dayStart in days) {
            val dayApps = dayAppointments(appointments, dayStart)
            if (dayState(dayApps, dayStart, todayStart, now) == BookingDayState.OPEN) {
                return dayStart
            }
        }
        return null
    }

    fun initialBookingDay(
        preferredDay: Long,
        days: List<Long>,
        appointments: List<AppointmentEntity>,
        todayStart: Long,
        now: Long
    ): Long? {
        val prefApps = dayAppointments(appointments, preferredDay)
        if (dayState(prefApps, preferredDay, todayStart, now) == BookingDayState.OPEN) {
            return preferredDay
        }
        val forwardDays = days.filter { it >= preferredDay }
        for (dayStart in forwardDays) {
            val dayApps = dayAppointments(appointments, dayStart)
            if (dayState(dayApps, dayStart, todayStart, now) == BookingDayState.OPEN) {
                return dayStart
            }
        }
        return null
    }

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

    fun dayStarts(todayStart: Long, count: Int = 10): List<Long> {
        val result = mutableListOf<Long>()
        val cal = Calendar.getInstance().apply {
            timeInMillis = todayStart
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        for (i in 0 until count) {
            val stepCal = cal.clone() as Calendar
            stepCal.add(Calendar.DAY_OF_MONTH, i)
            stepCal.set(Calendar.HOUR_OF_DAY, 0)
            stepCal.set(Calendar.MINUTE, 0)
            stepCal.set(Calendar.SECOND, 0)
            stepCal.set(Calendar.MILLISECOND, 0)
            result.add(stepCal.timeInMillis)
        }
        return result
    }

    fun dayAppointments(all: List<AppointmentEntity>, dayStart: Long): List<AppointmentEntity> {
        val nextDayStart = dayStarts(dayStart, 2).getOrElse(1) { dayStart + 86_400_000L }
        return all.filter { appt ->
            !appt.isDeleted && appt.date >= dayStart && appt.date < nextDayStart && statusOf(appt.contactStatus) != null
        }.sortedBy { it.date }
    }

    fun clusterAppointments(apps: List<AppointmentEntity>): List<List<AppointmentEntity>> {
        if (apps.isEmpty()) return emptyList()
        val sorted = apps.sortedBy { it.date }
        val visited = mutableSetOf<String>()
        val clusters = mutableListOf<List<AppointmentEntity>>()

        for (app in sorted) {
            if (app.id in visited) continue
            val cluster = mutableListOf(app)
            visited.add(app.id)

            var added = true
            while (added) {
                added = false
                for (other in sorted) {
                    if (other.id in visited) continue
                    val overlapsWithCluster = cluster.any { c ->
                        AppointmentSchedule.overlaps(c.date, c.scheduledEnd(), other.date, other.scheduledEnd())
                    }
                    if (overlapsWithCluster) {
                        cluster.add(other)
                        visited.add(other.id)
                        added = true
                    }
                }
            }
            clusters.add(cluster.sortedBy { it.date })
        }
        return clusters
    }

    fun arrivalKey(appointment: AppointmentEntity): Long {
        return appointment.arrivedAt ?: appointment.seatedAt ?: appointment.updatedAt
    }

    fun effectiveStart(appointment: AppointmentEntity): Long {
        return appointment.seatedAt ?: appointment.date
    }

    fun waitingThresholdLevel(waitedMinutes: Int): Int {
        return when {
            waitedMinutes >= 40 -> 2
            waitedMinutes >= 20 -> 1
            else -> 0
        }
    }

    data class ClusterGeometry(
        val lanes: Int,
        val laneWidth: Float,
        val hasTile: Boolean,
        val tileWidth: Float,
        val hasRail: Boolean
    )

    fun clusterGeometry(clusterSize: Int): ClusterGeometry {
        return when {
            clusterSize <= 1 -> ClusterGeometry(lanes = 1, laneWidth = 0f, hasTile = false, tileWidth = 0f, hasRail = false)
            clusterSize == 2 -> ClusterGeometry(lanes = 2, laneWidth = 149f, hasTile = false, tileWidth = 0f, hasRail = true)
            else -> ClusterGeometry(lanes = 2, laneWidth = 127f, hasTile = true, tileWidth = 40f, hasRail = true)
        }
    }

    fun waitingOrder(day: List<AppointmentEntity>): List<AppointmentEntity> {
        return day.filter { it.contactStatus == "ARRIVED" }
            .sortedWith(
                compareBy<AppointmentEntity> { arrivalKey(it) }
                    .thenBy { it.date }
                    .thenBy { it.id }
            )
    }

    fun nextCase(day: List<AppointmentEntity>, now: Long): AppointmentEntity? {
        return day.filter {
            val st = statusOf(it.contactStatus)
            st == BoardStatus.BOOKED && it.date >= now
        }.sortedBy { it.date }.firstOrNull()
    }

    fun isShortcutMenuAllowed(contactStatus: String): Boolean {
        return statusOf(contactStatus) == BoardStatus.BOOKED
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

    fun windowFor(day: List<AppointmentEntity>): DayWindow {
        val active = day.filter { !it.isDeleted && statusOf(it.contactStatus) != null }
        if (active.isEmpty()) {
            return DayWindow(BASE_START_MINUTE, BASE_END_MINUTE)
        }
        var earliestStart = BASE_START_MINUTE
        var latestEnd = BASE_END_MINUTE

        for (appt in active) {
            val calStart = Calendar.getInstance().apply { timeInMillis = appt.date }
            val startMin = calStart.get(Calendar.HOUR_OF_DAY) * 60 + calStart.get(Calendar.MINUTE)
            if (startMin < earliestStart) earliestStart = startMin

            val calEnd = Calendar.getInstance().apply { timeInMillis = appt.scheduledEnd() }
            var endMin = calEnd.get(Calendar.HOUR_OF_DAY) * 60 + calEnd.get(Calendar.MINUTE)
            if (endMin == 0 && appt.scheduledEnd() > appt.date) endMin = 24 * 60
            if (endMin > latestEnd) latestEnd = endMin
        }

        fun floor30(m: Int) = m / 30 * 30
        fun ceil30(m: Int) = (m + 29) / 30 * 30

        val start = minOf(BASE_START_MINUTE, floor30(earliestStart))
        val end = maxOf(BASE_END_MINUTE, ceil30(latestEnd))
        return DayWindow(start, end)
    }

    fun topDp(date: Long, dayStart: Long, window: DayWindow): Float {
        val cal = Calendar.getInstance().apply { timeInMillis = date }
        val minute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val raw = (minute - window.startMinute) / SLOT_MINUTES.toFloat() * SLOT_HEIGHT_DP.toFloat()
        return raw.coerceIn(0f, (window.slotCount * SLOT_HEIGHT_DP - 4).toFloat())
    }

    fun heightDp(durationMinutes: Int): Float {
        return (AppointmentSchedule.effectiveDuration(durationMinutes) / SLOT_MINUTES.toFloat() * SLOT_HEIGHT_DP.toFloat()) - 4f
    }

    fun slotStartMillis(dayStart: Long, index: Int, window: DayWindow): Long {
        return dayStart + (window.startMinute + index * SLOT_MINUTES) * 60_000L
    }

    fun freeSlotIndexes(day: List<AppointmentEntity>, window: DayWindow): List<Int> {
        val activeAppts = day.filter { !it.isDeleted && statusOf(it.contactStatus) != null }
        if (activeAppts.isEmpty()) {
            return (0 until window.slotCount).toList()
        }
        val dayStart = dayStartOf(day.first().date)
        val free = mutableListOf<Int>()
        for (i in 0 until window.slotCount) {
            val slotStart = slotStartMillis(dayStart, i, window)
            val slotEnd = slotStart + SLOT_MINUTES * 60_000L
            val overlaps = activeAppts.any { appt ->
                val effStart = effectiveStart(appt)
                val effEnd = AppointmentSchedule.endAt(effStart, appt.durationMinutes)
                AppointmentSchedule.overlaps(slotStart, slotEnd, effStart, effEnd)
            }
            if (!overlaps) {
                free.add(i)
            }
        }
        return free
    }

    fun bookableIndexes(
        freeIndexes: List<Int>,
        dayStart: Long,
        window: DayWindow,
        now: Long,
        isToday: Boolean
    ): List<Int> {
        return if (isToday) {
            freeIndexes.filter { idx ->
                slotStartMillis(dayStart, idx, window) >= now
            }
        } else {
            freeIndexes
        }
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

    fun planItemPatient(
        record: ToothRecordEntity,
        visitById: Map<String, VisitEntity>,
        caseById: Map<String, TreatmentCaseEntity>,
        patients: List<PatientEntity>,
        appointments: List<AppointmentEntity>,
        placeholder: String
    ): Pair<String, String> {
        val visit = visitById[record.visitId]
        if (visit != null) {
            val pid = visit.patientId
            val name = visit.patientName.ifBlank { patients.find { it.id == pid }?.name ?: "" }
            if (pid.isNotBlank() || name.isNotBlank()) {
                return Pair(pid, name.ifBlank { placeholder })
            }
        }

        val caseEntity = caseById[record.caseId]
        if (caseEntity != null) {
            val pid = caseEntity.patientId
            val name = patients.find { it.id == pid }?.name ?: ""
            if (pid.isNotBlank() || name.isNotBlank()) {
                return Pair(pid, name.ifBlank { placeholder })
            }
        }

        val matchingAppt = appointments.firstOrNull { !it.isDeleted && it.procedureId == record.id }
        if (matchingAppt != null) {
            val pid = matchingAppt.patientId
            val name = matchingAppt.patientName.ifBlank { patients.find { it.id == pid }?.name ?: "" }
            if (pid.isNotBlank() || name.isNotBlank()) {
                return Pair(pid, name.ifBlank { placeholder })
            }
        }

        return Pair("", placeholder)
    }

    fun hasPain(record: ToothRecordEntity): Boolean {
        return runCatching {
            val symptoms = json.decodeFromString<ToothSymptoms>(record.symptomsJson)
            symptoms.painLevel > 0
        }.getOrElse {
            runCatching {
                val match = Regex(""""painLevel"\s*:\s*([1-9]\d*)""").find(record.symptomsJson)
                match != null
            }.getOrDefault(false)
        }
    }

    fun lateMinutes(appointment: AppointmentEntity, now: Long): Int {
        val isBooked = appointment.contactStatus != "ARRIVED" &&
                appointment.contactStatus != "SEATED" &&
                appointment.contactStatus != "COMPLETED" &&
                appointment.contactStatus != "CANCELLED" &&
                appointment.contactStatus != "NO_SHOW"
        if (!isBooked || now <= appointment.date) return 0
        val mins = ((now - appointment.date) / 60_000L).toInt()
        return if (mins <= 0) 1 else mins
    }

    fun nowTopDp(now: Long, window: DayWindow): Float {
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val minute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val raw = (minute - window.startMinute) / SLOT_MINUTES.toFloat() * SLOT_HEIGHT_DP.toFloat()
        val totalHeight = window.slotCount * SLOT_HEIGHT_DP.toFloat()
        return raw.coerceIn(0f, totalHeight)
    }

    fun openVisitAppointmentIds(visits: List<VisitEntity>): Set<String> {
        return visits.filter { !it.isClosed && !it.isDeleted && !it.objectiveId.isNullOrBlank() }
            .mapNotNull { it.objectiveId }
            .toSet()
    }

    fun blockLine(parts: List<String?>): String {
        return parts.filter { !it.isNullOrBlank() }.map { it!!.trim() }.filter { it.isNotBlank() }.joinToString(" · ")
    }

    fun needsBooking(
        appointments: List<AppointmentEntity>,
        planItems: List<ToothRecordEntity>,
        now: Long,
        visitById: Map<String, VisitEntity> = emptyMap(),
        caseById: Map<String, TreatmentCaseEntity> = emptyMap()
    ): List<NeedsBookingEntry> {
        val activeAppts = appointments.filter { !it.isDeleted }
        val map = mutableMapOf<Pair<String, String?>, NeedsBookingEntry>()

        val apptGroups = activeAppts.groupBy { Pair(it.patientId, it.procedureId) }

        for ((pair, group) in apptGroups) {
            val (pid, procId) = pair
            if (pid.isBlank()) continue
            val cancelledAppts = group.filter { it.contactStatus == "CANCELLED" }
            if (cancelledAppts.isNotEmpty()) {
                val hasFutureBooking = group.any {
                    it.contactStatus != "CANCELLED" && it.contactStatus != "NO_SHOW" && it.date >= now
                }
                if (!hasFutureBooking) {
                    val newestCancelled = cancelledAppts.maxByOrNull { it.date }!!
                    val pName = group.firstOrNull { it.patientName.isNotBlank() }?.patientName ?: ""
                    map[pair] = NeedsBookingEntry(
                        patientId = pid,
                        patientName = pName,
                        procedureId = procId,
                        lastDate = newestCancelled.date,
                        cancelReasonCode = newestCancelled.cancelReason,
                        originalDate = newestCancelled.date
                    )
                }
            }
        }

        for (record in planItems) {
            val linkedAppt = activeAppts.find { it.procedureId == record.id }
            val visit = visitById[record.visitId]
            val caseEntity = caseById[record.caseId]

            val pid = when {
                !linkedAppt?.patientId.isNullOrBlank() -> linkedAppt!!.patientId
                !visit?.patientId.isNullOrBlank() -> visit!!.patientId
                !caseEntity?.patientId.isNullOrBlank() -> caseEntity!!.patientId
                else -> ""
            }

            if (pid.isBlank()) continue

            val pName = when {
                !linkedAppt?.patientName.isNullOrBlank() -> linkedAppt!!.patientName
                !visit?.patientName.isNullOrBlank() -> visit!!.patientName
                else -> ""
            }

            val pair = Pair(pid, record.id)

            if (!map.containsKey(pair)) {
                val lastDate = linkedAppt?.date ?: 0L
                map[pair] = NeedsBookingEntry(
                    patientId = pid,
                    patientName = pName,
                    procedureId = record.id,
                    lastDate = lastDate,
                    cancelReasonCode = null,
                    originalDate = null
                )
            }
        }

        return map.values.filter { it.patientId.isNotBlank() }.sortedBy { it.lastDate }
    }

    fun patientRecords(
        patientId: String,
        toothRecords: List<ToothRecordEntity>,
        visitById: Map<String, VisitEntity>,
        caseById: Map<String, TreatmentCaseEntity>
    ): List<ToothRecordEntity> {
        if (patientId.isBlank()) return emptyList()
        return toothRecords.filter { record ->
            val visitPatientId = visitById[record.visitId]?.patientId
            val casePatientId = caseById[record.caseId]?.patientId
            visitPatientId == patientId || casePatientId == patientId
        }
    }

    fun sessionCount(record: ToothRecordEntity): Int {
        return runCatching {
            ProcedureDetails.parse(record.detailsJson, record.procedureType).sessions.size
        }.getOrDefault(1).coerceAtLeast(1)
    }

    fun sessionNumberForRecord(record: ToothRecordEntity, currentVisitId: String?): Int {
        val details = runCatching {
            ProcedureDetails.parse(record.detailsJson, record.procedureType)
        }.getOrNull() ?: return 1

        val sortedSessions = details.sessions.sortedBy { it.date }
        if (!currentVisitId.isNullOrBlank()) {
            val matchedIdx = sortedSessions.indexOfFirst { it.visitId == currentVisitId }
            if (matchedIdx >= 0) {
                return matchedIdx + 1
            }
        }
        return sortedSessions.size + 1
    }

    fun formatSessionLine(
        record: ToothRecordEntity,
        currentVisitId: String?,
        procName: String,
        appointmentStrings: AppointmentStrings
    ): String {
        val sessionNum = sessionNumberForRecord(record, currentVisitId)
        val sessText = String.format(Locale.getDefault(), appointmentStrings.session_format, sessionNum)
        val toothStr = if (record.toothNumber > 0) "#${record.toothNumber}" else appointmentStrings.tooth_general
        return "$sessText · $procName $toothStr"
    }

    fun openProcedures(
        patientRecords: List<ToothRecordEntity>
    ): List<ToothRecordEntity> {
        return patientRecords.filter {
            !it.isDeleted &&
            !it.isClosed &&
            (it.status == RecordStatus.PROPOSED || it.status == RecordStatus.ACTIVE)
        }
    }

    fun patientSessionLines(
        patientRecords: List<ToothRecordEntity>,
        currentVisitId: String?,
        appointmentStrings: AppointmentStrings,
        procNameResolver: (com.aoclinic.domain.ProcedureType) -> String,
        maxLines: Int = 3
    ): List<String> {
        val openProcs = openProcedures(patientRecords)
        if (openProcs.isEmpty()) return emptyList()

        val lines = mutableListOf<String>()
        val displayProcs = openProcs.take(maxLines)
        for (proc in displayProcs) {
            val procName = procNameResolver(proc.procedureType)
            lines.add(formatSessionLine(proc, currentVisitId, procName, appointmentStrings))
        }
        if (openProcs.size > maxLines) {
            val remaining = openProcs.size - maxLines
            val moreText = String.format(Locale.getDefault(), appointmentStrings.board_overlap_more, remaining)
            lines.add("+$moreText")
        }
        return lines
    }

    fun durationToSave(storedDurationMinutes: Int, selectedDurationMinutes: Int?, touched: Boolean): Int {
        return if (touched && selectedDurationMinutes != null) selectedDurationMinutes else storedDurationMinutes
    }

    fun openVisits(visits: Collection<VisitEntity>): List<VisitEntity> {
        return visits.filter { !it.isClosed && !it.isDeleted && it.status != EncounterStatus.COMPLETED && it.status != EncounterStatus.UNKNOWN }
            .sortedBy { it.visitDate }
    }

    fun visitOpenedLabel(visitDate: Long, todayStart: Long, locale: Locale): String {
        val isToday = visitDate >= todayStart && visitDate < todayStart + 86_400_000L
        val pattern = if (isToday) "HH:mm" else "d MMM HH:mm"
        val sdf = SimpleDateFormat(pattern, locale)
        return sdf.format(Date(visitDate))
    }

    fun dayStateText(state: BookingDayState, strings: AppointmentStrings): String? {
        return when (state) {
            BookingDayState.OVER -> strings.booking_day_over
            BookingDayState.FULL -> strings.booking_day_full
            BookingDayState.OPEN -> null
        }
    }

    fun openDurationText(
        openedAt: Long,
        now: Long,
        homeStrings: com.aoclinic.ui.theme.ReceptionHomeStrings
    ): String {
        return openDurationText(
            openedAt, now,
            homeStrings.open_age_less_than_hour,
            homeStrings.open_age_hour_1,
            homeStrings.open_age_hour_2,
            homeStrings.open_age_hours_few,
            homeStrings.open_age_hours_many,
            homeStrings.open_age_day_1,
            homeStrings.open_age_day_2,
            homeStrings.open_age_days_few,
            homeStrings.open_age_days_many,
            homeStrings.open_age_hour_1_min_1,
            homeStrings.open_age_hour_1_mins,
            homeStrings.open_age_hour_2_min_1,
            homeStrings.open_age_hour_2_mins,
            homeStrings.open_age_hours_few_min_1,
            homeStrings.open_age_hours_few_mins,
            homeStrings.open_age_hours_many_min_1,
            homeStrings.open_age_hours_many_mins,
            homeStrings.open_age_day1_min_1,
            homeStrings.open_age_day2_min_1,
            homeStrings.open_age_days_few_min_1,
            homeStrings.open_age_days_many_min_1,
            homeStrings.open_age_day1_hour_1,
            homeStrings.open_age_day1_hour_2,
            homeStrings.open_age_day1_hours_few,
            homeStrings.open_age_day1_hours_many,
            homeStrings.open_age_day2_hour_1,
            homeStrings.open_age_day2_hour_2,
            homeStrings.open_age_day2_hours_few,
            homeStrings.open_age_day2_hours_many,
            homeStrings.open_age_days_few_hour_1,
            homeStrings.open_age_days_few_hour_2,
            homeStrings.open_age_days_few_hours_few,
            homeStrings.open_age_days_few_hours_many,
            homeStrings.open_age_days_many_hour_1,
            homeStrings.open_age_days_many_hour_2,
            homeStrings.open_age_days_many_hours_few,
            homeStrings.open_age_days_many_hours_many
        )
    }

    fun openDurationText(
        openedAt: Long,
        now: Long,
        lessThanHour: String,
        hour1: String,
        hour2: String,
        hoursFew: String,
        hoursMany: String,
        day1: String,
        day2: String,
        daysFew: String,
        daysMany: String,
        hour1Min1: String,
        hour1Mins: String,
        hour2Min1: String,
        hour2Mins: String,
        hoursFewMin1: String,
        hoursFewMins: String,
        hoursManyMin1: String,
        hoursManyMins: String,
        day1Min1: String,
        day2Min1: String,
        daysFewMin1: String,
        daysManyMin1: String,
        day1Hour1: String,
        day1Hour2: String,
        day1HoursFew: String,
        day1HoursMany: String,
        day2Hour1: String,
        day2Hour2: String,
        day2HoursFew: String,
        day2HoursMany: String,
        daysFewHour1: String,
        daysFewHour2: String,
        daysFewHoursFew: String,
        daysFewHoursMany: String,
        daysManyHour1: String,
        daysManyHour2: String,
        daysManyHoursFew: String,
        daysManyHoursMany: String
    ): String {
        val diffMs = (now - openedAt).coerceAtLeast(0L)
        val diffMins = diffMs / 60_000L
        val hours = diffMins / 60
        val mins = diffMins % 60
        val days = hours / 24
        val remHours = hours % 24

        return when {
            hours < 1 -> lessThanHour
            days < 1 -> {
                when {
                    mins == 0L -> {
                        when (hours) {
                            1L -> if (hour1.contains("%")) String.format(Locale.getDefault(), hour1, hours) else hour1
                            2L -> if (hour2.contains("%")) String.format(Locale.getDefault(), hour2, hours) else hour2
                            in 3L..10L -> String.format(Locale.getDefault(), hoursFew, hours)
                            else -> String.format(Locale.getDefault(), hoursMany, hours)
                        }
                    }
                    mins == 1L -> {
                        when (hours) {
                            1L -> hour1Min1
                            2L -> hour2Min1
                            in 3L..10L -> String.format(Locale.getDefault(), hoursFewMin1, hours)
                            else -> String.format(Locale.getDefault(), hoursManyMin1, hours)
                        }
                    }
                    else -> {
                        when (hours) {
                            1L -> String.format(Locale.getDefault(), hour1Mins, hours, mins)
                            2L -> String.format(Locale.getDefault(), hour2Mins, hours, mins)
                            in 3L..10L -> String.format(Locale.getDefault(), hoursFewMins, hours, mins)
                            else -> String.format(Locale.getDefault(), hoursManyMins, hours, mins)
                        }
                    }
                }
            }
            else -> {
                when {
                    mins == 1L -> {
                        when (days) {
                            1L -> day1Min1
                            2L -> day2Min1
                            in 3L..10L -> String.format(Locale.getDefault(), daysFewMin1, days)
                            else -> String.format(Locale.getDefault(), daysManyMin1, days)
                        }
                    }
                    remHours == 0L -> {
                        when (days) {
                            1L -> if (day1.contains("%")) String.format(Locale.getDefault(), day1, days) else day1
                            2L -> if (day2.contains("%")) String.format(Locale.getDefault(), day2, days) else day2
                            in 3L..10L -> String.format(Locale.getDefault(), daysFew, days)
                            else -> String.format(Locale.getDefault(), daysMany, days)
                        }
                    }
                    else -> {
                        when (remHours) {
                            1L -> when (days) {
                                1L -> day1Hour1
                                2L -> day2Hour1
                                in 3L..10L -> String.format(Locale.getDefault(), daysFewHour1, days)
                                else -> String.format(Locale.getDefault(), daysManyHour1, days)
                            }
                            2L -> when (days) {
                                1L -> day1Hour2
                                2L -> day2Hour2
                                in 3L..10L -> String.format(Locale.getDefault(), daysFewHour2, days)
                                else -> String.format(Locale.getDefault(), daysManyHour2, days)
                            }
                            in 3L..10L -> when (days) {
                                1L -> String.format(Locale.getDefault(), day1HoursFew, days, remHours)
                                2L -> String.format(Locale.getDefault(), day2HoursFew, days, remHours)
                                in 3L..10L -> String.format(Locale.getDefault(), daysFewHoursFew, days, remHours)
                                else -> String.format(Locale.getDefault(), daysManyHoursFew, days, remHours)
                            }
                            else -> when (days) {
                                1L -> String.format(Locale.getDefault(), day1HoursMany, days, remHours)
                                2L -> String.format(Locale.getDefault(), day2HoursMany, days, remHours)
                                in 3L..10L -> String.format(Locale.getDefault(), daysFewHoursMany, days, remHours)
                                else -> String.format(Locale.getDefault(), daysManyHoursMany, days, remHours)
                            }
                        }
                    }
                }
            }
        }
    }
}
