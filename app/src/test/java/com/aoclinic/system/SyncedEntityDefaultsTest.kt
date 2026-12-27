package com.aoclinic.system

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import com.aoclinic.ui.screens.appointments.AppointmentsBoardLogic
import com.google.firebase.firestore.DocumentSnapshot
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class SyncedEntityDefaultsTest {

    private lateinit var db: AppDatabase
    private val sessionManager = mockk<SessionManager>(relaxed = true)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .allowMainThreadQueries()
            .build()

        val session = ClinicSession(
            uid = "DOC_1",
            activeClinicId = "clinic-A",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )
        val sessionState = MutableStateFlow(session)
        every { sessionManager.session } returns (sessionState as kotlinx.coroutines.flow.StateFlow<ClinicSession>)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testAllTenSyncedEntitiesHaveNoArgConstructors() {
        val classes = listOf(
            CanonicalClinicalProcedureEntity::class.java,
            CanonicalClinicalFindingEntity::class.java,
            CanonicalToothStateEntity::class.java,
            CanalEntity::class.java,
            ClinicalFactEntity::class.java,
            ClinicalProcedureEntity::class.java,
            DiagnosisProcedureLinkEntity::class.java,
            ToothDiagnosisEntity::class.java,
            TreatmentSessionEntity::class.java,
            ClinicDiagnosisCatalogEntity::class.java
        )

        for (clazz in classes) {
            val constructor = clazz.getDeclaredConstructor()
            assertNotNull("Class ${clazz.simpleName} must have a no-arg constructor", constructor)
            val instance = constructor.newInstance()
            assertNotNull("Instance of ${clazz.simpleName} must not be null", instance)
        }
    }

    @Test
    fun testNoFormScaffoldContainsLazyList() {
        val uiDir = File("app/src/main/java/com/aoclinic/ui")
        val kotlinFiles = uiDir.walkTopDown().filter { it.extension == "kt" }.toList()

        for (file in kotlinFiles) {
            val content = file.readText()
            if (content.contains("FormScaffold(")) {
                val hasLazyColumn = content.contains("LazyColumn")
                val hasLazyRow = content.contains("LazyRow")
                assertFalse(
                    "File ${file.name} calls FormScaffold and contains LazyColumn/LazyRow. FormScaffold handles scrolling.",
                    hasLazyColumn || hasLazyRow
                )
            }
        }
    }

    @Test
    fun testOpenDurationTextNoZeroTailAndSingularDualForms() {
        val now = 1000000000000L
        val lessThanHourStr = "أقل من ساعة"
        val hoursMinsFmt = "%1\$d ساعة و %2\$d دقيقة"
        val daysHoursFmt = "%1\$d يوم و %2\$d ساعة"

        // 30 mins
        val t30m = now - 30 * 60_000L
        val res30m = AppointmentsBoardLogic.openDurationText(t30m, now, lessThanHourStr, hoursMinsFmt, daysHoursFmt)
        assertEquals("أقل من ساعة", res30m)

        // Exactly 60 mins -> 1 hour (no zero tail, singular "ساعة واحدة")
        val t60m = now - 60 * 60_000L
        val res60m = AppointmentsBoardLogic.openDurationText(t60m, now, lessThanHourStr, hoursMinsFmt, daysHoursFmt)
        assertEquals("ساعة واحدة", res60m)

        // Exactly 120 mins -> 2 hours (dual "ساعتان")
        val t120m = now - 120 * 60_000L
        val res120m = AppointmentsBoardLogic.openDurationText(t120m, now, lessThanHourStr, hoursMinsFmt, daysHoursFmt)
        assertEquals("ساعتان", res120m)

        // 3 hours 0 mins -> "3 ساعات"
        val t180m = now - 180 * 60_000L
        val res180m = AppointmentsBoardLogic.openDurationText(t180m, now, lessThanHourStr, hoursMinsFmt, daysHoursFmt)
        assertEquals("3 ساعات", res180m)

        // 3 hours 15 mins -> "3 ساعة و 15 دقيقة"
        val t3h15m = now - (3 * 3600_000L + 15 * 60_000L)
        val res3h15m = AppointmentsBoardLogic.openDurationText(t3h15m, now, lessThanHourStr, hoursMinsFmt, daysHoursFmt)
        assertEquals("3 ساعة و 15 دقيقة", res3h15m)

        // Exactly 1440 mins -> 1 day (no zero tail, singular "يوم واحد")
        val t1440m = now - 1440 * 60_000L
        val res1440m = AppointmentsBoardLogic.openDurationText(t1440m, now, lessThanHourStr, hoursMinsFmt, daysHoursFmt)
        assertEquals("يوم واحد", res1440m)

        // Exactly 2880 mins -> 2 days (dual "يومان")
        val t2880m = now - 2880 * 60_000L
        val res2880m = AppointmentsBoardLogic.openDurationText(t2880m, now, lessThanHourStr, hoursMinsFmt, daysHoursFmt)
        assertEquals("يومان", res2880m)
    }

    @Test
    fun testRemoteDocumentWithBlankKeysIsSkipped() = runBlocking {
        val syncManagerInst = SyncManager(
            ApplicationProvider.getApplicationContext(),
            mockk(relaxed = true), sessionManager, mockk(relaxed = true),
            db, mockk(relaxed = true), db.pendingPushDao(),
            mockk(relaxed = true), mockk(relaxed = true), { mockk(relaxed = true) },
            mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true),
            mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true)
        )

        // Remote document with blank patientId
        val docBlankPatient = mockk<DocumentSnapshot>(relaxed = true)
        val invalidProc = CanonicalClinicalProcedureEntity(id = "PROC_BLANK", clinicId = "clinic-A", patientId = "")
        every { docBlankPatient.toObject(any<Class<CanonicalClinicalProcedureEntity>>()) } returns invalidProc
        every { docBlankPatient.id } returns "PROC_BLANK"

        syncManagerInst.applyRemoteCanonicalClinicalProcedures(docBlankPatient, "PROC_BLANK", "clinic-A")

        val fetched = db.canonicalProcedureDao().getProcedureByIdOnce("clinic-A", "PROC_BLANK")
        assertNull("Document with blank patientId must be skipped", fetched)

        // Remote document with blank id
        val docBlankId = mockk<DocumentSnapshot>(relaxed = true)
        val invalidProcId = CanonicalClinicalProcedureEntity(id = "", clinicId = "clinic-A", patientId = "PAT_1")
        every { docBlankId.toObject(any<Class<CanonicalClinicalProcedureEntity>>()) } returns invalidProcId
        every { docBlankId.id } returns ""

        syncManagerInst.applyRemoteCanonicalClinicalProcedures(docBlankId, "", "clinic-A")
        val fetchedState = db.canonicalProcedureDao().getProcedureByIdOnce("clinic-A", "")
        assertNull("Document with blank id must be skipped", fetchedState)
    }
}
