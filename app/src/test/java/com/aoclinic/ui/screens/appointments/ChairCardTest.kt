package com.aoclinic.ui.screens.appointments

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.ui.theme.ArabicStrings
import com.aoclinic.ui.theme.LocalStrings
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class ChairCardTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun testChairSectionRendersNoStartButton() {
        val now = System.currentTimeMillis()
        val appt = AppointmentEntity(
            id = "APPT_CHAIR_1",
            clinicId = "c1",
            patientId = "p1",
            patientName = "Test Patient",
            date = now,
            durationMinutes = 30,
            contactStatus = "SEATED",
            seatedAt = now - 10 * 60_000L
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalStrings provides ArabicStrings
            ) {
                MaterialTheme {
                    ChairCard(
                        appt = appt,
                        patients = listOf(PatientEntity(id = "p1", clinicId = "c1", name = "Test Patient")),
                        toothRecords = emptyList(),
                        visitById = emptyMap(),
                        caseById = emptyMap(),
                        appointmentStrings = ArabicStrings.appointmentGroup,
                        strings = ArabicStrings,
                        now = now,
                        onClick = {}
                    )
                }
            }
        }

        // ChairCard has no start_now button
        composeTestRule.onNodeWithText(ArabicStrings.appointmentGroup.start_now).assertDoesNotExist()
    }

    @Test
    fun testWaitingRoomRowItemRendersStartButtonAndCallsMarkSeated() {
        var startClicked = false
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalStrings provides ArabicStrings
            ) {
                MaterialTheme {
                    WaitingRoomRowItem(
                        name = "Waiting Patient",
                        subtitle = "10:00",
                        waitNumber = "15",
                        waitUnit = "د",
                        edgeColor = androidx.compose.ui.graphics.Color.Red,
                        appointmentStrings = ArabicStrings.appointmentGroup,
                        onStart = { startClicked = true },
                        onClick = {}
                    )
                }
            }
        }

        val startBtn = composeTestRule.onNodeWithText(ArabicStrings.appointmentGroup.start_now)
        startBtn.assertIsDisplayed()
        startBtn.performClick()
        assertTrue(startClicked)
    }

    @Test
    fun testCounterUnderOneMinuteWritesNowWithoutUnitAndWithoutOf() {
        val now = System.currentTimeMillis()
        val appt = AppointmentEntity(
            id = "APPT_NOW",
            clinicId = "c1",
            patientId = "p1",
            patientName = "Recent Patient",
            date = now,
            durationMinutes = 30,
            contactStatus = "SEATED",
            seatedAt = now - 30_000L
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalStrings provides ArabicStrings
            ) {
                MaterialTheme {
                    ChairCard(
                        appt = appt,
                        patients = listOf(PatientEntity(id = "p1", clinicId = "c1", name = "Recent Patient")),
                        toothRecords = emptyList(),
                        visitById = emptyMap(),
                        caseById = emptyMap(),
                        appointmentStrings = ArabicStrings.appointmentGroup,
                        strings = ArabicStrings,
                        now = now,
                        onClick = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithText(ArabicStrings.appointmentGroup.now_label).assertIsDisplayed()
        composeTestRule.onNodeWithText("من 30").assertDoesNotExist()
    }

    @Test
    fun testTwelveOfThirtyWritesTwelveMinOfThirtyAndRemainingEighteen() {
        val now = System.currentTimeMillis()
        val seatedTime = now - 12 * 60_000L
        val appt = AppointmentEntity(
            id = "APPT_12_30",
            clinicId = "c1",
            patientId = "p1",
            patientName = "Active Patient",
            date = seatedTime,
            durationMinutes = 30,
            contactStatus = "SEATED",
            seatedAt = seatedTime
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalStrings provides ArabicStrings
            ) {
                MaterialTheme {
                    ChairCard(
                        appt = appt,
                        patients = listOf(PatientEntity(id = "p1", clinicId = "c1", name = "Active Patient")),
                        toothRecords = emptyList(),
                        visitById = emptyMap(),
                        caseById = emptyMap(),
                        appointmentStrings = ArabicStrings.appointmentGroup,
                        strings = ArabicStrings,
                        now = now,
                        onClick = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("12").assertIsDisplayed()
        composeTestRule.onNodeWithText("من 30").assertIsDisplayed()
        composeTestRule.onNodeWithText("باقي 18 د").assertIsDisplayed()
    }

    @Test
    fun testFortyTwoOfThirtyWritesOverdueTwelve() {
        val now = System.currentTimeMillis()
        val seatedTime = now - 42 * 60_000L
        val appt = AppointmentEntity(
            id = "APPT_42_30",
            clinicId = "c1",
            patientId = "p1",
            patientName = "Late Patient",
            date = seatedTime,
            durationMinutes = 30,
            contactStatus = "SEATED",
            seatedAt = seatedTime
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalStrings provides ArabicStrings
            ) {
                MaterialTheme {
                    ChairCard(
                        appt = appt,
                        patients = listOf(PatientEntity(id = "p1", clinicId = "c1", name = "Late Patient")),
                        toothRecords = emptyList(),
                        visitById = emptyMap(),
                        caseById = emptyMap(),
                        appointmentStrings = ArabicStrings.appointmentGroup,
                        strings = ArabicStrings,
                        now = now,
                        onClick = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("42").assertIsDisplayed()
        composeTestRule.onNodeWithText("تأخر 12 د").assertIsDisplayed()
    }

    @Test
    fun testZeroBookedDurationHidesTargetProgressAndRemaining() {
        val now = System.currentTimeMillis()
        val seatedTime = now - 15 * 60_000L
        val appt = AppointmentEntity(
            id = "APPT_ZERO_DUR",
            clinicId = "c1",
            patientId = "p1",
            patientName = "No Dur Patient",
            date = seatedTime,
            durationMinutes = 0,
            contactStatus = "SEATED",
            seatedAt = seatedTime
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalStrings provides ArabicStrings
            ) {
                MaterialTheme {
                    ChairCard(
                        appt = appt,
                        patients = listOf(PatientEntity(id = "p1", clinicId = "c1", name = "No Dur Patient")),
                        toothRecords = emptyList(),
                        visitById = emptyMap(),
                        caseById = emptyMap(),
                        appointmentStrings = ArabicStrings.appointmentGroup,
                        strings = ArabicStrings,
                        now = now,
                        onClick = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("15").assertIsDisplayed()
        composeTestRule.onNodeWithText("من 0").assertDoesNotExist()
        composeTestRule.onNodeWithText("باقي", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("تأخر", substring = true).assertDoesNotExist()
    }

    @Test
    fun testNullSeatedAtHidesCounterProgressBarAndZeroMinutes() {
        val now = System.currentTimeMillis()
        val appt = AppointmentEntity(
            id = "APPT_NULL_SEATED",
            clinicId = "c1",
            patientId = "p1",
            patientName = "Cloud Patient",
            date = now,
            durationMinutes = 30,
            contactStatus = "SEATED",
            seatedAt = null
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalStrings provides ArabicStrings
            ) {
                MaterialTheme {
                    ChairCard(
                        appt = appt,
                        patients = listOf(PatientEntity(id = "p1", clinicId = "c1", name = "Cloud Patient")),
                        toothRecords = emptyList(),
                        visitById = emptyMap(),
                        caseById = emptyMap(),
                        appointmentStrings = ArabicStrings.appointmentGroup,
                        strings = ArabicStrings,
                        now = now,
                        onClick = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("0 د").assertDoesNotExist()
        composeTestRule.onNodeWithText("0").assertDoesNotExist()
        composeTestRule.onNodeWithText("من 30").assertDoesNotExist()
        composeTestRule.onNodeWithText("باقي", substring = true).assertDoesNotExist()
    }

    @Test
    fun testClickingChairCardTriggersOnClickWithCorrectAppt() {
        var clickedAppt: AppointmentEntity? = null
        val now = System.currentTimeMillis()
        val appt = AppointmentEntity(
            id = "APPT_CLICK_1",
            clinicId = "c1",
            patientId = "p1",
            patientName = "Click Patient",
            date = now,
            durationMinutes = 30,
            contactStatus = "SEATED",
            seatedAt = now - 5 * 60_000L
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalStrings provides ArabicStrings
            ) {
                MaterialTheme {
                    ChairCard(
                        appt = appt,
                        patients = listOf(PatientEntity(id = "p1", clinicId = "c1", name = "Click Patient")),
                        toothRecords = emptyList(),
                        visitById = emptyMap(),
                        caseById = emptyMap(),
                        appointmentStrings = ArabicStrings.appointmentGroup,
                        strings = ArabicStrings,
                        now = now,
                        onClick = { clickedAppt = appt }
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("Click Patient").performClick()
        assertNotNull(clickedAppt)
        assertEquals("APPT_CLICK_1", clickedAppt!!.id)
    }
}
