package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import com.aoclinic.data.db.LedgerEntry
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.PatientFinance
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.data.repo.PatientRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

@HiltViewModel
class WalletVm @Inject constructor(
    private val ledgerEngine: LedgerEngine,
    private val patientRepository: PatientRepository
) : ViewModel() {

    fun patientLedgerFlow(patientId: String): Flow<List<LedgerEntry>> = ledgerEngine.patientEntriesFlow(patientId)
    fun patientFlow(patientId: String): Flow<PatientEntity?> = patientRepository.patientFlow(patientId)
    fun patientFinanceFlow(patientId: String): Flow<PatientFinance> = ledgerEngine.patientFinanceFlow(patientId)
}
