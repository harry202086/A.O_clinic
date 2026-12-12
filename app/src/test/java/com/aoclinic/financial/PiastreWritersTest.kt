package com.aoclinic.financial

import com.aoclinic.data.db.PendingPushDao
import com.aoclinic.data.db.PriceListDao
import com.aoclinic.data.db.PriceListEntity
import com.aoclinic.data.repo.PriceListRepositoryImpl
import com.aoclinic.system.SyncManager
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class PiastreWritersTest {

    @Test
    fun testUpsertPricePiastres() = runBlocking {
        val dao = mockk<PriceListDao>(relaxed = true)
        val pendingPushDao = mockk<PendingPushDao>(relaxed = true)
        val syncManager = mockk<SyncManager>(relaxed = true)
        val lazySyncManager = object : dagger.Lazy<SyncManager> {
            override fun get(): SyncManager = syncManager
        }
        val repo = PriceListRepositoryImpl(dao, mockk(relaxed = true), pendingPushDao, lazySyncManager)

        val slot = slot<PriceListEntity>()
        coEvery { dao.upsert(capture(slot)) } just runs

        repo.upsertPrice(PriceListEntity(price = 120.0, pricePiastres = 10000))
        assertEquals(12000L, slot.captured.pricePiastres)

        repo.upsertPrice(PriceListEntity(price = 0.30000000000000004, pricePiastres = 0))
        assertEquals(30L, slot.captured.pricePiastres)

        coVerify { pendingPushDao.insert(match { it.collection == "price_list" && !it.isDelete }) }
    }
}
