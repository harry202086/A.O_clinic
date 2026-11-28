package com.aoclinic.data.repo

import com.aoclinic.data.db.DrugDao
import com.aoclinic.data.db.DrugEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DrugRepository @Inject constructor(
    private val drugDao: DrugDao
) {
    fun allDrugsFlow(): Flow<List<DrugEntity>> = drugDao.allDrugsFlow()
    suspend fun getAllDrugsOnce(): List<DrugEntity> = drugDao.getAllOnce()
    suspend fun upsertDrug(drug: DrugEntity) = drugDao.upsert(drug)
    suspend fun updateDrugLastUsed(name: String, time: Long) = drugDao.updateLastUsed(name, time)
}
