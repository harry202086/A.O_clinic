package com.aoclinic.data.repo

import com.aoclinic.data.db.ClinicSettingsDao
import com.aoclinic.data.db.ClinicSettingsEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SystemRepository @Inject constructor(
    private val clinicSettingsDao: ClinicSettingsDao
) {
    suspend fun getSettingsOnce(clinicId: String): ClinicSettingsEntity? {
        return clinicSettingsDao.getSettingsOnce(clinicId)
    }

    fun observeSettings(clinicId: String): Flow<ClinicSettingsEntity?> {
        return clinicSettingsDao.observeSettings(clinicId)
    }

    suspend fun upsertSettings(settings: ClinicSettingsEntity) {
        clinicSettingsDao.upsert(settings)
    }
}
