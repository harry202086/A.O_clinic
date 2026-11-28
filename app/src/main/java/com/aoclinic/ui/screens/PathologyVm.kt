package com.aoclinic.ui.screens

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.LabOrderEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.repo.LabOrderRepository
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.system.AuthManager
import com.aoclinic.system.MediaStoreManager
import com.aoclinic.system.UserRole
import com.aoclinic.usecase.clinical.DeleteLabOrderUseCase
import com.aoclinic.usecase.clinical.UpsertLabOrderUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PathologyVm @Inject constructor(
    private val labOrderRepository: LabOrderRepository,
    private val patientRepo: PatientRepository,
    private val mediaManager: MediaStoreManager,
    private val upsertLabOrderUseCase: UpsertLabOrderUseCase,
    private val deleteLabOrderUseCase: DeleteLabOrderUseCase,
    private val authManager: AuthManager,
    savedStateHandle: SavedStateHandle
) : ViewModel() {
    private val patientId: String? = savedStateHandle.get<String>("patientId")

    val userProfile = authManager.userProfile

    @OptIn(ExperimentalCoroutinesApi::class)
    val orders: StateFlow<List<LabOrderEntity>> = (
        if (patientId != null) labOrderRepository.labOrdersFlow(patientId)
        else authManager.userProfile.map { it?.clinicId ?: "" }.distinctUntilChanged()
            .flatMapLatest { cid -> if (cid.isBlank()) flowOf(emptyList()) else labOrderRepository.allLabOrdersFlowForClinic(cid) }
        )
        .map { list -> list.filter { it.category == "PATHOLOGY" } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val patients: StateFlow<List<PatientEntity>> = authManager.userProfile
        .map { it?.clinicId ?: "" }
        .distinctUntilChanged()
        .flatMapLatest { cid -> if (cid.isBlank()) flowOf(emptyList()) else patientRepo.patientsFlow(cid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val stats: StateFlow<LabStats> = orders.map { list ->
        val pending = list.filter { it.status == "SENT" }
        val delivered = list.filter { it.status == "DELIVERED" }
        LabStats(pendingCount = pending.size, returnedCount = 0, completedCount = delivered.size)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LabStats())

    fun saveOrder(order: LabOrderEntity) {
        viewModelScope.launch { upsertLabOrderUseCase(order) }
    }

    fun updateStatus(order: LabOrderEntity, status: String) {
        viewModelScope.launch { upsertLabOrderUseCase(order.copy(status = status, updatedAt = System.currentTimeMillis())) }
    }

    fun deleteOrder(id: String) {
        viewModelScope.launch { deleteLabOrderUseCase(id) }
    }

    suspend fun uploadImage(uri: Uri): String = mediaManager.saveImageToInternalStorage(uri) ?: ""
    fun photoFile(name: String) = mediaManager.fileForVisit("", name)
}
