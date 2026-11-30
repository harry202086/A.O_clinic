package com.aoclinic.data.db

import androidx.room.*
import com.aoclinic.domain.ProcedureType
import com.aoclinic.system.IdGenerator
import com.google.firebase.firestore.PropertyName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Contextual

enum class TransactionType {
    PAYMENT, DISCOUNT, REFUND, CHARGE, WALLET_WITHDRAWAL, WALLET_DEPOSIT
}

@Serializable
enum class TransactionSource {
    CASH, WALLET, BANK_TRANSFER, VISA, OTHER, UNKNOWN, INSTAPAY, VODAFONE_CASH
}

@Serializable
@Entity(
    tableName = "expenses",
    indices = [Index("clinicId"), Index("date"), Index("patientId"), Index("procedureId"), Index("labOrderId")]
)
data class ExpenseEntity(
    @PrimaryKey val id: String = IdGenerator.expense(),
    val clinicId: String = "",
    val patientId: String? = null,
    val procedureId: String? = null,
    val labOrderId: String? = null,
    val amount: Double = 0.0,
    @ColumnInfo(name = "amountPiastres", defaultValue = "0")
    val amountPiastres: Long = 0,
    val category: String = "General",
    val description: String = "",
    val date: Long = 0,
    val doctorId: String = "",
    val doctorName: String = "",
    var syncStatus: String = "SYNCED",
    var lastModifiedBy: String = "",
    var generation: Int = 0,
    var updatedAt: Long = 0,
    var version: Long = 0,
    var isDeleted: Boolean = false,
    var deletedAt: Long? = null,
    var deletedBy: String? = null,

    val replaySequence: Long = 0,
    val ingestionSequence: Long = 0,

    val logicalClock: Long = 0,
    val sourceDeviceId: String = "",

    val sourceLegacyId: String? = null,
    val reconstructionBatchId: String? = null,
    val reconstructedAt: Long? = null
)

@Serializable
@Entity(tableName = "price_list")
data class PriceListEntity(
    @PrimaryKey val id: String = IdGenerator.price(),
    val clinicId: String = "",
    val procedureType: ProcedureType = ProcedureType.FILLING,
    val variant: String = "DEFAULT",
    val price: Double = 0.0,
    @ColumnInfo(name = "pricePiastres", defaultValue = "0")
    val pricePiastres: Long = 0,
    val label: String = "",

    @get:PropertyName("active")
    @set:PropertyName("active")
    var isActive: Boolean = true,

    var syncStatus: String = "SYNCED",
    var lastModifiedBy: String = "",
    var generation: Int = 0,
    var updatedAt: Long = 0,
    var version: Long = 0,
    var isDeleted: Boolean = false,
    var deletedAt: Long? = null,
    var deletedBy: String? = null,

    val replaySequence: Long = 0,
    val ingestionSequence: Long = 0,

    val logicalClock: Long = 0,
    val sourceDeviceId: String = "",

    val sourceLegacyId: String? = null,
    val reconstructionBatchId: String? = null,
    val reconstructedAt: Long? = null
)

@Serializable
enum class LedgerEntryType {
    CHARGE,      
    PAYMENT,     
    DISCOUNT,    
    REFUND,
    WALLET_IN,
    WALLET_OUT
}

@Serializable
@Entity(
    tableName = "ledger_entries",
    indices = [
        Index("patientId"),
        Index("clinicId"),
        Index("recordId"),
        Index("visitId"),
        Index(value = ["patientId", "date"])
    ]
)
data class LedgerEntry(
    @PrimaryKey val id: String = "",
    val clinicId: String = "",
    val patientId: String = "",
    val visitId: String? = null,
    val recordId: String? = null,
    val type: LedgerEntryType = LedgerEntryType.PAYMENT,
    val amount: Double = 0.0,
    @ColumnInfo(name = "amountPiastres", defaultValue = "0")
    val amountPiastres: Long = 0,
    val source: TransactionSource = TransactionSource.CASH,
    val note: String = "",
    val date: Long = System.currentTimeMillis(),
    val doctorId: String = "",
    val doctorShare: Double = 0.0,
    val labFee: Double = 0.0,
    @ColumnInfo(name = "labFeePiastres", defaultValue = "0")
    val labFeePiastres: Long = 0,

    @get:PropertyName("deleted")
    @set:PropertyName("deleted")
    var isDeleted: Boolean = false,

    val deletedAt: Long? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val version: Long = 1,
    val deviceId: String = ""
)

data class PatientFinance(
    val patientId: String = "",
    val totalCharged: Double = 0.0,
    val totalPaid: Double = 0.0,
    val totalDiscount: Double = 0.0,
    val totalRefund: Double = 0.0,
    val walletBalance: Double = 0.0,
    val debt: Double = 0.0,
    val totalDebt: Double = 0.0,
    val paidCredit: Double = 0.0
)
