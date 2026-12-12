package com.aoclinic.data.repo

import com.aoclinic.data.db.ClinicDiagnosisCatalogDao
import com.aoclinic.data.db.ClinicDiagnosisCatalogEntity
import com.aoclinic.system.AuthManager
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SessionState
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import io.mockk.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class DiagnosisSeedingTest {

    @Test
    fun testSeedDiagnosesIsIdempotent() = runBlocking {
        val clinicId = "clinic_test_123"
        val catalogMap = mutableMapOf<String, ClinicDiagnosisCatalogEntity>()

        val catalogDao = mockk<ClinicDiagnosisCatalogDao>()

        coEvery { catalogDao.insertCatalog(any()) } answers {
            val items = firstArg<List<ClinicDiagnosisCatalogEntity>>()
            items.forEach { item ->
                if (!catalogMap.containsKey(item.id)) {
                    catalogMap[item.id] = item
                }
            }
        }

        coEvery { catalogDao.countForClinic(clinicId) } answers {
            catalogMap.values.count { it.clinicId == clinicId }
        }

        val repo = PriceListRepositoryImpl(
            dao = mockk(relaxed = true),
            catalogDao = catalogDao,
            pendingPushDao = mockk(relaxed = true),
            syncManagerLazy = mockk(relaxed = true)
        )

        // First seeding run
        repo.seedDiagnoses(clinicId)
        assertEquals(28, catalogDao.countForClinic(clinicId))

        // Second seeding run on same clinicId
        repo.seedDiagnoses(clinicId)
        assertEquals(28, catalogDao.countForClinic(clinicId))
    }

    @Test
    fun testAuthManagerTriggersDiagnosisSeedingWhenClinicReady() = runBlocking {
        val clinicId = "clinic_ready_555"
        val priceRepo = mockk<PriceListRepository>(relaxed = true)
        val firebaseAuth = mockk<FirebaseAuth>(relaxed = true)
        val firestore = mockk<FirebaseFirestore>(relaxed = true)

        val sessionFlow = MutableStateFlow(
            ClinicSession(
                sessionState = SessionState.SESSION_READY,
                activeClinicId = clinicId
            )
        )
        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns sessionFlow

        val authManager = AuthManager(
            auth = firebaseAuth,
            db = firestore,
            sessionManager = sessionManager,
            priceListRepository = priceRepo
        )

        delay(300)

        coVerify(atLeast = 1) { priceRepo.seedDiagnoses(clinicId) }
    }
}
