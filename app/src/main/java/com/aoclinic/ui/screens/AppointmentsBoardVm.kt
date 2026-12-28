package com.aoclinic.ui.screens

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.*
import com.aoclinic.domain.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.UiPrefs
import com.aoclinic.ui.screens.appointments.AppointmentsBoardLogic
import com.aoclinic.system.AuthManager
import com.aoclinic.system.CommunicationManager
import com.aoclinic.system.IdGenerator
import com.aoclinic.system.SyncManager
import com.aoclinic.system.SessionManager
import com.aoclinic.system.UserProfile
import com.aoclinic.system.collectedBetween
import com.aoclinic.usecase.finance.RecordPaymentUseCase
import com.aoclinic.usecase.appointment.CreateWalkinAppointmentUseCase
import com.aoclinic.usecase.clinical.CloseVisitUseCase
import com.aoclinic.system.AOFormatter
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.serialization.json.Json
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import java.util.concurrent.atomic.AtomicBoolean
import java.text.SimpleDateFormat
import java.util.*
import java.util.Calendar
import java.util.UUID

data class AppointmentWithPatient(
    val appointment: AppointmentEntity,
    val patient: PatientEntity?,
    val hasActiveProcedure: Boolean = false,
    val financeSummary: ProcedureFinanceSummary? = null
)

data class ProcedureFinanceSummary(
    val totalCost: Double,
    val totalPaid: Double,
    val remaining: Double
)

@HiltViewModel
@Suppress("DEPRECATION_ERROR")
class AppointmentsBoardVm @Inject constructor(
    private val authManager: AuthManager,
    private val sessionManager: SessionManager,
    private val syncManager: SyncManager,
    private val appointmentRepo: AppointmentRepository,
    private val patientRepo: PatientRepository,
    private val memoRepo: MemoRepository,
    private val ledgerEngine: LedgerEngine,
    private val communicationManager: CommunicationManager,
    private val recordPaymentUseCase: RecordPaymentUseCase,
    private val encounterRepo: EncounterRepository,
    private val toothRecordRepo: ToothRecordRepository,
    private val treatmentCaseRepo: TreatmentCaseRepository,
    private val createWalkinAppointmentUseCase: CreateWalkinAppointmentUseCase,
    private val closeVisitUseCase: CloseVisitUseCase,
    @ApplicationContext private val appContext: Context
) : ViewModel() {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; classDiscriminator = "kind" }



    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun clearErrorMessage() {
        _errorMessage.value = null
    }

    val userProfile: StateFlow<UserProfile?> = authManager.userProfile

    val isSynced: StateFlow<Boolean> = syncManager.isSynced
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    private val _selectedPatientFinance = MutableStateFlow<PatientFinance?>(null)
    val selectedPatientFinance: StateFlow<PatientFinance?> = _selectedPatientFinance.asStateFlow()

    private val _selectedPatient = MutableStateFlow<PatientEntity?>(null)
    val selectedPatient: StateFlow<PatientEntity?> = _selectedPatient.asStateFlow()

    fun openPayment(patientId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val patient = patientRepo.getPatientByIdOnce(patientId)
                val finance = ledgerEngine.patientFinanceFlow(patientId).first()
                withContext(Dispatchers.Main) {
                    _selectedPatient.value = patient
                    _selectedPatientFinance.value = finance
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _errorMessage.value = e.message
                }
            }
        }
    }

    fun clearPayment() {
        _selectedPatient.value = null
        _selectedPatientFinance.value = null
        _errorMessage.value = null
    }

    val todayCollected: StateFlow<Long> = ledgerEngine.clinicEntriesFlow()
        .map { all ->
            val startOfToday = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val endOfToday = startOfToday + 86400000L
            collectedBetween(all, startOfToday, endOfToday)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    private val activeClinicIdFlow = sessionManager.session
        .map { session ->
            if (session.isAuthorized && session.activeClinicId.isNotBlank()) session.activeClinicId else ""
        }
        .distinctUntilChanged()

    val planItemRecords: StateFlow<List<ToothRecordEntity>> = toothRecordRepo.allToothRecordsFlow()
        .map { records: List<ToothRecordEntity> -> records.filter { it.status == RecordStatus.PROPOSED && !it.isDeleted } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val visitById: StateFlow<Map<String, VisitEntity>> = encounterRepo.allVisitsFlow()
        .map { visits: List<VisitEntity> -> visits.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val toothRecords: StateFlow<List<ToothRecordEntity>> = toothRecordRepo.allToothRecordsFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allAppointments: StateFlow<List<AppointmentEntity>> = appointmentRepo.allAppointmentsFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val caseById: StateFlow<Map<String, TreatmentCaseEntity>> = activeClinicIdFlow
        .flatMapLatest { cid -> treatmentCaseRepo.allCasesFlow(cid) }
        .map { cases: List<TreatmentCaseEntity> -> cases.associateBy { c -> c.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val uiPrefs = UiPrefs(appContext)

    private val currentAppointmentStrings: AppointmentStrings
        get() = AppointmentsBoardLogic.appointmentStringsFor(uiPrefs.language, Locale.getDefault().language)

    @OptIn(ExperimentalCoroutinesApi::class)
    val patients: StateFlow<List<PatientEntity>> = activeClinicIdFlow
        .flatMapLatest { cid -> patientRepo.patientsFlow(cid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val balances: StateFlow<Map<String, Double>> = ledgerEngine.getFinancialSummaryFlow(0L)
        .map { summary -> summary.debtorsList.associate { d -> d.patientId to d.remainingAmount } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    @OptIn(ExperimentalCoroutinesApi::class)
    val searchResults: StateFlow<List<PatientEntity>> = _searchQuery
        .debounce(300)
        .flatMapLatest { query ->
            if (query.length < 2) flowOf(emptyList())
            else patientRepo.searchPatientsFlow(query)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val allAppointmentsGrouped: StateFlow<Map<String, List<AppointmentWithPatient>>> = activeClinicIdFlow
        .flatMapLatest { cid ->
            combine(
                appointmentRepo.allAppointmentsFlow(),
                patientRepo.patientsFlow(cid),
                ledgerEngine.getFinancialSummaryFlow(0L)
            ) { appts, patients, financialSummary ->
                val startOfTomorrow = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    add(Calendar.DAY_OF_YEAR, 1)
                }.timeInMillis

                appts.filter { it.date >= startOfTomorrow }
                    .sortedBy { it.date }
                    .map { appt ->
                        val patient = patients.find { it.id == appt.patientId }
                        val debt = financialSummary.debtorsList.find { it.patientId == appt.patientId }?.remainingAmount ?: 0.0
                        
                        AppointmentWithPatient(
                            appointment = appt,
                            patient = patient,
                            hasActiveProcedure = true,
                            financeSummary = if (debt > 0) ProcedureFinanceSummary(0.0, 0.0, debt) else null
                        )
                    }
                    .groupBy { 
                        SimpleDateFormat("EEEE, dd MMMM", Locale("ar")).format(Date(it.appointment.date))
                    }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private fun enrichAppointment(
        appt: AppointmentEntity,
        patients: List<PatientEntity>,
        allRecords: List<ToothRecordEntity>,
        allVisits: List<VisitEntity>
    ): AppointmentWithPatient {
        val patient = patients.find { it.id == appt.patientId }
        val patientVisitIds = allVisits.filter { it.patientId == appt.patientId }.map { it.id }
        val patientRecords = allRecords.filter { it.visitId in patientVisitIds }
        
        val finance = if (patientRecords.isNotEmpty()) {
            var totalCost = 0.0
            var totalPaid = 0.0
            var totalDiscount = 0.0
            
            patientRecords.forEach { rec ->
                val details = runCatching { ProcedureDetails.parse(rec.detailsJson, rec.procedureType) }.getOrNull() ?: return@forEach
                totalCost += rec.cost
                totalDiscount += rec.discount
                totalPaid += details.sessions.sumOf { it.paidInSession }
            }
            
            val netCost = totalCost - totalDiscount
            ProcedureFinanceSummary(
                totalCost = totalCost,
                totalPaid = totalPaid,
                remaining = netCost - totalPaid
            )
        } else null

        return AppointmentWithPatient(appt, patient, true, finance)
    }

    private val isRecordingSession = AtomicBoolean(false)
    fun recordSessionPayment(patientId: String, amount: Double) {
        if (!isRecordingSession.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                ledgerEngine.recordPayment(
                    paymentId = IdGenerator.transaction(),
                    patientId = patientId,
                    visitId = null,
                    amount = amount,
                    discount = 0.0,
                    doctorId = "",
                    note = "Payment from Assistant Dashboard",
                    source = TransactionSource.CASH
                )
            } finally {
                isRecordingSession.set(false)
            }
        }
    }

    private val isRecordingQuick = AtomicBoolean(false)
    fun recordQuickPayment(patientId: String, amount: Double, note: String = "Quick Payment", onSuccess: () -> Unit = {}) {
        if (!isRecordingQuick.compareAndSet(false, true)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                recordPaymentUseCase(
                    patientId = patientId,
                    amount = amount,
                    discount = 0.0,
                    note = note.ifBlank { "Quick Payment" },
                    doctorId = "",
                    source = TransactionSource.CASH,
                    visitId = null
                )
                withContext(Dispatchers.Main) {
                    _errorMessage.value = null
                    onSuccess()
                }
            } catch (e: Exception) {
                Log.e("AppointmentsBoardVm", "Failed to record payment: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    _errorMessage.value = e.message ?: "Failed to record payment"
                }
            } finally {
                isRecordingQuick.set(false)
            }
        }
    }

    private fun parseDetails(jsonStr: String, type: ProcedureType): ProcedureDetails = ProcedureDetails.parse(jsonStr, type)

    // Memo methods
    val allMemos: StateFlow<List<MemoEntity>> = memoRepo.allMemosFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun addMemo(content: String) {
        viewModelScope.launch {
            memoRepo.upsertMemo(MemoEntity(content = content))
        }
    }

    fun deleteMemo(id: String) {
        viewModelScope.launch {
            memoRepo.deleteMemo(id)
        }
    }

    // Calendar & Appointment management
    val upcomingAppointments = appointmentRepo.upcomingAppointmentsFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val waitingRoomQueue: StateFlow<List<AppointmentWithPatient>> = activeClinicIdFlow
        .flatMapLatest { cid ->
            combine(
                appointmentRepo.waitingRoomQueueFlow(),
                patientRepo.patientsFlow(cid)
            ) { appts, patients ->
                appts.map { appt ->
                    AppointmentWithPatient(
                        appointment = appt,
                        patient = patients.find { it.id == appt.patientId },
                        hasActiveProcedure = true
                    )
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private fun mapErrorMessage(msg: String): String {
        return when {
            msg.startsWith("STALE_OPEN_VISIT|") -> {
                val parts = msg.split("|")
                val dateMillis = parts.getOrNull(2)?.toLongOrNull() ?: 0L
                val formattedDate = AOFormatter.formatDate(dateMillis)
                String.format(currentAppointmentStrings.error_stale_open_visit, formattedDate)
            }
            msg.contains("MULTIPLE_OPEN_VISITS") -> currentAppointmentStrings.error_multiple_open_visits
            msg.contains("AMBIGUOUS_ARRIVED_APPOINTMENTS") -> currentAppointmentStrings.error_ambiguous_arrived
            msg.contains("PERMISSION_DENIED") -> currentAppointmentStrings.error_permission_denied_visit
            else -> currentAppointmentStrings.error_visit_not_opened
        }
    }

    fun markArrived(appointmentId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val appt = appointmentRepo.getAppointmentByIdOnce(appointmentId) ?: return@launch
                val staleCheck = encounterRepo.checkNoStaleOpenVisit(appt.patientId)
                if (staleCheck is AppResult.Error) {
                    _errorMessage.value = mapErrorMessage(staleCheck.error.message)
                    return@launch
                }
                val now = System.currentTimeMillis()
                appointmentRepo.upsertAppointment(
                    appt.copy(
                        contactStatus = "ARRIVED",
                        arrivedAt = appt.arrivedAt ?: now,
                        updatedAt = now
                    )
                )
                val res = encounterRepo.resolveOrCreateActiveVisit(appt.patientId, appointmentId)
                if (res is AppResult.Error) {
                    _errorMessage.value = mapErrorMessage(res.error.message)
                }
            } catch (e: Exception) {
                Log.e("AppointmentsBoardVm", "Failed to mark arrived: ${e.message}", e)
                _errorMessage.value = e.message ?: currentAppointmentStrings.error_arrive_failed
            }
        }
    }

    data class CloseVisitPrompt(
        val openVisit: VisitEntity,
        val olderPatientName: String,
        val appointmentId: String,
        val isOlderDay: Boolean = false,
        val visitDateStr: String? = null
    )

    private val _closePreviousVisitPrompt = MutableStateFlow<CloseVisitPrompt?>(null)
    val closePreviousVisitPrompt: StateFlow<CloseVisitPrompt?> = _closePreviousVisitPrompt

    fun dismissClosePreviousVisitPrompt() {
        _closePreviousVisitPrompt.value = null
    }

    fun markSeated(appointmentId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val appt = appointmentRepo.getAppointmentByIdOnce(appointmentId)
                if (appt == null) {
                    _errorMessage.value = currentAppointmentStrings.error_seat_failed
                    return@launch
                }
                val openVisits = AppointmentsBoardLogic.openVisits(visitById.value.values)
                    .filter { it.patientId != appt.patientId }

                if (openVisits.isNotEmpty()) {
                    val allApps = appointmentRepo.getAllAppointmentsOnce()
                    val dayStart = AppointmentsBoardLogic.dayStartOf(appt.date)
                    val dayEnd = dayStart + 86_400_000L
                    val seatedPatientIds = allApps.filter { it.date >= dayStart && it.date < dayEnd && it.contactStatus == "SEATED" }
                        .map { it.patientId }
                        .toSet()

                    val seatedOpenVisit = openVisits.find { it.patientId in seatedPatientIds }
                    val sameDayOpenVisit = openVisits.filter {
                        AppointmentsBoardLogic.dayStartOf(it.visitDate) == dayStart
                    }.maxByOrNull { it.visitDate }

                    val targetVisit = seatedOpenVisit ?: sameDayOpenVisit ?: openVisits.maxByOrNull { it.visitDate }

                    if (targetVisit != null) {
                        val patientEntity = patientRepo.getPatientByIdOnce(targetVisit.patientId)
                        val olderName = patientEntity?.name ?: currentAppointmentStrings.unknown_patient
                        val isOlderDay = AppointmentsBoardLogic.dayStartOf(targetVisit.visitDate) != dayStart
                        val visitDateStr = if (isOlderDay) {
                            AppointmentsBoardLogic.visitOpenedLabel(targetVisit.visitDate, dayStart, Locale.getDefault())
                        } else null

                        _closePreviousVisitPrompt.value = CloseVisitPrompt(
                            openVisit = targetVisit,
                            olderPatientName = olderName,
                            appointmentId = appointmentId,
                            isOlderDay = isOlderDay,
                            visitDateStr = visitDateStr
                        )
                    } else {
                        markSeatedInternal(appointmentId)
                    }
                } else {
                    markSeatedInternal(appointmentId)
                }
            } catch (e: Exception) {
                Log.e("AppointmentsBoardVm", "Failed to mark seated check: ${e.message}", e)
                _errorMessage.value = e.message ?: currentAppointmentStrings.error_seat_failed
            }
        }
    }

    fun markSeatedInternal(appointmentId: String) {
        _closePreviousVisitPrompt.value = null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val now = System.currentTimeMillis()
                val appt = appointmentRepo.getAppointmentByIdOnce(appointmentId) ?: return@launch
                val newDate = if (appt.nextStep == "Walk-in" && appt.contactStatus == "ARRIVED") {
                    AppointmentSchedule.floorToMinute(now)
                } else {
                    appt.date
                }
                appointmentRepo.upsertAppointment(
                    appt.copy(
                        contactStatus = "SEATED",
                        arrivedAt = appt.arrivedAt ?: now,
                        seatedAt = now,
                        date = newDate,
                        updatedAt = now
                    )
                )
                val res = encounterRepo.resolveOrCreateActiveVisit(appt.patientId, appointmentId)
                if (res is AppResult.Error) {
                    _errorMessage.value = mapErrorMessage(res.error.message)
                }
            } catch (e: Exception) {
                Log.e("AppointmentsBoardVm", "Failed to mark seated: ${e.message}", e)
                _errorMessage.value = e.message ?: currentAppointmentStrings.error_seat_failed
            }
        }
    }

    fun closePreviousVisitAndSeat(prompt: CloseVisitPrompt) {
        closeVisit(prompt.openVisit.id) { success ->
            if (success) {
                markSeatedInternal(prompt.appointmentId)
            }
        }
    }

    fun leavePreviousVisitOpenAndSeat(prompt: CloseVisitPrompt) {
        markSeatedInternal(prompt.appointmentId)
    }

    fun createWalkinAppointment(patientId: String, patientName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val res = createWalkinAppointmentUseCase(patientId, patientName)
                if (res is AppResult.Error) {
                    _errorMessage.value = mapErrorMessage(res.error.message)
                }
            } catch (e: Exception) {
                Log.e("AppointmentsBoardVm", "Failed to create walkin: ${e.message}", e)
                _errorMessage.value = e.message
            }
        }
    }

    fun deleteAppointment(id: String) {
        viewModelScope.launch {
            appointmentRepo.deleteAppointment(id)
        }
    }

    fun checkClash(startAt: Long, endAt: Long, excludeId: String = "", onResult: (List<AppointmentEntity>) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val list = appointmentRepo.conflictingAppointments(
                AppointmentSchedule.floorToMinute(startAt),
                AppointmentSchedule.floorToMinute(endAt),
                excludeId
            )
            onResult(list)
        }
    }

    fun bookAppointment(
        patientId: String,
        patientName: String,
        startAt: Long,
        durationMinutes: Int,
        procedureId: String?,
        reason: String,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val clinicId = sessionManager.session.value.activeClinicId
                if (clinicId.isBlank()) {
                    _errorMessage.value = currentAppointmentStrings.error_session_not_ready
                    onResult(false)
                    return@launch
                }
                val duration = if (durationMinutes > 0) durationMinutes else AppointmentSchedule.DEFAULT_DURATION_MINUTES
                val newAppt = AppointmentEntity(
                    id = IdGenerator.appointment(),
                    clinicId = clinicId,
                    patientId = patientId,
                    patientName = patientName,
                    date = startAt,
                    durationMinutes = duration,
                    procedureId = procedureId,
                    contactStatus = "PENDING",
                    nextStep = reason,
                    updatedAt = System.currentTimeMillis()
                )
                appointmentRepo.upsertAppointment(newAppt)
                onResult(true)
            } catch (e: Exception) {
                Log.e("AppointmentsBoardVm", "Failed to book appointment: ${e.message}", e)
                _errorMessage.value = e.message ?: currentAppointmentStrings.error_book_failed
                onResult(false)
            }
        }
    }

    fun cancelAppointment(
        appointmentId: String,
        reason: CancelReason,
        note: String = "",
        onResult: (com.aoclinic.ui.screens.appointments.CancelOutcome?) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val appt = appointmentRepo.getAppointmentByIdOnce(appointmentId)
                if (appt == null) {
                    onResult(null)
                    return@launch
                }
                val now = System.currentTimeMillis()
                val trimmedNote = note.trim()
                val updatedNotes = if (trimmedNote.isBlank()) {
                    appt.notes
                } else {
                    if (appt.notes.isBlank()) trimmedNote else "${appt.notes}\n$trimmedNote"
                }
                val cancelledAppt = appt.copy(
                    contactStatus = "CANCELLED",
                    cancelReason = reason.code,
                    notes = updatedNotes,
                    updatedAt = now
                )
                appointmentRepo.upsertAppointment(cancelledAppt)
                val draft = com.aoclinic.ui.screens.appointments.RescheduleDraft(
                    appointmentId = appt.id,
                    patientId = appt.patientId,
                    patientName = appt.patientName,
                    procedureId = appt.procedureId,
                    originalDate = appt.date,
                    durationMinutes = appt.durationMinutes,
                    cancelReasonCode = reason.code
                )
                onResult(com.aoclinic.ui.screens.appointments.CancelOutcome(draft))
            } catch (e: Exception) {
                Log.e("AppointmentsBoardVm", "Failed to cancel appointment: ${e.message}", e)
                _errorMessage.value = e.message ?: currentAppointmentStrings.error_status_failed
                onResult(null)
            }
        }
    }

    fun undoCancel(appointmentId: String, previousStatus: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val appt = appointmentRepo.getAppointmentByIdOnce(appointmentId) ?: return@launch
                val restored = appt.copy(
                    contactStatus = previousStatus,
                    cancelReason = null,
                    updatedAt = System.currentTimeMillis()
                )
                appointmentRepo.upsertAppointment(restored)
            } catch (e: Exception) {
                Log.e("AppointmentsBoardVm", "Failed to undo cancel: ${e.message}", e)
                _errorMessage.value = e.message ?: currentAppointmentStrings.error_status_failed
            }
        }
    }

    fun rescheduleAppointment(
        id: String,
        startAt: Long,
        durationMinutes: Int,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val appt = appointmentRepo.getAppointmentByIdOnce(id)
                if (appt == null) {
                    onResult(false)
                    return@launch
                }
                val duration = if (durationMinutes > 0) durationMinutes else AppointmentSchedule.DEFAULT_DURATION_MINUTES
                val isCancelled = appt.contactStatus == "CANCELLED"
                val updated = appt.copy(
                    date = startAt,
                    durationMinutes = duration,
                    contactStatus = if (isCancelled) "PENDING" else appt.contactStatus,
                    cancelReason = if (isCancelled) null else appt.cancelReason,
                    updatedAt = System.currentTimeMillis()
                )
                appointmentRepo.upsertAppointment(updated)
                onResult(true)
            } catch (e: Exception) {
                Log.e("AppointmentsBoardVm", "Failed to reschedule appointment: ${e.message}", e)
                _errorMessage.value = e.message ?: currentAppointmentStrings.error_reschedule_failed
                onResult(false)
            }
        }
    }

    fun upsertAppointment(appt: AppointmentEntity) {
        viewModelScope.launch {
            appointmentRepo.upsertAppointment(appt)
        }
    }

    fun closeVisit(visitId: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                when (val result = closeVisitUseCase(visitId)) {
                    is AppResult.Success -> {
                        withContext(Dispatchers.Main) {
                            onResult(true)
                        }
                    }
                    is AppResult.Error -> {
                        val msg = result.error.message ?: "Failed to close visit"
                        withContext(Dispatchers.Main) {
                            _errorMessage.value = msg
                            onResult(false)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("AppointmentsBoardVm", "Failed to close visit: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    _errorMessage.value = e.message ?: "Failed to close visit"
                    onResult(false)
                }
            }
        }
    }

    fun getPatientFlow(id: String) = patientRepo.patientFlow(id)
    
    fun allAppointmentsFlow() = appointmentRepo.allAppointmentsFlow()

    fun markAppointmentStatus(appointmentId: String, status: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val appt = appointmentRepo.getAppointmentByIdOnce(appointmentId) ?: return@launch
                appointmentRepo.upsertAppointment(
                    appt.copy(
                        contactStatus = status,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            } catch (e: IllegalStateException) {
                Log.e("AppointmentsBoardVm", "Appointment completion blocked: ${e.message}", e)
                val msg = if (e.message?.contains("CANONICAL_GUARD_VIOLATION") == true) {
                    currentAppointmentStrings.error_status_blocked
                } else {
                    e.message ?: currentAppointmentStrings.error_status_failed
                }
                _errorMessage.value = msg
            } catch (e: Exception) {
                Log.e("AppointmentsBoardVm", "Failed to update appointment status: ${e.message}", e)
                _errorMessage.value = e.message ?: currentAppointmentStrings.error_status_failed
            }
        }
    }

    fun sendReminder(appt: AppointmentEntity) {
        viewModelScope.launch {
            val patient = patientRepo.patientFlow(appt.patientId).first()
            patient?.let { p ->
                val fullDateFormat = SimpleDateFormat("dd MMMM yyyy", Locale.ENGLISH)
                val timeFormat = SimpleDateFormat("h:mm", Locale.ENGLISH)
                val periodFormat = SimpleDateFormat("a", Locale.ENGLISH)
                
                communicationManager.sendAppointmentReminder(
                    p.phone, p.name,
                    fullDateFormat.format(Date(appt.date)),
                    timeFormat.format(Date(appt.date)) + " " + periodFormat.format(Date(appt.date))
                )
            }
        }
    }

    fun getAppointmentsForDay(dateMillis: Long): Flow<List<AppointmentEntity>> {
        val start = Calendar.getInstance().apply {
            timeInMillis = dateMillis
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val end = start + 86400000L
        return appointmentRepo.allAppointmentsFlow().map { list ->
            list.filter { it.date in start until end }
        }
    }
}
