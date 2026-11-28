package com.aoclinic.domain

import com.aoclinic.data.db.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DeterministicRiskEvaluator @Inject constructor() {

    fun evaluate(
        conditions: List<PatientConditionEntity>,
        medications: List<PatientMedicationEntity>,
        allergies: List<PatientAllergyEntity>,
        rules: List<RiskRule> = RiskRuleCatalog.allRules
    ): List<Pair<RiskRule, RuleEvaluationResult>> {
        val results = mutableListOf<Pair<RiskRule, RuleEvaluationResult>>()
        for (rule in rules) {
            val eval = rule.evaluate(conditions, medications, allergies)
            if (eval.applies) {
                results.add(Pair(rule, eval))
            }
        }
        return results
    }
}
