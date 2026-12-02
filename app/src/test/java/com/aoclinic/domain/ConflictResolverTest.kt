package com.aoclinic.domain

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.AppointmentRepositoryImpl
import com.aoclinic.system.*
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class ConflictResolverTest {

    private lateinit var db: AppDatabase
    private lateinit var appointmentRepo: AppointmentRepositoryImpl
    private lateinit var resolver: ConflictResolver
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .allowMainThreadQueries()
            .build()

        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "doc-1",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        appointmentRepo = AppointmentRepositoryImpl(
            db = db,
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            syncManagerLazy = dagger.Lazy { syncManager }
        )

        val patientRepo = com.aoclinic.data.repo.PatientRepository(
            db = db,
            patientDao = db.patientDao(),
            medicalReportDao = db.medicalReportDao(),
            medicalHistoryDao = mockk(relaxed = true),
            mediaDao = db.mediaDao(),
            visitDao = db.visitDao(),
            appointmentDao = db.appointmentDao(),
            labDao = db.labOrderDao(),
            syncManagerLazy = dagger.Lazy { syncManager },
            sessionManager = sessionManager,
            clock = SystemClockProvider(),
            mediaRepoLazy = dagger.Lazy { mockk(relaxed = true) },
            clinicalRepoLazy = dagger.Lazy { mockk(relaxed = true) },
            accessPolicy = mockk(relaxed = true) { every { can(any(), any()) } returns true }
        )

        resolver = ConflictResolver(db, appointmentRepo, patientRepo)
    }

    @After
    fun tearDown() = runBlocking {
        db.close()
        unmockkAll()
    }

    @Test
    fun testKeepLocalSavesLocalCopyHigherVersionAndMarksResolved() = runBlocking {
        val localAppt = AppointmentEntity(id = "APT_1", clinicId = "clinic-A", version = 2L, notes = "local note")
        val remoteAppt = localAppt.copy(notes = "remote note", version = 2L)

        db.appointmentDao().upsert(localAppt)

        val conflict = SyncConflictEntity(
            id = "CONF_1",
            clinicId = "clinic-A",
            collection = "appointments",
            docId = "APT_1",
            localJson = json.encodeToString(localAppt),
            remoteJson = json.encodeToString(remoteAppt),
            localVersion = 2L,
            remoteVersion = 2L,
            localUpdatedAt = 1000L,
            remoteUpdatedAt = 1100L
        )
        db.syncConflictDao().insert(conflict)

        resolver.resolve("CONF_1", ResolutionChoice.LOCAL)

        val saved = db.appointmentDao().getByIdOnce("clinic-A", "APT_1")
        assertNotNull(saved)
        assertTrue(saved!!.version > 2L)
        assertEquals("local note", saved.notes)

        val resolvedConflict = db.syncConflictDao().getById("CONF_1")
        assertNotNull(resolvedConflict)
        assertNotNull(resolvedConflict!!.resolvedAt)
        assertTrue(resolvedConflict.resolution!!.contains("LOCAL"))
    }

    @Test
    fun testKeepRemoteSavesRemoteCopyHigherVersionAndMarksResolved() = runBlocking {
        val localAppt = AppointmentEntity(id = "APT_2", clinicId = "clinic-A", version = 2L, notes = "local note")
        val remoteAppt = localAppt.copy(notes = "remote note", version = 2L)

        db.appointmentDao().upsert(localAppt)

        val conflict = SyncConflictEntity(
            id = "CONF_2",
            clinicId = "clinic-A",
            collection = "appointments",
            docId = "APT_2",
            localJson = json.encodeToString(localAppt),
            remoteJson = json.encodeToString(remoteAppt),
            localVersion = 2L,
            remoteVersion = 2L,
            localUpdatedAt = 1000L,
            remoteUpdatedAt = 1100L
        )
        db.syncConflictDao().insert(conflict)

        resolver.resolve("CONF_2", ResolutionChoice.REMOTE)

        val saved = db.appointmentDao().getByIdOnce("clinic-A", "APT_2")
        assertNotNull(saved)
        assertTrue(saved!!.version > 2L)
        assertEquals("remote note", saved.notes)

        val resolvedConflict = db.syncConflictDao().getById("CONF_2")
        assertNotNull(resolvedConflict)
        assertNotNull(resolvedConflict!!.resolvedAt)
        assertTrue(resolvedConflict.resolution!!.contains("REMOTE"))
    }

    @Test
    fun testResolvingTwiceChangesNothingSecondTime() = runBlocking {
        val localAppt = AppointmentEntity(id = "APT_3", clinicId = "clinic-A", version = 2L, notes = "local note")
        val remoteAppt = localAppt.copy(notes = "remote note", version = 2L)

        db.appointmentDao().upsert(localAppt)

        val conflict = SyncConflictEntity(
            id = "CONF_3",
            clinicId = "clinic-A",
            collection = "appointments",
            docId = "APT_3",
            localJson = json.encodeToString(localAppt),
            remoteJson = json.encodeToString(remoteAppt),
            localVersion = 2L,
            remoteVersion = 2L,
            localUpdatedAt = 1000L,
            remoteUpdatedAt = 1100L
        )
        db.syncConflictDao().insert(conflict)

        resolver.resolve("CONF_3", ResolutionChoice.LOCAL)
        val saved1 = db.appointmentDao().getByIdOnce("clinic-A", "APT_3")
        val v1 = saved1!!.version
        val resolved1 = db.syncConflictDao().getById("CONF_3")!!.resolvedAt

        // Resolve second time
        resolver.resolve("CONF_3", ResolutionChoice.LOCAL)
        val saved2 = db.appointmentDao().getByIdOnce("clinic-A", "APT_3")
        val v2 = saved2!!.version
        val resolved2 = db.syncConflictDao().getById("CONF_3")!!.resolvedAt

        assertEquals(v1, v2)
        assertEquals(resolved1, resolved2)
    }

    @Test
    fun testUnresolvedFlowExcludesResolvedRow() = runBlocking {
        val localAppt = AppointmentEntity(id = "APT_4", clinicId = "clinic-A", version = 2L, notes = "local note")
        val remoteAppt = localAppt.copy(notes = "remote note", version = 2L)

        val conflict = SyncConflictEntity(
            id = "CONF_4",
            clinicId = "clinic-A",
            collection = "appointments",
            docId = "APT_4",
            localJson = json.encodeToString(localAppt),
            remoteJson = json.encodeToString(remoteAppt),
            localVersion = 2L,
            remoteVersion = 2L,
            localUpdatedAt = 1000L,
            remoteUpdatedAt = 1100L
        )
        db.syncConflictDao().insert(conflict)

        val unresolvedBefore = resolver.unresolved("clinic-A").first()
        assertEquals(1, unresolvedBefore.size)

        resolver.resolve("CONF_4", ResolutionChoice.LOCAL)

        val unresolvedAfter = resolver.unresolved("clinic-A").first()
        assertEquals(0, unresolvedAfter.size)
    }

    @Test
    fun testConflictFromAnotherClinicIsNotListed() = runBlocking {
        val localAppt = AppointmentEntity(id = "APT_5", clinicId = "clinic-B", version = 2L, notes = "local note")
        val remoteAppt = localAppt.copy(notes = "remote note", version = 2L)

        val conflict = SyncConflictEntity(
            id = "CONF_5",
            clinicId = "clinic-B",
            collection = "appointments",
            docId = "APT_5",
            localJson = json.encodeToString(localAppt),
            remoteJson = json.encodeToString(remoteAppt),
            localVersion = 2L,
            remoteVersion = 2L,
            localUpdatedAt = 1000L,
            remoteUpdatedAt = 1100L
        )
        db.syncConflictDao().insert(conflict)

        val unresolvedClinicA = resolver.unresolved("clinic-A").first()
        assertEquals(0, unresolvedClinicA.size)

        val unresolvedClinicB = resolver.unresolved("clinic-B").first()
        assertEquals(1, unresolvedClinicB.size)
    }

    @Test
    fun testPatientConflictResolutionKeepLocal() = runBlocking {
        val localPatient = PatientEntity(id = "PAT_1", clinicId = "clinic-A", version = 2L, name = "Local Patient")
        val remotePatient = localPatient.copy(name = "Remote Patient", version = 2L)

        db.patientDao().upsert(localPatient)

        val conflict = SyncConflictEntity(
            id = "CONF_PAT_1",
            clinicId = "clinic-A",
            collection = "patients",
            docId = "PAT_1",
            localJson = json.encodeToString(localPatient),
            remoteJson = json.encodeToString(remotePatient),
            localVersion = 2L,
            remoteVersion = 2L,
            localUpdatedAt = 1000L,
            remoteUpdatedAt = 1100L
        )
        db.syncConflictDao().insert(conflict)

        resolver.resolve("CONF_PAT_1", ResolutionChoice.LOCAL)

        val saved = db.patientDao().getAnyByIdOnce("clinic-A", "PAT_1")
        assertNotNull(saved)
        assertEquals("Local Patient", saved!!.name)
        assertEquals(3L, saved.version)

        val outbox = db.pendingPushDao().getPendingPush("patients", "PAT_1")
        assertNotNull(outbox)
        assertFalse(outbox!!.isDelete)
    }
}
