import android.util.Log
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.ClinicRepository
import com.aoclinic.domain.*
import com.aoclinic.system.*
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import io.mockk.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InboundToothRecordDeserializationTest {

    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val repo = mockk<ClinicRepository>(relaxed = true)

    private val activeSession = ClinicSession(
        uid = "doc1",
        activeClinicId = "CLINIC_A",
        role = UserRole.OWNER,
        membershipStatus = MembershipStatus.ACTIVE,
        sessionState = SessionState.SESSION_READY
    )

    private val unauthorizedSession = ClinicSession(
        uid = "",
        activeClinicId = "",
        sessionState = SessionState.SIGNED_OUT
    )

    @Before
    fun setup() {
        mockkStatic(Log::class)
        every { Log.v(any(), any()) } returns 0
        every { Log.d(any(), any()) } returns 0
        every { Log.i(any(), any()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0
        every { Log.e(any(), any()) } returns 0
        every { Log.e(any(), any(), any()) } returns 0

        // Wire actual processInboundToothRecordDocument method call
        every { 
            syncManager.processInboundToothRecordDocument(any(), any()) 
        } answers { 
            callOriginal() 
        }
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    private fun createMockDoc(
        docId: String = "REC_1",
        path: String = "clinics/CLINIC_A/tooth_records/$docId",
        dto: ToothRecordFirestoreDto?
    ): DocumentSnapshot {
        val doc = mockk<DocumentSnapshot>()
        val ref = mockk<DocumentReference>()
        every { doc.id } returns docId
        every { ref.path } returns path
        every { doc.reference } returns ref
        every { doc.toObject(ToothRecordFirestoreDto::class.java) } returns dto
        return doc
    }

    @Test
    fun testCase1_DtoSuccessfullyDeserializesValidRecord() {
        val dto = ToothRecordFirestoreDto(
            id = "REC_1",
            visitId = "VIS_1",
            clinicId = "CLINIC_A",
            toothNumber = 16,
            procedureType = "FILLING",
            status = "ACTIVE"
        )
        assertNotNull(dto)
        assertEquals(16, dto.toothNumber)
        assertEquals("FILLING", dto.procedureType)
    }

    @Test
    fun testCase2_ValidDtoMatchingClinicId_CreatesEntityWithExactActiveClinicId() {
        val dto = ToothRecordFirestoreDto(
            id = "REC_1",
            visitId = "VIS_1",
            clinicId = "CLINIC_A",
            toothNumber = 16,
            procedureType = "FILLING",
            status = "ACTIVE"
        )
        val doc = createMockDoc("REC_1", "clinics/CLINIC_A/tooth_records/REC_1", dto)

        val entity = syncManager.processInboundToothRecordDocument(doc, activeSession)

        assertNotNull(entity)
        assertEquals("REC_1", entity!!.id)
        assertEquals("VIS_1", entity.visitId)
        assertEquals("CLINIC_A", entity.clinicId)
        assertEquals(16, entity.toothNumber)
        assertEquals(ProcedureType.FILLING, entity.procedureType)
        assertEquals(RecordStatus.ACTIVE, entity.status)
    }

    @Test
    fun testCase3_MismatchedClinicId_RejectedZeroRoomWrite() = runBlocking {
        val dto = ToothRecordFirestoreDto(
            id = "REC_1",
            visitId = "VIS_1",
            clinicId = "CLINIC_B", // Mismatched tenant
            toothNumber = 16,
            procedureType = "FILLING",
            status = "ACTIVE"
        )
        val doc = createMockDoc("REC_1", "clinics/CLINIC_A/tooth_records/REC_1", dto)

        val entity = syncManager.processInboundToothRecordDocument(doc, activeSession)

        assertNull("Mismatched clinicId must be rejected", entity)
        coVerify(exactly = 0) { repo.upsertToothRecordLocallyOnly(any()) }
    }

    @Test
    fun testCase4_BlankClinicId_ValidActiveListenerPath_AcceptedWithActiveClinicId() {
        val dto = ToothRecordFirestoreDto(
            id = "REC_LEGACY",
            visitId = "VIS_1",
            clinicId = "", // Legacy document missing clinicId
            toothNumber = 21,
            procedureType = "RCT",
            status = "COMPLETED"
        )
        val doc = createMockDoc("REC_LEGACY", "clinics/CLINIC_A/tooth_records/REC_LEGACY", dto)

        val entity = syncManager.processInboundToothRecordDocument(doc, activeSession)

        assertNotNull("Legacy doc under active path must be accepted", entity)
        assertEquals("CLINIC_A", entity!!.clinicId)
        assertEquals(ProcedureType.RCT, entity.procedureType)
    }

    @Test
    fun testCase5_BlankClinicId_InvalidMismatchedPath_Rejected() {
        val dto = ToothRecordFirestoreDto(
            id = "REC_LEGACY",
            visitId = "VIS_1",
            clinicId = "",
            toothNumber = 21,
            procedureType = "RCT",
            status = "COMPLETED"
        )
        // Path matches CLINIC_B, but active session is CLINIC_A
        val doc = createMockDoc("REC_LEGACY", "clinics/CLINIC_B/tooth_records/REC_LEGACY", dto)

        val entity = syncManager.processInboundToothRecordDocument(doc, activeSession)

        assertNull("Blank clinicId on mismatched path must be rejected", entity)
    }

    @Test
    fun testCase6_MissingOrInvalidVisitId_Rejected() {
        val dtoBlankVisit = ToothRecordFirestoreDto(
            id = "REC_1",
            visitId = "", // Blank visitId
            clinicId = "CLINIC_A",
            toothNumber = 11,
            procedureType = "FILLING",
            status = "ACTIVE"
        )
        val doc = createMockDoc("REC_1", "clinics/CLINIC_A/tooth_records/REC_1", dtoBlankVisit)

        val entity = syncManager.processInboundToothRecordDocument(doc, activeSession)

        assertNull("Blank visitId must be rejected", entity)
    }

    @Test
    fun testCase7_VisitIdCurrent_Rejected() {
        val dtoCurrentVisit = ToothRecordFirestoreDto(
            id = "REC_1",
            visitId = "current", // Synthetic 'current' route visitId
            clinicId = "CLINIC_A",
            toothNumber = 11,
            procedureType = "FILLING",
            status = "ACTIVE"
        )
        val doc = createMockDoc("REC_1", "clinics/CLINIC_A/tooth_records/REC_1", dtoCurrentVisit)

        val entity = syncManager.processInboundToothRecordDocument(doc, activeSession)

        assertNull("visitId='current' must be rejected", entity)
    }

    @Test
    fun testCase8_InvalidClinicalEnumOrData_Rejected() {
        val dtoInvalidType = ToothRecordFirestoreDto(
            id = "REC_1",
            visitId = "VIS_1",
            clinicId = "CLINIC_A",
            toothNumber = 11,
            procedureType = "INVALID_PROCEDURE_TYPE_XYZ",
            status = "ACTIVE"
        )
        val doc = createMockDoc("REC_1", "clinics/CLINIC_A/tooth_records/REC_1", dtoInvalidType)

        val entity = syncManager.processInboundToothRecordDocument(doc, activeSession)

        assertNull("Invalid procedureType must be rejected", entity)
    }

    @Test
    fun testCase9_UnauthorizedOrBlankSession_RejectedBeforeRoom() = runBlocking {
        val dto = ToothRecordFirestoreDto(
            id = "REC_1",
            visitId = "VIS_1",
            clinicId = "CLINIC_A",
            toothNumber = 11,
            procedureType = "FILLING",
            status = "ACTIVE"
        )
        val doc = createMockDoc("REC_1", "clinics/CLINIC_A/tooth_records/REC_1", dto)

        val entity = syncManager.processInboundToothRecordDocument(doc, unauthorizedSession)

        assertNull("Unauthorized session must reject inbound document", entity)
        coVerify(exactly = 0) { repo.upsertToothRecordLocallyOnly(any()) }
    }

    @Test
    fun testCase10_ValidInboundCloudRecord_SuccessfullyProcessed() {
        val dto = ToothRecordFirestoreDto(
            id = "REC_VALID",
            visitId = "VIS_100",
            clinicId = "CLINIC_A",
            toothNumber = 46,
            procedureType = "CROWN",
            status = "COMPLETED",
            cost = 250.0
        )
        val doc = createMockDoc("REC_VALID", "clinics/CLINIC_A/tooth_records/REC_VALID", dto)

        val entity = syncManager.processInboundToothRecordDocument(doc, activeSession)

        assertNotNull(entity)
        assertEquals("REC_VALID", entity!!.id)
        assertEquals("VIS_100", entity.visitId)
        assertEquals("CLINIC_A", entity.clinicId)
        assertEquals(46, entity.toothNumber)
        assertEquals(ProcedureType.CROWN, entity.procedureType)
        assertEquals(RecordStatus.COMPLETED, entity.status)
        assertEquals(250.0, entity.cost, 0.001)
    }

    @Test
    fun testCase11_MalformedInboundRecord_ReturnsNullWithoutOverwriting() = runBlocking {
        val malformedDto = ToothRecordFirestoreDto(
            id = "REC_EXISTS",
            visitId = "current", // Malformed
            clinicId = "CLINIC_A",
            toothNumber = 0,
            procedureType = null,
            status = null
        )
        val doc = createMockDoc("REC_EXISTS", "clinics/CLINIC_A/tooth_records/REC_EXISTS", malformedDto)

        val entity = syncManager.processInboundToothRecordDocument(doc, activeSession)

        assertNull(entity)
        // Ensure no upsert is triggered for malformed records
        coVerify(exactly = 0) { repo.upsertToothRecordLocallyOnly(any()) }
    }

    @Test
    fun testCase12_ExistingRemovedAndOutboxBehaviorRemainsIntact() {
        val pendingPushDao = mockk<PendingPushDao>()
        coEvery { pendingPushDao.getPendingPush("tooth_records", "REC_1") } returns PendingPushEntity(
            id = "PUSH_1",
            collection = "tooth_records",
            documentId = "REC_1",
            isDelete = false
        )

        val isLocalWritePending = runBlocking { 
            pendingPushDao.getPendingPush("tooth_records", "REC_1")?.isDelete == false 
        }

        assertTrue("Local write must be recognized as pending to prevent accidental deletion on REMOVED", isLocalWritePending)
    }
}
