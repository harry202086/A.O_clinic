package com.aoclinic.ui.screens

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.LabOrderRepository
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.domain.AppResult
import com.aoclinic.system.AccessPolicy
import com.aoclinic.system.Capability
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.SessionManager
import com.aoclinic.system.UserRole
import com.aoclinic.usecase.clinical.DeleteLabOrderUseCase
import com.aoclinic.usecase.clinical.UpsertLabOrderUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LabStats(
    val pendingCount: Int = 0,
    val receivedCount: Int = 0,
    val remakeCount: Int = 0,
    val acceptedCount: Int = 0,
    val returnedCount: Int = remakeCount,
    val completedCount: Int = acceptedCount
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LabVm @Inject constructor(
    private val labOrderRepository: LabOrderRepository,
    private val patientRepository: PatientRepository,
    private val toothRecordDao: ToothRecordDao,
    private val sessionManager: SessionManager,
    private val accessPolicy: AccessPolicy,
    private val upsertLabOrderUseCase: UpsertLabOrderUseCase,
    private val deleteLabOrderUseCase: DeleteLabOrderUseCase,
    savedStateHandle: SavedStateHandle
) : ViewModel() {
    private val patientIdArg: String? = savedStateHandle.get<String>("patientId")

    val session: StateFlow<ClinicSession> = sessionManager.session

    val isDoctor: StateFlow<Boolean> = session.map {
        it.role == UserRole.OWNER || it.role == UserRole.SPECIALIST
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val canCreateOrder: StateFlow<Boolean> = session.map {
        accessPolicy.can(Capability.LAB_ORDER_CREATE, it)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val canEditOrder: StateFlow<Boolean> = session.map {
        accessPolicy.can(Capability.LAB_ORDER_EDIT, it)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val orders: StateFlow<List<LabOrderEntity>> = (
        if (patientIdArg != null) labOrderRepository.labOrdersFlow(patientIdArg)
        else session.map { it.activeClinicId }.distinctUntilChanged()
            .flatMapLatest { cid -> if (cid.isBlank()) flowOf(emptyList()) else labOrderRepository.allLabOrdersFlowForClinic(cid) }
        )
        .map { list -> list.filter { it.category != "PATHOLOGY" && !it.isDeleted } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val patients: StateFlow<List<PatientEntity>> = session
        .map { it.activeClinicId }
        .distinctUntilChanged()
        .flatMapLatest { cid -> if (cid.isBlank()) flowOf(emptyList()) else patientRepository.patientsFlow(cid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val stats: StateFlow<LabStats> = orders.map { list ->
        val pending = list.count { it.status == "SENT" }
        val received = list.count { it.status == "RECEIVED" }
        val remake = list.count { it.status == "REMAKE_REQUIRED" }
        val accepted = list.count { it.status == "ACCEPTED" }

        LabStats(
            pendingCount = pending,
            receivedCount = received,
            remakeCount = remake,
            acceptedCount = accepted
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LabStats())

    fun proceduresForPatient(pid: String): Flow<List<ToothRecordEntity>> {
        if (pid.isBlank()) return flowOf(emptyList())
        return toothRecordDao.allRecordsForPatient(pid)
    }

    fun historyForOrder(labOrderId: String): Flow<List<LabOrderHistoryEntity>> {
        if (labOrderId.isBlank()) return flowOf(emptyList())
        return labOrderRepository.historyForLabOrder(labOrderId)
    }

    fun acceptLabOrder(labOrderId: String, onResult: (AppResult<LabOrderEntity>) -> Unit) {
        viewModelScope.launch {
            val res = labOrderRepository.doctorReviewAccept(labOrderId)
            onResult(res)
        }
    }

    fun rejectLabOrder(labOrderId: String, reason: String, onResult: (AppResult<LabOrderEntity>) -> Unit) {
        viewModelScope.launch {
            val res = labOrderRepository.doctorReviewReject(labOrderId, reason)
            onResult(res)
        }
    }

    fun resendRemake(labOrderId: String, expectedDate: Long, expectedVersion: Long, onResult: (AppResult<LabOrderEntity>) -> Unit) {
        viewModelScope.launch {
            val res = labOrderRepository.resendRemake(labOrderId, expectedDate, expectedVersion)
            onResult(res)
        }
    }

    fun markReceivedAtClinic(labOrderId: String, onResult: (AppResult<LabOrderEntity>) -> Unit) {
        viewModelScope.launch {
            val res = labOrderRepository.markReceivedAtClinic(labOrderId)
            onResult(res)
        }
    }

    fun sendLabOrder(labOrderId: String, onResult: (AppResult<LabOrderEntity>) -> Unit) {
        viewModelScope.launch {
            val res = labOrderRepository.sendLabOrder(labOrderId)
            onResult(res)
        }
    }

    fun returnToLab(labOrderId: String, reason: String, onResult: (AppResult<LabOrderEntity>) -> Unit) {
        viewModelScope.launch {
            val res = labOrderRepository.returnToLab(labOrderId, reason)
            onResult(res)
        }
    }

    fun createLabOrder(
        patientId: String,
        procedureId: String,
        labName: String,
        labPhone: String,
        workType: String,
        units: Int,
        toothNumbers: String,
        shade: String,
        expectedDate: Long,
        confirmedExistingOrderIds: Set<String>? = null,
        onResult: (AppResult<LabOrderEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val res = labOrderRepository.createLabOrder(
                patientId = patientId,
                procedureId = procedureId,
                labName = labName,
                labPhone = labPhone,
                workType = workType,
                units = units,
                toothNumbers = toothNumbers,
                shade = shade,
                expectedDate = expectedDate,
                confirmedExistingOrderIds = confirmedExistingOrderIds
            )
            onResult(res)
        }
    }

    suspend fun labOrdersForProcedureOnce(procedureId: String): List<LabOrderEntity> {
        val clinicId = session.value.activeClinicId
        if (clinicId.isBlank() || procedureId.isBlank()) return emptyList()
        return labOrderRepository.getLabOrdersForProcedureOnce(clinicId, procedureId)
    }

    fun updateLabOrderFields(
        labOrderId: String,
        labName: String,
        labPhone: String,
        workType: String,
        units: Int,
        toothNumbers: String,
        shade: String,
        expectedDate: Long,
        onResult: (AppResult<LabOrderEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val res = labOrderRepository.updateLabOrderFields(
                labOrderId = labOrderId,
                labName = labName,
                labPhone = labPhone,
                workType = workType,
                units = units,
                toothNumbers = toothNumbers,
                shade = shade,
                expectedDate = expectedDate
            )
            onResult(res)
        }
    }

    fun updateStatus(
        labOrderId: String,
        newStatus: String,
        returnReason: String? = null,
        onResult: ((AppResult<LabOrderEntity>) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val res = labOrderRepository.updateOrderStatus(labOrderId, newStatus, returnReason)
            onResult?.invoke(res)
        }
    }

    fun updateLabFee(
        labOrderId: String,
        newFee: Double?,
        onResult: (AppResult<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val doctorId = session.value.uid
            val res = labOrderRepository.updateLabFee(labOrderId, newFee, doctorId)
            onResult(res)
        }
    }

    fun deleteOrder(id: String) {
        viewModelScope.launch { deleteLabOrderUseCase(id) }
    }
}
