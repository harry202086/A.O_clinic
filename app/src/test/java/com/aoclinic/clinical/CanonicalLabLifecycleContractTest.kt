package com.aoclinic.clinical

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.LabOrderRepository
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.domain.*
import com.aoclinic.system.*
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class CanonicalLabLifecycleContractTest {

    private lateinit var db: AppDatabase
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy: AccessPolicy = DefaultAccessPolicy()
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private lateinit var labRepo: LabOrderRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        every { syncManager.deviceId } returns "DEV_1"

        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "DOC_1",
                email = "doc@clinic.com",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        labRepo = LabOrderRepository(
            db = db,
            labDao = db.labOrderDao(),
            sessionManager = sessionManager,
            clock = mockk(relaxed = true) { every { now() } returns 1000L },
            syncManagerLazy = dagger.Lazy { syncManager },
            accessPolicy = accessPolicy,
            ledgerEngine = mockk(relaxed = true)
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testLabLifecycleTransitionsAndContract() = runBlocking {
        // 1. DRAFT -> SENT
        val createRes = labRepo.createLabOrder(
            patientId = "PAT_1",
            procedureId = "REC_1",
            labName = "Apex Lab",
            labPhone = "555-0199",
            workType = "Zirconia Crown",
            units = 1,
            toothNumbers = "14",
            shade = "A2",
            expectedDate = 2000L
        )
        assertTrue(createRes is AppResult.Success)
        val order = (createRes as AppResult.Success).data
        assertEquals("DRAFT", order.status)

        val sentRes = labRepo.sendLabOrder(order.id)
        assertTrue(sentRes is AppResult.Success)
        assertEquals("SENT", (sentRes as AppResult.Success).data.status)

        // 2. SENT -> RECEIVED
        val order2 = (labRepo.createLabOrder("PAT_1", "REC_2", "Apex Lab", "555", "Crown", 1, "15", "A2", 2000L) as AppResult.Success).data
        labRepo.sendLabOrder(order2.id)
        val receiveRes = labRepo.updateOrderStatus(order2.id, "RECEIVED")
        assertTrue(receiveRes is AppResult.Success)
        assertEquals("RECEIVED", (receiveRes as AppResult.Success).data.status)

        // 3. RECEIVED -> RETURNED_TO_LAB
        val returnRes = labRepo.returnToLab(order2.id, "Shade mismatch")
        assertTrue(returnRes is AppResult.Success)
        val returnedOrder = (returnRes as AppResult.Success).data
        assertEquals("RETURNED_TO_LAB", returnedOrder.status)
        assertEquals("Shade mismatch", returnedOrder.returnReason)

        // 4. RETURNED_TO_LAB -> SENT
        val reSendRes = labRepo.sendLabOrder(order2.id)
        assertTrue(reSendRes is AppResult.Success)
        assertEquals("SENT", (reSendRes as AppResult.Success).data.status)

        // 5. RETURNED event is preserved in LabOrderHistory
        val history = db.labOrderHistoryDao().getHistoryForLabOrderOnce(order2.id)
        assertTrue(history.any { it.eventType == "RETURNED" })

        // 6. returnToLab() does NOT create a Ledger mutation
        assertTrue(db.ledgerDao().forClinicOnce("clinic-A").isEmpty())

        // 7. Tenant authorization enforcement
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "DOC_2", email = "other@clinic.com", activeClinicId = "clinic-B", role = UserRole.ASSISTANT, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        val unauthorizedRes = labRepo.returnToLab(order2.id, "Unauthorized")
        assertTrue(unauthorizedRes is AppResult.Error)
    }

    @Test
    fun testReturnToLabTransactionRollbackOnFailure() = runBlocking {
        val createRes = labRepo.createLabOrder(
            patientId = "PAT_1",
            procedureId = "REC_X",
            labName = "Apex Lab",
            labPhone = "555",
            workType = "Crown",
            units = 1,
            toothNumbers = "11",
            shade = "A1",
            expectedDate = 2000L
        )
        val order = (createRes as AppResult.Success).data
        labRepo.sendLabOrder(order.id)
        labRepo.updateOrderStatus(order.id, "RECEIVED")
        val preVersion = db.labOrderDao().getByIdOnce(order.id)!!.version

        labRepo.testFailureHook = {
            throw RuntimeException("INJECTED_LAB_FAILURE")
        }

        val returnRes = labRepo.returnToLab(order.id, "Bad margins")
        assertTrue(returnRes is AppResult.Error)
        assertTrue((returnRes as AppResult.Error).error.throwable?.message?.contains("INJECTED_LAB_FAILURE") == true)

        // Verify full Room transaction rollback
        val reloaded = db.labOrderDao().getByIdOnce(order.id)!!
        assertEquals("RECEIVED", reloaded.status)
        assertNull(reloaded.returnReason)
        assertEquals(preVersion, reloaded.version)
        assertTrue(db.labOrderHistoryDao().getHistoryForLabOrderOnce(order.id).none { it.eventType == "RETURNED" })
    }

    @Test
    fun testStatusTransitionsLegalAndIllegal() = runBlocking {
        val createRes = labRepo.createLabOrder("P1", "REC_1", "Lab", "123", "Crown", 1, "14", "A2", 2000L)
        val order = (createRes as AppResult.Success).data
        assertEquals("DRAFT", order.status)

        // Legal: DRAFT -> SENT
        val sentRes = labRepo.sendLabOrder(order.id)
        assertTrue(sentRes is AppResult.Success)
        assertEquals("SENT", (sentRes as AppResult.Success).data.status)

        // Legal: SENT -> RECEIVED
        val recvRes = labRepo.updateOrderStatus(order.id, "RECEIVED")
        assertTrue(recvRes is AppResult.Success)
        assertEquals("RECEIVED", (recvRes as AppResult.Success).data.status)

        // Legal: RECEIVED -> DELIVERED
        val delivRes = labRepo.updateOrderStatus(order.id, "DELIVERED")
        assertTrue(delivRes is AppResult.Success)
        assertEquals("DELIVERED", (delivRes as AppResult.Success).data.status)

        // Legal: DELIVERED -> RETURNED_TO_LAB
        val retRes = labRepo.returnToLab(order.id, "Issue")
        assertTrue(retRes is AppResult.Success)
        assertEquals("RETURNED_TO_LAB", (retRes as AppResult.Success).data.status)

        // Legal: RETURNED_TO_LAB -> SENT
        val resendRes = labRepo.sendLabOrder(order.id)
        assertTrue(resendRes is AppResult.Success)
        assertEquals("SENT", (resendRes as AppResult.Success).data.status)

        // Illegal transition: SENT -> DELIVERED (directly without RECEIVED)
        val illegalRes = labRepo.updateOrderStatus(order.id, "DELIVERED")
        assertTrue(illegalRes is AppResult.Error)

        // doctorReviewAccept on RECEIVED keeps status RECEIVED and sets doctorReviewStatus ACCEPTED
        labRepo.updateOrderStatus(order.id, "RECEIVED")
        val acceptRes = labRepo.doctorReviewAccept(order.id)
        assertTrue(acceptRes is AppResult.Success)
        val acceptedOrder = (acceptRes as AppResult.Success).data
        assertEquals("RECEIVED", acceptedOrder.status)
        assertEquals("ACCEPTED", acceptedOrder.doctorReviewStatus)

        // doctorReviewReject on RECEIVED transitions to RETURNED_TO_LAB and sets doctorReviewStatus REJECTED
        val rejectRes = labRepo.doctorReviewReject(order.id, "Margin error")
        assertTrue(rejectRes is AppResult.Success)
        val rejectedOrder = (rejectRes as AppResult.Success).data
        assertEquals("RETURNED_TO_LAB", rejectedOrder.status)
        assertEquals("REJECTED", rejectedOrder.doctorReviewStatus)

        // createRemakeLabOrder creates remake as DRAFT
        val remakeRes = labRepo.createRemakeLabOrder(order.id, 3000L, rejectedOrder.version)
        assertTrue(remakeRes is AppResult.Success)
        val remakeOrder = (remakeRes as AppResult.Success).data
        assertEquals("DRAFT", remakeOrder.status)
        assertEquals(1, remakeOrder.remakeCount)
    }

    @Test
    fun testAssistantPermissionsAndCostSecurity() = runBlocking {
        // Owner creates order and sets cost
        val createRes = labRepo.createLabOrder("P1", "REC_1", "Lab", "123", "Crown", 1, "14", "A2", 2000L)
        val order = (createRes as AppResult.Success).data
        labRepo.updateLabFee(order.id, 500.0, "DOC_1")
        labRepo.markPaid(order.id, 1500L)

        // Switch to Assistant session
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "ASST_1",
                email = "asst@clinic.com",
                activeClinicId = "clinic-A",
                role = UserRole.ASSISTANT,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        // Assistant cannot create or edit order
        val asstCreate = labRepo.createLabOrder("P1", "REC_2", "Lab", "123", "Crown", 1, "15", "A2", 2000L)
        assertTrue(asstCreate is AppResult.Error)

        // Assistant cannot see cost or paidAt
        val fetched = labRepo.getLabOrderByIdOnce(order.id)
        assertNotNull(fetched)
        assertNull(fetched!!.cost)
        assertNull(fetched.costPiastres)
        assertNull(fetched.paidAt)

        // Assistant can move SENT, RECEIVED, RETURNED_TO_LAB, DELIVERED
        labRepo.sendLabOrder(order.id)
        assertEquals("SENT", labRepo.getLabOrderByIdOnce(order.id)!!.status)

        labRepo.updateOrderStatus(order.id, "RECEIVED")
        assertEquals("RECEIVED", labRepo.getLabOrderByIdOnce(order.id)!!.status)

        labRepo.updateOrderStatus(order.id, "DELIVERED")
        assertEquals("DELIVERED", labRepo.getLabOrderByIdOnce(order.id)!!.status)

        labRepo.returnToLab(order.id, "Fit issue")
        assertEquals("RETURNED_TO_LAB", labRepo.getLabOrderByIdOnce(order.id)!!.status)
    }

    @Test
    fun testProcedureCompletionAutoClosesLabOrderCases() = runBlocking {
        val clinicalRepo = ClinicalRepository(
            db = db,
            visitDao = db.visitDao(),
            encounterRepo = mockk(relaxed = true),
            toothDao = db.toothRecordDao(),
            mediaDao = db.mediaDao(),
            mediaManager = mockk(relaxed = true),
            syncManagerLazy = mockk(relaxed = true) { every { get() } returns mockk(relaxed = true) },
            clock = mockk(relaxed = true) { every { now() } returns 1500L },
            logicalClockProvider = mockk(relaxed = true) { coEvery { nextClock() } returns 1L },
            ledgerEngine = mockk(relaxed = true),
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy
        )

        val visit = VisitEntity(id = "V_AUTO", clinicId = "clinic-A", patientId = "P_AUTO")
        db.visitDao().upsert(visit)

        // Case 1: DRAFT order
        val createRes1 = labRepo.createLabOrder("P_AUTO", "REC_DRAFT", "Lab", "123", "Crown", 1, "11", "A1", 2000L)
        val orderDraft = (createRes1 as AppResult.Success).data
        assertEquals("DRAFT", orderDraft.status)

        val recDraft = ToothRecordEntity(id = "REC_DRAFT", visitId = "V_AUTO", clinicId = "clinic-A", toothNumber = 11, procedureType = ProcedureType.CROWN, status = RecordStatus.COMPLETED)
        clinicalRepo.upsertToothRecord(recDraft)

        val updatedDraft = labRepo.getLabOrderByIdOnce(orderDraft.id)!!
        assertEquals("DELIVERED", updatedDraft.status)
        assertEquals(1500L, updatedDraft.deliveredToPatientAt)
        assertNull(updatedDraft.receivedDate)
        assertEquals(0L, updatedDraft.sentDate)

        // Case 2: SENT order
        val createRes2 = labRepo.createLabOrder("P_AUTO", "REC_SENT", "Lab", "123", "Crown", 1, "12", "A1", 2000L)
        val orderSent = (createRes2 as AppResult.Success).data
        labRepo.sendLabOrder(orderSent.id)
        val sentTime = db.labOrderDao().getByIdOnce(orderSent.id)!!.sentDate

        val recSent = ToothRecordEntity(id = "REC_SENT", visitId = "V_AUTO", clinicId = "clinic-A", toothNumber = 12, procedureType = ProcedureType.CROWN, status = RecordStatus.COMPLETED)
        clinicalRepo.upsertToothRecord(recSent)

        val updatedSent = labRepo.getLabOrderByIdOnce(orderSent.id)!!
        assertEquals("DELIVERED", updatedSent.status)
        assertEquals(sentTime, updatedSent.sentDate)

        // Case 3: RETURNED_TO_LAB order
        val createRes3 = labRepo.createLabOrder("P_AUTO", "REC_RET", "Lab", "123", "Crown", 1, "13", "A1", 2000L)
        val orderRet = (createRes3 as AppResult.Success).data
        labRepo.sendLabOrder(orderRet.id)
        labRepo.updateOrderStatus(orderRet.id, "RECEIVED")
        labRepo.returnToLab(orderRet.id, "Defect")

        val recRet = ToothRecordEntity(id = "REC_RET", visitId = "V_AUTO", clinicId = "clinic-A", toothNumber = 13, procedureType = ProcedureType.CROWN, status = RecordStatus.COMPLETED)
        clinicalRepo.upsertToothRecord(recRet)

        val updatedRet = labRepo.getLabOrderByIdOnce(orderRet.id)!!
        assertEquals("DELIVERED", updatedRet.status)

        // Case 4: Already DELIVERED order
        val createRes4 = labRepo.createLabOrder("P_AUTO", "REC_DEL", "Lab", "123", "Crown", 1, "14", "A1", 2000L)
        val orderDel = (createRes4 as AppResult.Success).data
        labRepo.sendLabOrder(orderDel.id)
        labRepo.updateOrderStatus(orderDel.id, "RECEIVED")
        labRepo.updateOrderStatus(orderDel.id, "DELIVERED")
        val existingDelTime = db.labOrderDao().getByIdOnce(orderDel.id)!!.deliveredToPatientAt

        val recDel = ToothRecordEntity(id = "REC_DEL", visitId = "V_AUTO", clinicId = "clinic-A", toothNumber = 14, procedureType = ProcedureType.CROWN, status = RecordStatus.COMPLETED)
        clinicalRepo.upsertToothRecord(recDel)

        val updatedDel = labRepo.getLabOrderByIdOnce(orderDel.id)!!
        assertEquals("DELIVERED", updatedDel.status)
        assertEquals(existingDelTime, updatedDel.deliveredToPatientAt)
    }

    @Test
    fun testFailingToothRecordUpsertLeavesNoLedgerOrPush() = runBlocking {
        val mockLedger = mockk<LedgerEngine>(relaxed = true)
        val clinicalRepo = ClinicalRepository(
            db = db,
            visitDao = db.visitDao(),
            encounterRepo = mockk(relaxed = true),
            toothDao = db.toothRecordDao(),
            mediaDao = db.mediaDao(),
            mediaManager = mockk(relaxed = true),
            syncManagerLazy = mockk(relaxed = true) { every { get() } returns mockk(relaxed = true) },
            clock = mockk(relaxed = true) { every { now() } returns 1500L },
            logicalClockProvider = mockk(relaxed = true) { coEvery { nextClock() } returns 1L },
            ledgerEngine = mockLedger,
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy
        )

        // Synthetic visitId causes invalid visit context validation failure before persistence
        val invalidRecord = ToothRecordEntity(id = "REC_FAIL", visitId = "current", clinicId = "clinic-A")
        val res = clinicalRepo.upsertToothRecord(invalidRecord)
        assertTrue(res is AppResult.Error)

        coVerify(exactly = 0) { mockLedger.chargeForProcedure(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
        assertTrue(db.pendingPushDao().getAll().none { it.id == "REC_FAIL" })
    }

    @Test
    fun testLabsSyncAndDeleteAndPermissions() = runBlocking {
        // Owner inserts lab
        val labRes = labRepo.insertLab("Techno Lab", "Bob", "555-001", "Fast turnaround")
        assertTrue(labRes is AppResult.Success)
        val lab = (labRes as AppResult.Success).data
        assertEquals("Techno Lab", lab.name)

        // Soft delete lab queues delete push
        val deleteRes = labRepo.softDeleteLab(lab.id)
        assertTrue(deleteRes is AppResult.Success)
        val softDeleted = db.labDao().getByIdAnyOnce(lab.id)
        assertNotNull(softDeleted)
        assertTrue(softDeleted!!.isDeleted)
        assertTrue(db.pendingPushDao().getAll().any { it.id == lab.id && it.isDelete })

        // Assistant permissions check for labs
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(uid = "ASST_1", email = "asst@clinic.com", activeClinicId = "clinic-A", role = UserRole.ASSISTANT, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        )
        val asstInsert = labRepo.insertLab("Asst Lab", "Sam", "555-002", "")
        assertTrue(asstInsert is AppResult.Error)

        val asstDelete = labRepo.softDeleteLab(lab.id)
        assertTrue(asstDelete is AppResult.Error)
    }



    @Test
    fun testNewOrderStoresLabIdMaterialAndNote() = runBlocking {
        val labEntity = LabEntity(id = "LAB_123", name = "Test Lab", repPhone = "555")
        db.labDao().upsert(labEntity)

        val res = labRepo.createLabOrder(
            patientId = "PAT_1",
            procedureId = "REC_1",
            labId = "LAB_123",
            workType = "Crown",
            units = 1,
            toothNumbers = "14",
            shade = "A2",
            expectedDate = 2000L,
            material = "Zirconia",
            notes = "Test note"
        )
        assertTrue(res is AppResult.Success)
        val order = (res as AppResult.Success).data
        assertEquals("LAB_123", order.labId)
        assertEquals("Zirconia", order.material)
        assertEquals("Test note", order.notes)
    }

    @Test
    fun testOrderCreatedWithNoLabIsRefusedWithLabRequired() = runBlocking {
        val res = labRepo.createLabOrder(
            patientId = "PAT_1",
            procedureId = "REC_1",
            labId = "",
            workType = "Crown"
        )
        assertTrue(res is AppResult.Error)
        val err = (res as AppResult.Error).error
        assertTrue(err.message!!.contains("LAB_REQUIRED"))
    }

    @Test
    fun testOrderCreatedByPassingLabNameStoresResolvedId() = runBlocking {
        val res = labRepo.createLabOrder(
            patientId = "PAT_1",
            procedureId = "REC_1",
            labId = "Some Lab Name",
            workType = "Crown"
        )
        assertTrue(res is AppResult.Success)
        val order = (res as AppResult.Success).data
        assertNotNull(order.labId)
        assertTrue(order.labId!!.startsWith("LAB_"))
        assertEquals("Some Lab Name", order.labName)
    }

    @Test
    fun testLabCreationDuringOrderCreationLeavesNoPendingPushRow() = runBlocking {
        val res = labRepo.createLabOrder(
            patientId = "PAT_1",
            procedureId = "REC_1",
            labId = "Brand New Lab",
            workType = "Crown"
        )
        assertTrue(res is AppResult.Success)
        val order = (res as AppResult.Success).data
        assertNotNull(order.labId)
        assertTrue(order.labId!!.startsWith("LAB_"))
        assertEquals("Brand New Lab", order.labName)

        val pendingPushes = db.pendingPushDao().getAll()
        val labPush = pendingPushes.find { it.collection == "labs" && it.documentId == order.labId }
        assertNotNull(labPush)
        assertEquals(PendingPushStatus.SYNCED, labPush!!.status)
    }

    @Test
    fun testDoctorAcceptDoesNotChangeDeliveredDate() = runBlocking {
        val labEntity = LabEntity(id = "LAB_123", name = "Test Lab", repPhone = "555")
        db.labDao().upsert(labEntity)

        val createRes = labRepo.createLabOrder(
            patientId = "PAT_1",
            procedureId = "REC_1",
            labId = "LAB_123",
            workType = "Crown"
        )
        val order = (createRes as AppResult.Success).data
        labRepo.sendLabOrder(order.id)
        labRepo.updateOrderStatus(order.id, "RECEIVED")

        val initialOrder = labRepo.getLabOrderByIdOnce(order.id)!!
        assertNull(initialOrder.deliveredDate)

        val acceptRes = labRepo.doctorReviewAccept(order.id)
        assertTrue(acceptRes is AppResult.Success)
        val acceptedOrder = (acceptRes as AppResult.Success).data
        assertNull(acceptedOrder.deliveredDate)
        assertEquals("ACCEPTED", acceptedOrder.doctorReviewStatus)
    }

    @Test
    fun testLabPushFailureLeavesPendingStatusAndReturnsError() = runBlocking {
        val labEntity = LabEntity(id = "LAB_ERR", name = "Err Lab", repPhone = "555")
        db.labDao().upsert(labEntity)

        val createRes = labRepo.createLabOrder(
            patientId = "PAT_1",
            procedureId = "REC_1",
            labId = "LAB_ERR",
            workType = "Crown"
        )
        val order = (createRes as AppResult.Success).data

        // Configure syncManager pushLabOrder to throw
        coEvery { syncManager.pushLabOrder(any(), any()) } throws RuntimeException("Network push failure")

        val sendRes = labRepo.sendLabOrder(order.id)
        assertTrue(sendRes is AppResult.Error)
        val sendPending = db.pendingPushDao().getPendingPush("lab_orders", order.id)
        assertNotNull(sendPending)
        assertEquals(PendingPushStatus.PENDING, sendPending!!.status)

        // Restore success for status setup
        coEvery { syncManager.pushLabOrder(any(), any()) } just runs
        labRepo.sendLabOrder(order.id)

        coEvery { syncManager.pushLabOrder(any(), any()) } throws RuntimeException("Network push failure")
        val statusRes = labRepo.updateOrderStatus(order.id, "RECEIVED")
        assertTrue(statusRes is AppResult.Error)

        coEvery { syncManager.pushLabOrder(any(), any()) } just runs
        labRepo.updateOrderStatus(order.id, "RECEIVED")

        coEvery { syncManager.pushLabOrder(any(), any()) } throws RuntimeException("Network push failure")
        val acceptRes = labRepo.doctorReviewAccept(order.id)
        assertTrue(acceptRes is AppResult.Error)

        val rejectRes = labRepo.doctorReviewReject(order.id, "Bad shade")
        assertTrue(rejectRes is AppResult.Error)

        val returnRes = labRepo.returnToLab(order.id, "Color mismatch")
        assertTrue(returnRes is AppResult.Error)

        val resendRes = labRepo.resendRemake(order.id, 5000L, 1L)
        assertTrue(resendRes is AppResult.Error)
    }

    @Test
    fun testLabPushSuccessLeavesSyncedStatus() = runBlocking {
        val labEntity = LabEntity(id = "LAB_OK", name = "OK Lab", repPhone = "555")
        db.labDao().upsert(labEntity)

        coEvery { syncManager.pushLabOrder(any(), any()) } just runs

        val createRes = labRepo.createLabOrder(
            patientId = "PAT_1",
            procedureId = "REC_1",
            labId = "LAB_OK",
            workType = "Crown"
        )
        val order = (createRes as AppResult.Success).data
        val createPending = db.pendingPushDao().getPendingPush("lab_orders", order.id)
        assertNotNull(createPending)
        assertEquals(PendingPushStatus.SYNCED, createPending!!.status)

        labRepo.sendLabOrder(order.id)
        val sendPending = db.pendingPushDao().getPendingPush("lab_orders", order.id)
        assertEquals(PendingPushStatus.SYNCED, sendPending!!.status)

        labRepo.updateOrderStatus(order.id, "RECEIVED")
        val recvPending = db.pendingPushDao().getPendingPush("lab_orders", order.id)
        assertEquals(PendingPushStatus.SYNCED, recvPending!!.status)

        labRepo.doctorReviewAccept(order.id)
        val acceptPending = db.pendingPushDao().getPendingPush("lab_orders", order.id)
        assertEquals(PendingPushStatus.SYNCED, acceptPending!!.status)
    }


}
