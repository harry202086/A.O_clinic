package com.aoclinic.ui.screens.appointments

import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.db.TreatmentCaseEntity
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.domain.AppointmentSchedule
import com.aoclinic.domain.EncounterStatus
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import com.aoclinic.ui.screens.appointments.AppointmentsBoardLogic.BookingDayState
import com.aoclinic.ui.theme.ArabicStrings
import com.aoclinic.ui.theme.EnglishStrings
import com.aoclinic.ui.theme.v2.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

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
    fun testWindowForAndTopDp() {
        val emptyWindow = AppointmentsBoardLogic.windowFor(emptyList())
        assertEquals(480, emptyWindow.startMinute)
        assertEquals(1200, emptyWindow.endMinute)
        assertEquals(24, emptyWindow.slotCount)

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStart = cal.timeInMillis

        val cal1000 = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
        }
        val appt1000 = AppointmentEntity(id = "1", patientId = "p1", date = cal1000.timeInMillis, durationMinutes = 30, contactStatus = "PENDING")
        val window1000 = AppointmentsBoardLogic.windowFor(listOf(appt1000))
        assertEquals(480, window1000.startMinute)
        assertEquals(1200, window1000.endMinute)
        val top1000 = AppointmentsBoardLogic.topDp(cal1000.timeInMillis, dayStart, window1000)
        assertEquals(208f, top1000, 0.001f)

        val cal1930 = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 19)
            set(Calendar.MINUTE, 30)
        }
        val appt1930 = AppointmentEntity(id = "2", patientId = "p2", date = cal1930.timeInMillis, durationMinutes = 45, contactStatus = "PENDING")
        val window1930 = AppointmentsBoardLogic.windowFor(listOf(appt1930))
        assertEquals(1230, window1930.endMinute)
        assertEquals(25, window1930.slotCount)
        val top1930 = AppointmentsBoardLogic.topDp(cal1930.timeInMillis, dayStart, window1930)
        assertEquals(1196f, top1930, 0.001f)

        val cal0915 = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 15)
        }
        val top0915 = AppointmentsBoardLogic.topDp(cal0915.timeInMillis, dayStart, window1000)
        assertEquals(130f, top0915, 0.001f)
    }

    @Test
    fun testFreeSlotIndexes() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val cal1300 = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 13)
            set(Calendar.MINUTE, 0)
        }
        val apptTaken = AppointmentEntity(id = "1", patientId = "p1", date = cal1300.timeInMillis, durationMinutes = 60, contactStatus = "PENDING")

        val cal1500 = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 15)
            set(Calendar.MINUTE, 0)
        }
        val apptNoShow = AppointmentEntity(id = "2", patientId = "p2", date = cal1500.timeInMillis, durationMinutes = 30, contactStatus = "NO_SHOW")

        val dayApps = listOf(apptTaken, apptNoShow)
        val window = AppointmentsBoardLogic.windowFor(dayApps)
        val free = AppointmentsBoardLogic.freeSlotIndexes(dayApps, window)

        val idx1230 = (12 * 60 + 30 - window.startMinute) / 30
        assertTrue(free.contains(idx1230))
        val idx1300 = (13 * 60 - window.startMinute) / 30
        assertFalse(free.contains(idx1300))
        val idx1330 = (13 * 60 + 30 - window.startMinute) / 30
        assertFalse(free.contains(idx1330))
        val idx1400 = (14 * 60 - window.startMinute) / 30
        assertTrue(free.contains(idx1400))
        val idx1500 = (15 * 60 - window.startMinute) / 30
        assertTrue(free.contains(idx1500))
    }

    @Test
    fun testBackToBackOverlaps() {
        val cal = Calendar.getInstance().apply { set(12, 0); set(Calendar.MILLISECOND, 0); set(Calendar.SECOND, 0); set(Calendar.MINUTE, 0); set(Calendar.HOUR_OF_DAY, 0) }
        val dayStart = cal.timeInMillis
        val t1100 = dayStart + 11 * 60 * 60_000L
        val t1200 = dayStart + 12 * 60 * 60_000L
        val t1300 = dayStart + 13 * 60 * 60_000L

        assertFalse(AppointmentSchedule.overlaps(t1100, t1200, t1200, t1300))
        assertFalse(AppointmentSchedule.overlaps(t1200, t1300, t1100, t1200))

        val t1201 = t1200 + 60_000L
        assertTrue(AppointmentSchedule.overlaps(t1100, t1201, t1200, t1300))
        assertTrue(AppointmentSchedule.overlaps(t1200, t1300, t1100, t1201))
    }

    @Test
    fun testFreeSlotIndexesBackToBack() {
        val cal = Calendar.getInstance().apply { set(12, 0); set(Calendar.MILLISECOND, 0); set(Calendar.SECOND, 0); set(Calendar.MINUTE, 0); set(Calendar.HOUR_OF_DAY, 0) }
        val dayStart = cal.timeInMillis
        val t1100 = dayStart + 11 * 60 * 60_000L
        val t1200 = dayStart + 12 * 60 * 60_000L

        val appt1 = AppointmentEntity(id = "1", patientId = "p1", date = t1100, durationMinutes = 30, contactStatus = "PENDING")
        val appt2 = AppointmentEntity(id = "2", patientId = "p2", date = t1200, durationMinutes = 60, contactStatus = "PENDING")

        val window = AppointmentsBoardLogic.windowFor(listOf(appt1, appt2))
        val free = AppointmentsBoardLogic.freeSlotIndexes(listOf(appt1, appt2), window)

        val idx1130 = (11 * 60 + 30 - window.startMinute) / 30
        val idx1200 = (12 * 60 - window.startMinute) / 30
        val idx1230 = (12 * 60 + 30 - window.startMinute) / 30
        val idx1300 = (13 * 60 - window.startMinute) / 30

        assertTrue(free.contains(idx1130))
        assertTrue(free.contains(idx1300))
        assertFalse(free.contains(idx1200))
        assertFalse(free.contains(idx1230))
    }

    @Test
    fun testBookableIndexesTodayVsNotToday() {
        val cal = Calendar.getInstance().apply { set(12, 0); set(Calendar.MILLISECOND, 0); set(Calendar.SECOND, 0); set(Calendar.MINUTE, 0); set(Calendar.HOUR_OF_DAY, 0) }
        val dayStart = cal.timeInMillis
        val window = DayWindow(480, 1200)
        val freeIndexes = listOf(6, 7)

        val t1120 = dayStart + (11 * 60 + 20) * 60_000L

        val bookableToday = AppointmentsBoardLogic.bookableIndexes(freeIndexes, dayStart, window, t1120, true)
        assertEquals(1, bookableToday.size)
        assertEquals(7, bookableToday[0])

        val bookableOther = AppointmentsBoardLogic.bookableIndexes(freeIndexes, dayStart, window, t1120, false)
        assertEquals(2, bookableOther.size)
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

        val plan1 = AppointmentsBoardLogic.planItems(records, emptyList(), now)
        assertEquals(1, plan1.size)
        assertEquals("rec1", plan1[0].id)

        val apptTomorrow = AppointmentEntity(id = "a1", patientId = "p1", procedureId = "rec1", date = tomorrow, contactStatus = "PENDING")
        val plan2 = AppointmentsBoardLogic.planItems(records, listOf(apptTomorrow), now)
        assertTrue(plan2.isEmpty())

        val apptNoShow = apptTomorrow.copy(contactStatus = "NO_SHOW")
        val plan3 = AppointmentsBoardLogic.planItems(records, listOf(apptNoShow), now)
        assertEquals(1, plan3.size)
        assertEquals("rec1", plan3[0].id)

        val plan4 = AppointmentsBoardLogic.planItems(listOf(completedRecord), emptyList(), now)
        assertTrue(plan4.isEmpty())
    }

    @Test
    fun testPlanItemPatient() {
        val placeholder = "No name"
        val visitMap = mapOf("V1" to VisitEntity(id = "V1", patientId = "P1", patientName = "Mona"))
        val patients = listOf(PatientEntity(id = "P1", name = "Mona Live"))
        val record1 = ToothRecordEntity(id = "R1", clinicId = "c1", visitId = "V1")

        val (pid1, name1) = AppointmentsBoardLogic.planItemPatient(record1, visitMap, emptyMap(), patients, emptyList(), placeholder)
        assertEquals("P1", pid1)
        assertEquals("Mona", name1)

        val recordCase = ToothRecordEntity(id = "R2", clinicId = "c1", caseId = "C1")
        val caseMap = mapOf("C1" to TreatmentCaseEntity(id = "C1", patientId = "P1"))
        val (pidCase, nameCase) = AppointmentsBoardLogic.planItemPatient(recordCase, emptyMap(), caseMap, patients, emptyList(), placeholder)
        assertEquals("P1", pidCase)
        assertEquals("Mona Live", nameCase)

        val recordAppt = ToothRecordEntity(id = "R3", clinicId = "c1")
        val appts = listOf(AppointmentEntity(id = "a1", patientId = "P2", patientName = "Omar", procedureId = "R3"))
        val (pidAppt, nameAppt) = AppointmentsBoardLogic.planItemPatient(recordAppt, emptyMap(), emptyMap(), patients, appts, placeholder)
        assertEquals("P2", pidAppt)
        assertEquals("Omar", nameAppt)

        val recordNone = ToothRecordEntity(id = "R4", clinicId = "c1")
        val (pidEmpty, nameEmpty) = AppointmentsBoardLogic.planItemPatient(recordNone, emptyMap(), emptyMap(), emptyList(), emptyList(), placeholder)
        assertEquals("", pidEmpty)
        assertEquals(placeholder, nameEmpty)

        val (pidPopulated, namePopulated) = AppointmentsBoardLogic.planItemPatient(recordNone, mapOf("V4" to VisitEntity(id = "V4", patientId = "P4", patientName = "Sami")), emptyMap(), emptyList(), listOf(AppointmentEntity(id = "a4", patientId = "P4", patientName = "Sami", procedureId = "R4")), placeholder)
        assertEquals("P4", pidPopulated)
        assertEquals("Sami", namePopulated)
    }

    @Test
    fun testHasPainAndClinicalLine() {
        val recordPain = ToothRecordEntity(
            id = "R1",
            clinicId = "c1",
            toothNumber = 36,
            symptomsJson = """{"painLevel":3}""",
            detailsJson = """{"painLevel":0}"""
        )

        assertTrue(AppointmentsBoardLogic.hasPain(recordPain))

        val recordDetailsPain = ToothRecordEntity(
            id = "R_det",
            clinicId = "c1",
            symptomsJson = "{}",
            detailsJson = """{"painLevel":5}"""
        )
        assertFalse(AppointmentsBoardLogic.hasPain(recordDetailsPain))

        val bl1 = AppointmentsBoardLogic.blockLine(listOf("حشو", "", null, "#36"))
        assertEquals("حشو · #36", bl1)
        val bl2 = AppointmentsBoardLogic.blockLine(listOf(null, " "))
        assertEquals("", bl2)
    }

    @Test
    fun testDurationToSave() {
        assertEquals(45, AppointmentsBoardLogic.durationToSave(45, null, false))
        assertEquals(45, AppointmentsBoardLogic.durationToSave(45, null, true))
        assertEquals(60, AppointmentsBoardLogic.durationToSave(45, 60, true))
        assertEquals(45, AppointmentsBoardLogic.durationToSave(45, 60, false))
    }

    @Test
    fun testAppointmentStringsFor() {
        val enResult = AppointmentsBoardLogic.appointmentStringsFor(AppLanguage.EN, "ar")
        assertEquals(EnglishStrings.appointmentGroup.error_status_failed, enResult.error_status_failed)

        val arResult = AppointmentsBoardLogic.appointmentStringsFor(AppLanguage.AR, "en")
        assertEquals(ArabicStrings.appointmentGroup.error_status_failed, arResult.error_status_failed)

        val sysAr = AppointmentsBoardLogic.appointmentStringsFor(AppLanguage.SYSTEM, "ar-EG")
        assertEquals(ArabicStrings.appointmentGroup.error_status_failed, sysAr.error_status_failed)

        val sysEn = AppointmentsBoardLogic.appointmentStringsFor(AppLanguage.SYSTEM, "en-GB")
        assertEquals(EnglishStrings.appointmentGroup.error_status_failed, sysEn.error_status_failed)
    }

    @Test
    fun testFloorToMinute() {
        val cal = Calendar.getInstance().apply {
            set(2023, Calendar.JANUARY, 1, 11, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val base = cal.timeInMillis
        val withSecs = base + 37_000L
        assertEquals(base, AppointmentSchedule.floorToMinute(withSecs))
        assertEquals(base, AppointmentSchedule.floorToMinute(base))
    }

    @Test
    fun testBookableIndexes() {
        val cal = Calendar.getInstance().apply { set(12, 0); set(Calendar.MILLISECOND, 0); set(Calendar.SECOND, 0); set(Calendar.MINUTE, 0); set(Calendar.HOUR_OF_DAY, 0) }
        val dayStart = cal.timeInMillis
        val window = DayWindow(480, 1200)
        val freeIndexes = listOf(10, 23)

        val t1902 = dayStart + (19 * 60 + 2) * 60_000L
        val bookableToday = AppointmentsBoardLogic.bookableIndexes(freeIndexes, dayStart, window, t1902, true)
        assertEquals(1, bookableToday.size)
        assertEquals(23, bookableToday[0])

        val bookableOther = AppointmentsBoardLogic.bookableIndexes(freeIndexes, dayStart, window, t1902, false)
        assertEquals(2, bookableOther.size)
    }

    @Test
    fun testWaitingOrderArrivalSorting() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val t1200 = cal.timeInMillis
        val t1400 = t1200 + 2 * 3600_000L
        val t1840 = t1200 + 6 * 3600_000L + 40 * 60_000L
        val t1850 = t1200 + 6 * 3600_000L + 50 * 60_000L
        val now = t1850 + 10 * 60_000L

        val appt1 = AppointmentEntity(id = "1", patientId = "p1", date = t1200, arrivedAt = t1850, contactStatus = "ARRIVED")
        val appt2 = AppointmentEntity(id = "2", patientId = "p2", date = t1400, arrivedAt = t1840, contactStatus = "ARRIVED")
        val walkin = AppointmentEntity(id = "3", patientId = "p3", date = now, arrivedAt = now, contactStatus = "ARRIVED")

        val list = listOf(appt1, appt2, walkin)
        val ordered = AppointmentsBoardLogic.waitingOrder(list)

        assertEquals(3, ordered.size)
        assertEquals("2", ordered[0].id)
        assertEquals("1", ordered[1].id)
        assertEquals("3", ordered[2].id)
    }

    @Test
    fun testWaitingOrderFallbacksAndExclusions() {
        val now = 1000000L
        val apptArrived = AppointmentEntity(id = "1", patientId = "p1", date = now, arrivedAt = now, contactStatus = "ARRIVED")
        val apptSeatedFallback = AppointmentEntity(id = "2", patientId = "p2", date = now, arrivedAt = null, seatedAt = now + 100L, contactStatus = "ARRIVED")
        val apptUpdatedFallback = AppointmentEntity(id = "3", patientId = "p3", date = now, arrivedAt = null, seatedAt = null, updatedAt = now + 200L, contactStatus = "ARRIVED")
        
        val apptCompleted = AppointmentEntity(id = "4", patientId = "p4", date = now, arrivedAt = now, contactStatus = "COMPLETED")
        val apptCancelled = AppointmentEntity(id = "5", patientId = "p5", date = now, arrivedAt = now, contactStatus = "CANCELLED")
        val apptNoShow = AppointmentEntity(id = "6", patientId = "p6", date = now, arrivedAt = now, contactStatus = "NO_SHOW")

        val list = listOf(apptCompleted, apptUpdatedFallback, apptCancelled, apptSeatedFallback, apptNoShow, apptArrived)
        val ordered = AppointmentsBoardLogic.waitingOrder(list)

        assertEquals(3, ordered.size)
        assertEquals("1", ordered[0].id)
        assertEquals("2", ordered[1].id)
        assertEquals("3", ordered[2].id)
    }

    @Test
    fun testDayStarts() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStart = cal.timeInMillis
        val defaultList = AppointmentsBoardLogic.dayStarts(todayStart)
        assertEquals(10, defaultList.size)
        assertEquals(todayStart, defaultList[0])
        for (i in 1 until defaultList.size) {
            val stepCal = Calendar.getInstance().apply { timeInMillis = defaultList[i] }
            assertEquals(0, stepCal.get(Calendar.HOUR_OF_DAY))
            assertEquals(0, stepCal.get(Calendar.MINUTE))
        }

        val customList = AppointmentsBoardLogic.dayStarts(todayStart, 5)
        assertEquals(5, customList.size)
        assertEquals(todayStart, customList[0])
    }

    @Test
    fun testDayStartsDstCairo() {
        val originalTz = TimeZone.getDefault()
        try {
            val tz = TimeZone.getTimeZone("Africa/Cairo")
            TimeZone.setDefault(tz)
            val cal = Calendar.getInstance(tz).apply {
                set(2026, Calendar.APRIL, 20, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val todayStart = cal.timeInMillis
            val starts = AppointmentsBoardLogic.dayStarts(todayStart, 10)
            assertEquals(10, starts.size)
            assertEquals(todayStart, starts[0])

            var hasNon24HourGap = false
            for (i in 0 until starts.size) {
                val stepCal = Calendar.getInstance(tz).apply {
                    timeInMillis = starts[i]
                }
                val h = stepCal.get(Calendar.HOUR_OF_DAY)
                assertTrue(h == 0 || h == 1)
                assertEquals(0, stepCal.get(Calendar.MINUTE))
                assertEquals(0, stepCal.get(Calendar.SECOND))
                assertEquals(0, stepCal.get(Calendar.MILLISECOND))

                if (i > 0) {
                    val diffHours = (starts[i] - starts[i - 1]) / (3600 * 1000L)
                    if (diffHours != 24L) {
                        hasNon24HourGap = true
                    }
                }
            }
            assertTrue(hasNon24HourGap)
        } finally {
            TimeZone.setDefault(originalTz)
        }
    }

    @Test
    fun testOpenVisitsFilteringAndSorting() {
        val now = System.currentTimeMillis()
        val v1 = VisitEntity(id = "1", patientId = "p1", clinicId = "c1", visitDate = now - 2000, isClosed = false, isDeleted = false, status = EncounterStatus.OPEN)
        val v2 = VisitEntity(id = "2", patientId = "p2", clinicId = "c1", visitDate = now - 1000, isClosed = false, isDeleted = false, status = EncounterStatus.OPEN)
        val vClosed = VisitEntity(id = "3", patientId = "p3", clinicId = "c1", visitDate = now - 3000, isClosed = true, isDeleted = false, status = EncounterStatus.OPEN)
        val vDeleted = VisitEntity(id = "4", patientId = "p4", clinicId = "c1", visitDate = now - 4000, isClosed = false, isDeleted = true, status = EncounterStatus.OPEN)
        val vCompleted = VisitEntity(id = "5", patientId = "p5", clinicId = "c1", visitDate = now - 5000, isClosed = false, isDeleted = false, status = EncounterStatus.COMPLETED)
        val vUnknown = VisitEntity(id = "6", patientId = "p6", clinicId = "c1", visitDate = now - 6000, isClosed = false, isDeleted = false, status = EncounterStatus.UNKNOWN)

        val list = listOf(v2, vClosed, v1, vDeleted, vCompleted, vUnknown)
        val open = AppointmentsBoardLogic.openVisits(list)
        assertEquals(2, open.size)
        assertEquals("1", open[0].id) // oldest first
        assertEquals("2", open[1].id)
    }

    @Test
    fun testVisitOpenedLabel() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 14)
            set(Calendar.MINUTE, 30)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStart = AppointmentsBoardLogic.dayStartOf(cal.timeInMillis)
        val todayTime = cal.timeInMillis + 60_000L
        val yesterdayTime = todayStart - 3600_000L

        val locale = Locale.ENGLISH
        val labelToday = AppointmentsBoardLogic.visitOpenedLabel(todayTime, todayStart, locale)
        assertEquals("14:31", labelToday)

        val labelYesterday = AppointmentsBoardLogic.visitOpenedLabel(yesterdayTime, todayStart, locale)
        assertTrue(labelYesterday.contains("23:00"))
    }

    @Test
    fun testDayStateFullAndDayStateText() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, 1)
        }
        val futureDayStart = cal.timeInMillis
        val todayStart = AppointmentsBoardLogic.dayStartOf(System.currentTimeMillis())
        val now = System.currentTimeMillis()

        val window = DayWindow(AppointmentsBoardLogic.BASE_START_MINUTE, AppointmentsBoardLogic.BASE_END_MINUTE)
        val apps = mutableListOf<AppointmentEntity>()
        for (i in 0 until window.slotCount) {
            val slotStart = AppointmentsBoardLogic.slotStartMillis(futureDayStart, i, window)
            apps.add(
                AppointmentEntity(
                    id = "app_$i",
                    clinicId = "c1",
                    patientId = "p_$i",
                    date = slotStart,
                    durationMinutes = 30,
                    contactStatus = "PENDING"
                )
            )
        }

        val state = AppointmentsBoardLogic.dayState(apps, futureDayStart, todayStart, now)
        assertEquals(BookingDayState.FULL, state)

        val enStrings = EnglishStrings.appointmentGroup
        val arStrings = ArabicStrings.appointmentGroup

        assertEquals(enStrings.booking_day_full, AppointmentsBoardLogic.dayStateText(BookingDayState.FULL, enStrings))
        assertEquals(arStrings.booking_day_full, AppointmentsBoardLogic.dayStateText(BookingDayState.FULL, arStrings))

        assertEquals(enStrings.booking_day_over, AppointmentsBoardLogic.dayStateText(BookingDayState.OVER, enStrings))
        assertNull(AppointmentsBoardLogic.dayStateText(BookingDayState.OPEN, enStrings))
    }

    @Test
    fun testOpenDurationTextNoZeroTailAndSingularDualForms() {
        val now = 1000000000000L
        val mockStrings = com.aoclinic.ui.theme.ReceptionHomeStrings(
            waiting_count_label = "", expected_count_label = "", chair_count_label = "", done_count_label = "",
            collected_today = "", debtors_total = "", heading_waiting = "", heading_next_up = "", heading_needs_booking = "",
            action_payment = "", action_arrived = "", action_book = "", empty_waiting = "", empty_next_up = "", empty_needs_booking = "",
            sheet_title = "", sheet_total_charged = "", sheet_total_paid = "", sheet_debt = "", sheet_amount = "",
            source_cash = "", source_visa = "", sheet_note = "", sheet_confirm = "", open_visits_strip = "", open_visits_title = "",
            visit_opened_at_format = "", close_visit_action = "", close_visit_confirm = "", close_visit_failed = "",
            open_age_less_than_hour = "LESS",
            open_age_hour_1 = "HOURS:1",
            open_age_hour_2 = "HOURS:2",
            open_age_hours_few = "HOURS:%d",
            open_age_hours_many = "HOURS:%d",
            open_age_day_1 = "DAYS:1",
            open_age_day_2 = "DAYS:2",
            open_age_days_few = "DAYS:%d",
            open_age_days_many = "DAYS:%d",
            open_age_hour_1_min_1 = "HOURS:1:1",
            open_age_hour_1_mins = "HOURS:%d:%d",
            open_age_hour_2_min_1 = "HOURS:2:1",
            open_age_hour_2_mins = "HOURS:%d:%d",
            open_age_hours_few_min_1 = "HOURS:%d:1",
            open_age_hours_few_mins = "HOURS:%d:%d",
            open_age_hours_many_min_1 = "HOURS:%d:1",
            open_age_hours_many_mins = "HOURS:%d:%d",
            open_age_day1_min_1 = "DAYS:1:1",
            open_age_day2_min_1 = "DAYS:2:1",
            open_age_days_few_min_1 = "DAYS:%d:1",
            open_age_days_many_min_1 = "DAYS:%d:1",
            open_age_day1_hour_1 = "DAYS:1:1",
            open_age_day1_hour_2 = "DAYS:1:2",
            open_age_day1_hours_few = "DAYS:1:%d",
            open_age_day1_hours_many = "DAYS:1:%d",
            open_age_day2_hour_1 = "DAYS:2:1",
            open_age_day2_hour_2 = "DAYS:2:2",
            open_age_day2_hours_few = "DAYS:2:%d",
            open_age_day2_hours_many = "DAYS:2:%d",
            open_age_days_few_hour_1 = "DAYS:%d:1",
            open_age_days_few_hour_2 = "DAYS:%d:2",
            open_age_days_few_hours_few = "DAYS:%d:%d",
            open_age_days_few_hours_many = "DAYS:%d:%d",
            open_age_days_many_hour_1 = "DAYS:%d:1",
            open_age_days_many_hour_2 = "DAYS:%d:2",
            open_age_days_many_hours_few = "DAYS:%d:%d",
            open_age_days_many_hours_many = "DAYS:%d:%d"
        )

        // 30 minutes
        val t30m = now - 30 * 60_000L
        assertEquals("LESS", AppointmentsBoardLogic.openDurationText(t30m, now, mockStrings))

        // 59 minutes
        val t59m = now - 59 * 60_000L
        assertEquals("LESS", AppointmentsBoardLogic.openDurationText(t59m, now, mockStrings))

        // 60 minutes (exact hour -> 1 hour, zero tail)
        val t60m = now - 60 * 60_000L
        assertEquals("HOURS:1", AppointmentsBoardLogic.openDurationText(t60m, now, mockStrings))

        // 61 minutes (1 hour 1 min)
        val t61m = now - 61 * 60_000L
        assertEquals("HOURS:1:1", AppointmentsBoardLogic.openDurationText(t61m, now, mockStrings))

        // 90 minutes (1 hour 30 mins)
        val t90m = now - 90 * 60_000L
        assertEquals("HOURS:1:30", AppointmentsBoardLogic.openDurationText(t90m, now, mockStrings))

        // 1439 minutes (23 hours 59 mins)
        val t1439m = now - 1439 * 60_000L
        assertEquals("HOURS:23:59", AppointmentsBoardLogic.openDurationText(t1439m, now, mockStrings))

        // 1440 minutes (exact day -> 1 day, zero tail)
        val t1440m = now - 1440 * 60_000L
        assertEquals("DAYS:1", AppointmentsBoardLogic.openDurationText(t1440m, now, mockStrings))

        // 1500 minutes (1 day 1 hour)
        val t1500m = now - 1500 * 60_000L
        assertEquals("DAYS:1:1", AppointmentsBoardLogic.openDurationText(t1500m, now, mockStrings))
    }

    @Test
    fun testEnglishOpenAgeMinutesWithoutThrowing() {
        val now = 1000000000000L
        val enGroup = EnglishStrings.receptionHomeGroup
        assertEquals("1 hour 1 minute ago", AppointmentsBoardLogic.openDurationText(now - 61 * 60_000L, now, enGroup))
        assertEquals("1 hour 30 minutes ago", AppointmentsBoardLogic.openDurationText(now - 90 * 60_000L, now, enGroup))
        assertEquals("1 hour 59 minutes ago", AppointmentsBoardLogic.openDurationText(now - 119 * 60_000L, now, enGroup))
        assertEquals("2 hours 1 minute ago", AppointmentsBoardLogic.openDurationText(now - 121 * 60_000L, now, enGroup))
        assertEquals("2 hours 59 minutes ago", AppointmentsBoardLogic.openDurationText(now - 179 * 60_000L, now, enGroup))
    }

    @Test
    fun testArabicOpenAgeMinutesWithoutThrowing() {
        val now = 1000000000000L
        val arGroup = ArabicStrings.receptionHomeGroup
        assertEquals("منذ ساعة ودقيقة", AppointmentsBoardLogic.openDurationText(now - 61 * 60_000L, now, arGroup))
        assertEquals("منذ ساعة و30 دقيقة", AppointmentsBoardLogic.openDurationText(now - 90 * 60_000L, now, arGroup))
        assertEquals("منذ ساعة و59 دقيقة", AppointmentsBoardLogic.openDurationText(now - 119 * 60_000L, now, arGroup))
        assertEquals("منذ ساعتين ودقيقة", AppointmentsBoardLogic.openDurationText(now - 121 * 60_000L, now, arGroup))
        assertEquals("منذ ساعتين و59 دقيقة", AppointmentsBoardLogic.openDurationText(now - 179 * 60_000L, now, arGroup))
    }

    @Test
    fun testOpenDurationTextArabicFormsThroughStringsAr() {
        val now = 1000000000000L
        val arGroup = ArabicStrings.receptionHomeGroup

        // < 1 hour
        assertEquals("أقل من ساعة", AppointmentsBoardLogic.openDurationText(now - 30 * 60_000L, now, arGroup))
        
        // Assert whole string at 60, 120, 195, 690, 1440 and 1500 minutes matching E2 exactly
        assertEquals("منذ ساعة", AppointmentsBoardLogic.openDurationText(now - 60 * 60_000L, now, arGroup))
        assertEquals("منذ ساعتين", AppointmentsBoardLogic.openDurationText(now - 120 * 60_000L, now, arGroup))
        assertEquals("منذ 3 ساعات و15 دقيقة", AppointmentsBoardLogic.openDurationText(now - (3 * 3600_000L + 15 * 60_000L), now, arGroup))
        assertEquals("منذ 11 ساعة و30 دقيقة", AppointmentsBoardLogic.openDurationText(now - (11 * 3600_000L + 30 * 60_000L), now, arGroup))
        assertEquals("منذ يوم", AppointmentsBoardLogic.openDurationText(now - 1440 * 60_000L, now, arGroup))
        assertEquals("منذ يوم وساعة", AppointmentsBoardLogic.openDurationText(now - 1500 * 60_000L, now, arGroup))
    }

    @Test
    fun testDayAppointmentsOrderedByDateAndIncludesArrivedWalkin() {
        val cal = Calendar.getInstance().apply { set(12, 0); set(Calendar.MILLISECOND, 0); set(Calendar.SECOND, 0); set(Calendar.MINUTE, 0); set(Calendar.HOUR_OF_DAY, 0) }
        val dayStart = cal.timeInMillis

        val appt1 = AppointmentEntity(id = "1", patientId = "p1", date = dayStart + 10 * 3600_000L, contactStatus = "PENDING")
        val appt2 = AppointmentEntity(id = "2", patientId = "p2", date = dayStart + 9 * 3600_000L, contactStatus = "BOOKED")
        val walkinArrived = AppointmentEntity(id = "3", patientId = "p3", date = dayStart + 9 * 3600_000L + 15 * 60_000L, contactStatus = "ARRIVED", nextStep = "Walk-in")
        val walkinSeated = AppointmentEntity(id = "4", patientId = "p4", date = dayStart + 11 * 3600_000L, contactStatus = "SEATED", nextStep = "Walk-in")

        val dayApps = AppointmentsBoardLogic.dayAppointments(listOf(appt1, appt2, walkinArrived, walkinSeated), dayStart)

        // Includes arrived walk-in
        assertEquals(4, dayApps.size)
        assertTrue(dayApps.any { it.id == "3" })

        // Ordered by date ascending (9:00, 9:15, 10:00, 11:00)
        assertEquals("2", dayApps[0].id)
        assertEquals("3", dayApps[1].id)
        assertEquals("1", dayApps[2].id)
        assertEquals("4", dayApps[3].id)
    }

    @Test
    fun testWaitingThresholds() {
        assertEquals(0, AppointmentsBoardLogic.waitingThresholdLevel(0))
        assertEquals(0, AppointmentsBoardLogic.waitingThresholdLevel(19))
        assertEquals(1, AppointmentsBoardLogic.waitingThresholdLevel(20))
        assertEquals(1, AppointmentsBoardLogic.waitingThresholdLevel(39))
        assertEquals(2, AppointmentsBoardLogic.waitingThresholdLevel(40))
        assertEquals(2, AppointmentsBoardLogic.waitingThresholdLevel(60))
    }

    @Test
    fun testClusterGeometry() {
        val geomSingle = AppointmentsBoardLogic.clusterGeometry(1)
        assertFalse(geomSingle.hasRail)
        assertEquals(1, geomSingle.lanes)

        val geomTwo = AppointmentsBoardLogic.clusterGeometry(2)
        assertTrue(geomTwo.hasRail)
        assertEquals(2, geomTwo.lanes)
        assertEquals(149f, geomTwo.laneWidth, 0.001f)
        assertFalse(geomTwo.hasTile)

        val geomThree = AppointmentsBoardLogic.clusterGeometry(3)
        assertTrue(geomThree.hasRail)
        assertEquals(2, geomThree.lanes)
        assertEquals(127f, geomThree.laneWidth, 0.001f)
        assertTrue(geomThree.hasTile)
        assertEquals(40f, geomThree.tileWidth, 0.001f)
    }

    @Test
    fun testEffectiveStartSeatedAppointment() {
        val bookedTime = 1000L
        val seatedTime = 2000L
        val apptBooked = AppointmentEntity(id = "1", patientId = "p1", date = bookedTime, seatedAt = null, contactStatus = "PENDING")
        val apptSeated = AppointmentEntity(id = "2", patientId = "p2", date = bookedTime, seatedAt = seatedTime, contactStatus = "SEATED")

        assertEquals(bookedTime, AppointmentsBoardLogic.effectiveStart(apptBooked))
        assertEquals(seatedTime, AppointmentsBoardLogic.effectiveStart(apptSeated))
    }

    @Test
    fun testArabicDayCountTextPlurals() {
        val arGroup = ArabicStrings.appointmentGroup
        assertEquals("0 موعد", AppointmentsBoardLogic.dayCountText(0, arGroup, true))
        assertEquals("1 موعد", AppointmentsBoardLogic.dayCountText(1, arGroup, true))
        assertEquals("2 موعدين", AppointmentsBoardLogic.dayCountText(2, arGroup, true))
        assertEquals("3 مواعيد", AppointmentsBoardLogic.dayCountText(3, arGroup, true))
        assertEquals("11 موعدًا", AppointmentsBoardLogic.dayCountText(11, arGroup, true))
    }

    @Test
    fun testSingularMinuteRemainderOpenAge() {
        val now = 1000000000000L
        val enGroup = EnglishStrings.receptionHomeGroup
        val arGroup = ArabicStrings.receptionHomeGroup

        // 61 minutes (1 hour 1 minute)
        assertEquals("1 hour 1 minute ago", AppointmentsBoardLogic.openDurationText(now - 61 * 60_000L, now, enGroup))
        assertEquals("منذ ساعة ودقيقة", AppointmentsBoardLogic.openDurationText(now - 61 * 60_000L, now, arGroup))

        // 121 minutes (2 hours 1 minute)
        assertEquals("2 hours 1 minute ago", AppointmentsBoardLogic.openDurationText(now - 121 * 60_000L, now, enGroup))
        assertEquals("منذ ساعتين ودقيقة", AppointmentsBoardLogic.openDurationText(now - 121 * 60_000L, now, arGroup))

        // 181 minutes (3 hours 1 minute)
        assertEquals("3 hours 1 minute ago", AppointmentsBoardLogic.openDurationText(now - 181 * 60_000L, now, enGroup))
        assertEquals("منذ 3 ساعات ودقيقة", AppointmentsBoardLogic.openDurationText(now - 181 * 60_000L, now, arGroup))
    }

    @Test
    fun testDayPlusHoursArabicPluralSelection() {
        val now = 1000000000000L
        val arGroup = ArabicStrings.receptionHomeGroup

        // 24 hours 1 min (1 day 1 min)
        assertEquals("منذ يوم ودقيقة", AppointmentsBoardLogic.openDurationText(now - (24 * 3600_000L + 60_000L), now, arGroup))

        // 26 hours (1 day 2 hours) -> منذ يوم وساعتين
        assertEquals("منذ يوم وساعتين", AppointmentsBoardLogic.openDurationText(now - (26 * 3600_000L), now, arGroup))

        // 35 hours (1 day 11 hours) -> منذ يوم و11 ساعة
        assertEquals("منذ يوم و11 ساعة", AppointmentsBoardLogic.openDurationText(now - (35 * 3600_000L), now, arGroup))

        // 59 hours (2 days 11 hours) -> منذ يومين و11 ساعة
        assertEquals("منذ يومين و11 ساعة", AppointmentsBoardLogic.openDurationText(now - (59 * 3600_000L), now, arGroup))

        // 72 hours (3 days 0 hours) -> منذ 3 أيام
        assertEquals("منذ 3 أيام", AppointmentsBoardLogic.openDurationText(now - 72 * 3600_000L, now, arGroup))
    }

    @Test
    fun testClusterAppointmentsOverlaps() {
        val cal = Calendar.getInstance().apply { set(12, 0); set(Calendar.MILLISECOND, 0); set(Calendar.SECOND, 0); set(Calendar.MINUTE, 0); set(Calendar.HOUR_OF_DAY, 0) }
        val dayStart = cal.timeInMillis

        val apptA = AppointmentEntity(id = "A", date = dayStart + 10 * 3600_000L, durationMinutes = 60)
        val apptB = AppointmentEntity(id = "B", date = dayStart + 10 * 3600_000L + 30 * 60_000L, durationMinutes = 60) // overlaps with A
        val apptC = AppointmentEntity(id = "C", date = dayStart + 13 * 3600_000L, durationMinutes = 30) // no overlap

        val clusters = AppointmentsBoardLogic.clusterAppointments(listOf(apptA, apptB, apptC))
        assertEquals(2, clusters.size)
        assertEquals(2, clusters[0].size) // cluster containing A and B
        assertEquals("A", clusters[0][0].id) // earlier start on left
        assertEquals("B", clusters[0][1].id)
        assertEquals(1, clusters[1].size) // cluster containing C
        assertEquals("C", clusters[1][0].id)
    }

    @Test
    fun testSessionLinesAndRules() {
        val apptStrings = EnglishStrings.appointmentGroup
        val procResolver: (ProcedureType) -> String = { type -> type.name }

        // 1. An appointment with no procedure shows no session line.
        val emptyLines = AppointmentsBoardLogic.patientSessionLines(emptyList(), null, apptStrings, procResolver)
        assertTrue(emptyLines.isEmpty())

        // 2. An appointment linked to a procedure with two recorded sessions shows Session 3.
        val recordTwoSessions = ToothRecordEntity(
            id = "r1",
            clinicId = "c1",
            procedureType = ProcedureType.RCT,
            toothNumber = 36,
            status = RecordStatus.ACTIVE,
            detailsJson = """{"sessions":[{"date":1000,"visitId":"v1"},{"date":2000,"visitId":"v2"}]}"""
        )
        val lineTwoSessions = AppointmentsBoardLogic.formatSessionLine(recordTwoSessions, null, "RCT", apptStrings)
        assertTrue(lineTwoSessions.startsWith("Session 3"))
        assertTrue(lineTwoSessions.contains("#36"))

        // 3. A linked procedure with no recorded sessions shows Session 1 and names the procedure.
        val recordZeroSessions = ToothRecordEntity(
            id = "r2",
            clinicId = "c1",
            procedureType = ProcedureType.FILLING,
            toothNumber = 46,
            status = RecordStatus.PROPOSED,
            detailsJson = """{"sessions":[]}"""
        )
        val lineZeroSessions = AppointmentsBoardLogic.formatSessionLine(recordZeroSessions, null, "Filling", apptStrings)
        assertTrue(lineZeroSessions.startsWith("Session 1"))
        assertTrue(lineZeroSessions.contains("Filling"))
        assertTrue(lineZeroSessions.contains("#46"))

        // 4. An appointment whose visit matches a recorded session shows that session's real position.
        val lineMatched = AppointmentsBoardLogic.formatSessionLine(recordTwoSessions, "v1", "RCT", apptStrings)
        assertTrue(lineMatched.startsWith("Session 1"))

        // 5. A general procedure shows the general badge instead of a tooth number.
        val recordGeneral = ToothRecordEntity(
            id = "r3",
            clinicId = "c1",
            procedureType = ProcedureType.FILLING,
            toothNumber = 0,
            status = RecordStatus.PROPOSED,
            detailsJson = """{"sessions":[]}"""
        )
        val lineGeneral = AppointmentsBoardLogic.formatSessionLine(recordGeneral, null, "Filling", apptStrings)
        assertTrue(lineGeneral.contains(apptStrings.tooth_general))

        // 6. A patient with two open procedures shows two lines, each with its own next session; closing one removes its line.
        val recordClosed = recordTwoSessions.copy(id = "r_closed", isClosed = true)
        val multiRecords = listOf(recordTwoSessions, recordZeroSessions, recordClosed)
        val multiLines = AppointmentsBoardLogic.patientSessionLines(multiRecords, null, apptStrings, procResolver)
        assertEquals(2, multiLines.size)

        // Closing one (setting recordZeroSessions to isClosed = true) removes its line
        val singleOpenRecords = listOf(recordTwoSessions, recordZeroSessions.copy(isClosed = true))
        val singleLines = AppointmentsBoardLogic.patientSessionLines(singleOpenRecords, null, apptStrings, procResolver)
        assertEquals(1, singleLines.size)
    }

    @Test
    fun testSeatedAppointmentFreesBookedSlotAndOccupiesSeatSlot() {
        val cal = Calendar.getInstance().apply { set(12, 0); set(Calendar.MILLISECOND, 0); set(Calendar.SECOND, 0); set(Calendar.MINUTE, 0); set(Calendar.HOUR_OF_DAY, 0) }
        val dayStart = cal.timeInMillis
        val window = DayWindow(480, 1200) // 8:00 to 20:00

        val bookedStart = dayStart + 10 * 60 * 60_000L // 10:00
        val seatedStart = dayStart + 11 * 60 * 60_000L // 11:00

        val apptSeated = AppointmentEntity(
            id = "seated_1",
            patientId = "p1",
            date = bookedStart,
            seatedAt = seatedStart,
            durationMinutes = 60,
            contactStatus = "SEATED"
        )

        val freeSlots = AppointmentsBoardLogic.freeSlotIndexes(listOf(apptSeated), window)

        val idx1000 = (10 * 60 - window.startMinute) / 30
        val idx1100 = (11 * 60 - window.startMinute) / 30

        // Old booked slot (10:00) is free
        assertTrue(freeSlots.contains(idx1000))
        // Real seated slot (11:00) is occupied (busy)
        assertFalse(freeSlots.contains(idx1100))
    }

    @Test
    fun testNextCaseAndShortcutMenuRules() {
        val now = 1000000L
        val apptArrived = AppointmentEntity(id = "1", patientId = "p1", date = now + 1000L, contactStatus = "ARRIVED")
        val apptPastBooked = AppointmentEntity(id = "2", patientId = "p2", date = now - 5000L, contactStatus = "CONFIRMED")
        val apptFutureBooked1 = AppointmentEntity(id = "3", patientId = "p3", date = now + 2000L, contactStatus = "CONFIRMED")
        val apptFutureBooked2 = AppointmentEntity(id = "4", patientId = "p4", date = now + 5000L, contactStatus = "CONFIRMED")

        val dayApps = listOf(apptArrived, apptPastBooked, apptFutureBooked1, apptFutureBooked2)

        // Next case is earliest BOOKED at or after now, never ARRIVED or past
        val next = AppointmentsBoardLogic.nextCase(dayApps, now)
        assertEquals("3", next?.id)

        // Shortcut menu allowed for BOOKED (CONFIRMED/PENDING) only
        assertTrue(AppointmentsBoardLogic.isShortcutMenuAllowed("CONFIRMED"))
        assertTrue(AppointmentsBoardLogic.isShortcutMenuAllowed("PENDING"))
        assertFalse(AppointmentsBoardLogic.isShortcutMenuAllowed("ARRIVED"))
        assertFalse(AppointmentsBoardLogic.isShortcutMenuAllowed("SEATED"))
        assertFalse(AppointmentsBoardLogic.isShortcutMenuAllowed("COMPLETED"))
        assertFalse(AppointmentsBoardLogic.isShortcutMenuAllowed("CANCELLED"))
    }
}
