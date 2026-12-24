package com.aoclinic.domain.workspace

object LabOrderGate {
    fun creationEnabled(isLoading: Boolean, confirmationPending: Boolean): Boolean = !isLoading && !confirmationPending
    fun confirmationPending(orders: List<*>?): Boolean = !orders.isNullOrEmpty()
}
