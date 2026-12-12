package com.aoclinic.data.repo

import com.aoclinic.data.db.ClinicDiagnosisCatalogDao
import com.aoclinic.data.db.ClinicDiagnosisCatalogEntity
import io.mockk.*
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
            pendingPushDao = mockk(relaxed = true),
            syncManagerLazy = mockk(relaxed = true),
            catalogDao = catalogDao
        )

        // First seeding run
        repo.seedDiagnoses(clinicId)
        assertEquals(28, catalogDao.countForClinic(clinicId))

        // Second seeding run on same clinicId
        repo.seedDiagnoses(clinicId)
        assertEquals(28, catalogDao.countForClinic(clinicId))
    }
}
