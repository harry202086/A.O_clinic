package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.PriceListEntity
import com.aoclinic.data.repo.PriceListRepository
import com.aoclinic.domain.ProcedureType
import com.aoclinic.system.AccessPolicy
import com.aoclinic.system.AuthManager
import com.aoclinic.system.Capability
import com.aoclinic.system.SessionManager
import com.aoclinic.system.UserProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PriceListVm @Inject constructor(
    private val priceRepo: PriceListRepository,
    val authManager: AuthManager,
    private val sessionManager: SessionManager,
    private val accessPolicy: AccessPolicy
) : ViewModel() {

    val userProfile: StateFlow<UserProfile?> = authManager.userProfile

    private val _clinicId = MutableStateFlow("")

    val canManagePrices: StateFlow<Boolean> = sessionManager.session.map {
        accessPolicy.can(Capability.PRICE_LIST_MANAGE, it)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun hasOwnerAccess(): Boolean = accessPolicy.can(Capability.PRICE_LIST_MANAGE, sessionManager.session.value)

    val groupedPrices: StateFlow<Map<ProcedureType, List<PriceListEntity>>> =
        _clinicId.flatMapLatest { id ->
            if (id.isEmpty()) flowOf(emptyMap())
            else priceRepo.priceListFlow(id).map { list ->
                list.groupBy { it.procedureType }
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    fun setClinic(id: String) {
        _clinicId.value = id
        viewModelScope.launch(Dispatchers.IO) {
            priceRepo.seedDefaultPrices(id)
        }
    }

    fun updatePrice(item: PriceListEntity, newPrice: Double, newLabel: String) {
        if (!hasOwnerAccess()) return
        viewModelScope.launch {
            priceRepo.upsertPrice(item.copy(
                price = newPrice,
                label = newLabel,
                updatedAt = System.currentTimeMillis()
            ))
        }
    }

    fun addVariant(clinicId: String, type: ProcedureType, variant: String, label: String, price: Double) {
        if (!hasOwnerAccess()) return
        viewModelScope.launch {
            priceRepo.upsertPrice(PriceListEntity(
                clinicId = clinicId,
                procedureType = type,
                variant = variant,
                label = label,
                price = price
            ))
        }
    }

    fun deleteVariant(id: String) {
        if (!hasOwnerAccess()) return
        viewModelScope.launch { priceRepo.deletePrice(id) }
    }
}
