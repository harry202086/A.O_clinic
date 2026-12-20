package com.aoclinic.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "clinic_settings")
data class ClinicSettingsEntity(
    @PrimaryKey val clinicId: String,
    val clinicName: String = "",
    val doctorName: String = "",
    val logoImageUri: String? = null,
    val address: String = "",
    val phone: String = "",
    val email: String = "",
    val specialtyTitle: String = "Specialized Dental Center",
    val taxRegistrationId: String? = null,
    var updatedAt: Long = System.currentTimeMillis()
)
