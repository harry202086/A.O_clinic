package com.aoclinic.domain

object SettlementMath {
    fun netCollections(paymentsExWallet: Double, refundsAll: Double): Double = paymentsExWallet - refundsAll
}
