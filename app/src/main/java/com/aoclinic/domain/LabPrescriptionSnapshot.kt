package com.aoclinic.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class LabPrescriptionUnit(
    @SerialName("toothNumber") val toothNumber: Int,
    @SerialName("role") val role: UnitRole = UnitRole.ABUTMENT
)

@Serializable
sealed class LabPrescriptionSnapshot {
    abstract val workType: String
    abstract val unitsCount: Int
    abstract val toothNumbers: String
    abstract val shade: String
    abstract val notes: String

    @Serializable
    @SerialName("crown")
    data class Crown(
        override val workType: String,
        override val unitsCount: Int,
        override val toothNumbers: String,
        override val shade: String,
        val material: ProsthoMaterial,
        override val notes: String = ""
    ) : LabPrescriptionSnapshot()

    @Serializable
    @SerialName("bridge")
    data class Bridge(
        override val workType: String,
        override val unitsCount: Int,
        override val toothNumbers: String,
        override val shade: String,
        val material: ProsthoMaterial,
        val units: List<LabPrescriptionUnit>,
        val ponticDesign: String = "",
        override val notes: String = ""
    ) : LabPrescriptionSnapshot()

    @Serializable
    @SerialName("veneer")
    data class Veneer(
        override val workType: String,
        override val unitsCount: Int,
        override val toothNumbers: String,
        override val shade: String,
        val material: ProsthoMaterial,
        override val notes: String = ""
    ) : LabPrescriptionSnapshot()

    @Serializable
    @SerialName("complete_denture")
    data class CompleteDenture(
        override val workType: String,
        override val unitsCount: Int,
        override val toothNumbers: String,
        override val shade: String,
        val arch: String,
        val material: ProsthoMaterial = ProsthoMaterial.ACRYLIC,
        override val notes: String = ""
    ) : LabPrescriptionSnapshot()

    @Serializable
    @SerialName("rpd")
    data class Rpd(
        override val workType: String,
        override val unitsCount: Int,
        override val toothNumbers: String,
        override val shade: String,
        val missingTeeth: List<Int>,
        val frameworkMaterial: String,
        val kennedyClass: String = "",
        val restTeeth: List<Int> = emptyList(),
        val clasps: List<Int> = emptyList(),
        override val notes: String = ""
    ) : LabPrescriptionSnapshot()
}
