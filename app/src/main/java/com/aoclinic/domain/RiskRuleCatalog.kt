package com.aoclinic.domain

import com.aoclinic.data.db.*

data class RuleEvaluationResult(
    val applies: Boolean,
    val riskName: String = "",
    val riskCategory: String = "GENERAL",
    val severity: String = "MODERATE",
    val basisFactReferences: List<String> = emptyList()
)

interface RiskRule {
    val ruleId: String
    val ruleVersion: String
    val riskName: String
    val riskCategory: String
    val defaultSeverity: String

    fun evaluate(
        conditions: List<PatientConditionEntity>,
        medications: List<PatientMedicationEntity>,
        allergies: List<PatientAllergyEntity>
    ): RuleEvaluationResult
}

object AnticoagulantBleedingRiskRule : RiskRule {
    override val ruleId: String = "RULE_BLEEDING_ANTICOAGULANT"
    override val ruleVersion: String = "1.0.0"
    override val riskName: String = "خطر نزيف (مأخرات تججلط/سيولة)"
    override val riskCategory: String = "BLEEDING"
    override val defaultSeverity: String = "HIGH"

    override fun evaluate(
        conditions: List<PatientConditionEntity>,
        medications: List<PatientMedicationEntity>,
        allergies: List<PatientAllergyEntity>
    ): RuleEvaluationResult {
        val activeMeds = medications.filter { it.status == "ACTIVE" && !it.isDeleted }
        val matchingMed = activeMeds.find { med ->
            val name = med.medicationName.lowercase()
            name.contains("warfarin") || name.contains("aspirin") || name.contains("heparin") ||
            name.contains("clopidogrel") || name.contains("rivaroxaban") || name.contains("apixaban") ||
            name.contains("plavix") || name.contains("marevan") || name.contains("sintrom") ||
            name.contains("blood thinner") || name.contains("anticoagulant")
        }

        val matchingCondition = conditions.find { cond ->
            val name = cond.conditionName.lowercase()
            cond.clinicalStatus == "ACTIVE" && !cond.isDeleted && (
                name.contains("bleeding") || name.contains("anticoagulant") || name.contains("hemophilia")
            )
        }

        val refId = matchingMed?.id ?: matchingCondition?.id
        return if (refId != null) {
            RuleEvaluationResult(
                applies = true,
                riskName = riskName,
                riskCategory = riskCategory,
                severity = defaultSeverity,
                basisFactReferences = listOf(refId)
            )
        } else {
            RuleEvaluationResult(applies = false)
        }
    }
}

object PenicillinAllergyRiskRule : RiskRule {
    override val ruleId: String = "RULE_PENICILLIN_ALLERGY"
    override val ruleVersion: String = "1.0.0"
    override val riskName: String = "حساسية بنسلين (Penicillin Allergy)"
    override val riskCategory: String = "ALLERGY"
    override val defaultSeverity: String = "HIGH"

    override fun evaluate(
        conditions: List<PatientConditionEntity>,
        medications: List<PatientMedicationEntity>,
        allergies: List<PatientAllergyEntity>
    ): RuleEvaluationResult {
        val activeAllergies = allergies.filter { it.lifecycleState == "ACTIVE" && !it.isDeleted }
        val matchingAllergy = activeAllergies.find { alg ->
            val allergen = alg.allergen.lowercase()
            allergen.contains("penicillin") || allergen.contains("amoxicillin") ||
            allergen.contains("augmentin") || allergen.contains("hibiotic") || allergen.contains("بنسلين")
        }

        return if (matchingAllergy != null) {
            RuleEvaluationResult(
                applies = true,
                riskName = riskName,
                riskCategory = riskCategory,
                severity = defaultSeverity,
                basisFactReferences = listOf(matchingAllergy.id)
            )
        } else {
            RuleEvaluationResult(applies = false)
        }
    }
}

object UncontrolledDiabetesRiskRule : RiskRule {
    override val ruleId: String = "RULE_UNCONTROLLED_DIABETES"
    override val ruleVersion: String = "1.0.0"
    override val riskName: String = "مريض سكر (Delayed Healing Risk)"
    override val riskCategory: String = "METABOLIC"
    override val defaultSeverity: String = "HIGH"

    override fun evaluate(
        conditions: List<PatientConditionEntity>,
        medications: List<PatientMedicationEntity>,
        allergies: List<PatientAllergyEntity>
    ): RuleEvaluationResult {
        val activeConditions = conditions.filter { it.clinicalStatus == "ACTIVE" && !it.isDeleted }
        val matchingCond = activeConditions.find { cond ->
            val name = cond.conditionName.lowercase()
            name.contains("diabetes") || name.contains("diabetic") || name.contains("سكر") || name.contains("سكري")
        }

        return if (matchingCond != null) {
            RuleEvaluationResult(
                applies = true,
                riskName = riskName,
                riskCategory = riskCategory,
                severity = defaultSeverity,
                basisFactReferences = listOf(matchingCond.id)
            )
        } else {
            RuleEvaluationResult(applies = false)
        }
    }
}

object SevereHypertensionCardiacRiskRule : RiskRule {
    override val ruleId: String = "RULE_HYPERTENSION_CARDIAC"
    override val ruleVersion: String = "1.0.0"
    override val riskName: String = "مريض ضغط/قلب (Anesthesia Alert)"
    override val riskCategory: String = "CARDIAC"
    override val defaultSeverity: String = "HIGH"

    override fun evaluate(
        conditions: List<PatientConditionEntity>,
        medications: List<PatientMedicationEntity>,
        allergies: List<PatientAllergyEntity>
    ): RuleEvaluationResult {
        val activeConditions = conditions.filter { it.clinicalStatus == "ACTIVE" && !it.isDeleted }
        val matchingCond = activeConditions.find { cond ->
            val name = cond.conditionName.lowercase()
            name.contains("hypertension") || name.contains("blood pressure") || name.contains("heart") ||
            name.contains("cardiac") || name.contains("ضغط") || name.contains("قلب")
        }

        return if (matchingCond != null) {
            RuleEvaluationResult(
                applies = true,
                riskName = riskName,
                riskCategory = riskCategory,
                severity = defaultSeverity,
                basisFactReferences = listOf(matchingCond.id)
            )
        } else {
            RuleEvaluationResult(applies = false)
        }
    }
}

object PregnancySafetyRiskRule : RiskRule {
    override val ruleId: String = "RULE_PREGNANCY_SAFETY"
    override val ruleVersion: String = "1.0.0"
    override val riskName: String = "مريضة حامل (Pregnancy Protocol)"
    override val riskCategory: String = "PREGNANCY"
    override val defaultSeverity: String = "HIGH"

    override fun evaluate(
        conditions: List<PatientConditionEntity>,
        medications: List<PatientMedicationEntity>,
        allergies: List<PatientAllergyEntity>
    ): RuleEvaluationResult {
        val activeConditions = conditions.filter { it.clinicalStatus == "ACTIVE" && !it.isDeleted }
        val pregnancyNames = setOf("pregnancy", "pregnant", "حامل", "حبلى", "حمل")
        val matchingCond = activeConditions.find { cond ->
            val name = cond.conditionName.trim().lowercase()
            cond.catalogKey == "pregnancy" || name in pregnancyNames
        }

        return if (matchingCond != null) {
            RuleEvaluationResult(
                applies = true,
                riskName = riskName,
                riskCategory = riskCategory,
                severity = defaultSeverity,
                basisFactReferences = listOf(matchingCond.id)
            )
        } else {
            RuleEvaluationResult(applies = false)
        }
    }
}

object HepatitisLiverDiseaseRiskRule : RiskRule {
    override val ruleId: String = "RULE_HEPATITIS_LIVER"
    override val ruleVersion: String = "1.0.0"
    override val riskName: String = "مريض كبد/فيروس C (Liver Caution)"
    override val riskCategory: String = "HEPATIC"
    override val defaultSeverity: String = "MODERATE"

    override fun evaluate(
        conditions: List<PatientConditionEntity>,
        medications: List<PatientMedicationEntity>,
        allergies: List<PatientAllergyEntity>
    ): RuleEvaluationResult {
        val activeConditions = conditions.filter { it.clinicalStatus == "ACTIVE" && !it.isDeleted }
        val matchingCond = activeConditions.find { cond ->
            val name = cond.conditionName.lowercase()
            name.contains("hepatitis") || name.contains("liver") || name.contains("كبد") || name.contains("فيروس")
        }

        return if (matchingCond != null) {
            RuleEvaluationResult(
                applies = true,
                riskName = riskName,
                riskCategory = riskCategory,
                severity = defaultSeverity,
                basisFactReferences = listOf(matchingCond.id)
            )
        } else {
            RuleEvaluationResult(applies = false)
        }
    }
}

object RiskRuleCatalog {
    val allRules: List<RiskRule> = listOf(
        AnticoagulantBleedingRiskRule,
        PenicillinAllergyRiskRule,
        UncontrolledDiabetesRiskRule,
        SevereHypertensionCardiacRiskRule,
        PregnancySafetyRiskRule,
        HepatitisLiverDiseaseRiskRule
    )
}
