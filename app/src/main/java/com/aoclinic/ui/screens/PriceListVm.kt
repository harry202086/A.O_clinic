package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.PriceListEntity
import com.aoclinic.data.repo.PriceListRepository
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.pricing.PriceVariantCatalog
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

    val hiddenPrices: StateFlow<Map<ProcedureType, List<PriceListEntity>>> =
        _clinicId.flatMapLatest { id ->
            if (id.isEmpty()) flowOf(emptyMap())
            else priceRepo.hiddenPriceListFlow(id).map { list ->
                list.filter { row ->
                    val key = row.variant.uppercase()
                    row.price > 0.0 ||
                        PriceVariantCatalog.variantsFor(row.procedureType).any { it.key.uppercase() == key }
                }.groupBy { it.procedureType }
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    fun setClinic(id: String) {
        _clinicId.value = id
        viewModelScope.launch(Dispatchers.IO) {
            priceRepo.seedDefaultPrices(id)
        }
    }

    fun updatePrice(item: PriceListEntity, newPrice: Double) {
        if (!hasOwnerAccess()) return
        viewModelScope.launch {
            priceRepo.upsertPrice(item.copy(
                price = newPrice,
                updatedAt = System.currentTimeMillis()
            ))
        }
    }

    fun addCustomVariant(clinicId: String, type: ProcedureType, name: String) {
        if (!hasOwnerAccess()) return
        viewModelScope.launch {
            val base = PriceVariantCatalog.keyFromName(name)
            val existing = priceRepo.getPricesForProcedure(clinicId, type)
                .map { it.variant.uppercase() }
                .toSet()
            var key = base
            var suffix = 2
            while (key in existing) {
                key = base + "_" + suffix
                suffix++
            }
            priceRepo.upsertPrice(
                PriceListEntity(
                    clinicId = clinicId,
                    procedureType = type,
                    variant = key,
                    label = name,
                    price = 0.0
                )
            )
        }
    }

    fun setVariantActive(item: PriceListEntity, active: Boolean) {
        if (!hasOwnerAccess()) return
        viewModelScope.launch {
            priceRepo.setPriceActive(item.id, active)
        }
    }

    fun deleteVariant(id: String) {
        if (!hasOwnerAccess()) return
        viewModelScope.launch { priceRepo.deletePrice(id) }
    }
}
