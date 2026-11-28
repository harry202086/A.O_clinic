package com.aoclinic.clinical

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.LabOrderRepository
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
    private lateinit var labRepo: LabOrderRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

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
            syncManagerLazy = mockk(relaxed = true) {
                every { get() } returns mockk(relaxed = true) { every { deviceId } returns "DEV_1" }
            },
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
        // 1. CREATED -> SENT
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
        assertEquals("CREATED", order.status)

        val sentRes = labRepo.sendLabOrder(order.id)
        assertTrue(sentRes is AppResult.Success)
        assertEquals("SENT", (sentRes as AppResult.Success).data.status)

        // 2. SENT -> ACCEPTED
        val acceptRes = labRepo.doctorReviewAccept(order.id)
        assertTrue(acceptRes is AppResult.Success)
        assertEquals("ACCEPTED", (acceptRes as AppResult.Success).data.status)

        // 3. SENT -> RECEIVED (or new order received)
        val order2 = (labRepo.createLabOrder("PAT_1", "REC_2", "Apex Lab", "555", "Crown", 1, "15", "A2", 2000L) as AppResult.Success).data
        labRepo.sendLabOrder(order2.id)
        val receiveRes = labRepo.markReceivedAtClinic(order2.id)
        assertTrue(receiveRes is AppResult.Success)
        assertEquals("RECEIVED", (receiveRes as AppResult.Success).data.status)

        // 4. RECEIVED -> RETURNED_TO_LAB
        val returnRes = labRepo.returnToLab(order2.id, "Shade mismatch")
        assertTrue(returnRes is AppResult.Success)
        val returnedOrder = (returnRes as AppResult.Success).data
        assertEquals("RETURNED_TO_LAB", returnedOrder.status)
        assertEquals("Shade mismatch", returnedOrder.returnReason)

        // 5. RETURNED_TO_LAB -> RECEIVED
        val reReceiveRes = labRepo.updateOrderStatus(order2.id, "RECEIVED")
        assertTrue(reReceiveRes is AppResult.Success)
        assertEquals("RECEIVED", (reReceiveRes as AppResult.Success).data.status)

        // 6. SENT/RECEIVED -> REMAKE_REQUIRED (via REJECTED review outcome)
        val order3 = (labRepo.createLabOrder("PAT_1", "REC_3", "Apex Lab", "555", "Crown", 1, "16", "A2", 2000L) as AppResult.Success).data
        labRepo.sendLabOrder(order3.id)
        val rejectRes = labRepo.doctorReviewReject(order3.id, "Fit issue")
        assertTrue(rejectRes is AppResult.Success)
        val rejectedOrder = (rejectRes as AppResult.Success).data
        assertEquals("REMAKE_REQUIRED", rejectedOrder.status)
        assertEquals("REJECTED", rejectedOrder.doctorReviewStatus) // REJECTED is not canonical status

        // 7. REMAKE_REQUIRED -> CREATED through remake mechanism
        val remakeRes = labRepo.createRemakeLabOrder(order3.id, 3000L, rejectedOrder.version)
        assertTrue(remakeRes is AppResult.Success)
        val remakeOrder = (remakeRes as AppResult.Success).data
        assertEquals("CREATED", remakeOrder.status)
        assertEquals(1, remakeOrder.remakeCount)

        // 9. RETURNED event is preserved in LabOrderHistory
        val history = db.labOrderHistoryDao().getHistoryForLabOrderOnce(order2.id)
        assertTrue(history.any { it.eventType == "RETURNED" })

        // 10. returnToLab() does NOT create a Ledger mutation
        assertTrue(db.ledgerDao().forClinicOnce("clinic-A").isEmpty())

        // 11. Tenant authorization enforcement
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
        val preVersion = db.labOrderDao().getByIdOnce(order.id)!!.version

        labRepo.testFailureHook = {
            throw RuntimeException("INJECTED_LAB_FAILURE")
        }

        var exceptionThrown = false
        try {
            labRepo.returnToLab(order.id, "Bad margins")
        } catch (e: Exception) {
            if (e.message?.contains("INJECTED_LAB_FAILURE") == true) {
                exceptionThrown = true
            }
        }
        assertTrue(exceptionThrown)

        // Verify full Room transaction rollback
        val reloaded = db.labOrderDao().getByIdOnce(order.id)!!
        assertEquals("SENT", reloaded.status)
        assertNull(reloaded.returnReason)
        assertEquals(preVersion, reloaded.version)
        assertTrue(db.labOrderHistoryDao().getHistoryForLabOrderOnce(order.id).none { it.eventType == "RETURNED" })
    }
}
