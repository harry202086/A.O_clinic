package com.aoclinic.domain

import com.aoclinic.data.db.PatientMedicationEntity

enum class MedicalHistorySection { ALLERGY, CONDITION, MEDICATION }

enum class MedicalHistoryAllergyType { DRUG, FOOD, ENVIRONMENT, OTHER }

data class MedicalHistoryItem(
    val key: String,
    val labelAr: String,
    val labelEn: String,
    val section: MedicalHistorySection,
    val allergyType: MedicalHistoryAllergyType? = null
)

/**
 * Current means ACTIVE or ON_HOLD, because a held medication is still prescribed and still matters to the risk evaluator;
 * STOPPED and INACTIVE are not current.
 */
fun isMedicationCurrent(med: PatientMedicationEntity): Boolean {
    return med.status == "ACTIVE" || med.status == "ON_HOLD"
}

object MedicalHistoryCatalog {
    val items: List<MedicalHistoryItem> = listOf(
        // ALLERGY
        MedicalHistoryItem("penicillin", "بنسلين", "Penicillin", MedicalHistorySection.ALLERGY, MedicalHistoryAllergyType.DRUG),
        MedicalHistoryItem("amoxicillin", "أموكسيسيلين", "Amoxicillin", MedicalHistorySection.ALLERGY, MedicalHistoryAllergyType.DRUG),
        MedicalHistoryItem("sulfa_drugs", "أدوية السلفا", "Sulfa drugs", MedicalHistorySection.ALLERGY, MedicalHistoryAllergyType.DRUG),
        MedicalHistoryItem("aspirin", "أسبرين", "Aspirin", MedicalHistorySection.ALLERGY, MedicalHistoryAllergyType.DRUG),
        MedicalHistoryItem("ibuprofen_nsaids", "إيبوبروفين ومسكنات NSAIDs", "Ibuprofen & NSAIDs", MedicalHistorySection.ALLERGY, MedicalHistoryAllergyType.DRUG),
        MedicalHistoryItem("paracetamol", "باراسيتامول", "Paracetamol", MedicalHistorySection.ALLERGY, MedicalHistoryAllergyType.DRUG),
        MedicalHistoryItem("codeine", "كودايين", "Codeine", MedicalHistorySection.ALLERGY, MedicalHistoryAllergyType.DRUG),
        MedicalHistoryItem("anesthesia", "مخدر موضعي / تخدير", "Anesthesia", MedicalHistorySection.ALLERGY, MedicalHistoryAllergyType.DRUG),
        MedicalHistoryItem("latex", "لاتكس", "Latex", MedicalHistorySection.ALLERGY, MedicalHistoryAllergyType.ENVIRONMENT),
        MedicalHistoryItem("iodine_contrast", "يود وصبغات الأشعة", "Iodine & Contrast", MedicalHistorySection.ALLERGY, MedicalHistoryAllergyType.ENVIRONMENT),
        MedicalHistoryItem("eggs", "بيض", "Eggs", MedicalHistorySection.ALLERGY, MedicalHistoryAllergyType.FOOD),
        MedicalHistoryItem("nuts", "مكسرات", "Nuts", MedicalHistorySection.ALLERGY, MedicalHistoryAllergyType.FOOD),
        MedicalHistoryItem("shellfish", "مأكولات بحرية", "Shellfish", MedicalHistorySection.ALLERGY, MedicalHistoryAllergyType.FOOD),

        // CONDITION
        MedicalHistoryItem("diabetes", "سكري", "Diabetes", MedicalHistorySection.CONDITION),
        MedicalHistoryItem("hypertension", "ضغط الدم المرتفع", "Hypertension", MedicalHistorySection.CONDITION),
        MedicalHistoryItem("heart_disease", "أمراض القلب", "Heart disease", MedicalHistorySection.CONDITION),
        MedicalHistoryItem("asthma", "ربو", "Asthma", MedicalHistorySection.CONDITION),
        MedicalHistoryItem("hepatitis_b", "التهاب كبدي B", "Hepatitis B", MedicalHistorySection.CONDITION),
        MedicalHistoryItem("hepatitis_c", "التهاب كبدي C", "Hepatitis C", MedicalHistorySection.CONDITION),
        MedicalHistoryItem("kidney_disease", "أمراض الكلى", "Kidney disease", MedicalHistorySection.CONDITION),
        MedicalHistoryItem("thyroid_disease", "أمراض الغدة الدرقية", "Thyroid disease", MedicalHistorySection.CONDITION),
        MedicalHistoryItem("epilepsy", "صرع", "Epilepsy", MedicalHistorySection.CONDITION),
        MedicalHistoryItem("blood_disorders", "أمراض وتجلط الدم", "Blood disorders", MedicalHistorySection.CONDITION),
        MedicalHistoryItem("pregnancy", "حمل", "Pregnancy", MedicalHistorySection.CONDITION),
        MedicalHistoryItem("immune_disease", "أمراض المناعة", "Immune disease", MedicalHistorySection.CONDITION),

        // MEDICATION
        MedicalHistoryItem("blood_thinners", "أدوية السيولة", "Blood thinners", MedicalHistorySection.MEDICATION),
        MedicalHistoryItem("beta_blockers", "مثبطات بيتا", "Beta blockers", MedicalHistorySection.MEDICATION),
        MedicalHistoryItem("insulin", "إنسولين", "Insulin", MedicalHistorySection.MEDICATION),
        MedicalHistoryItem("metformin", "سيدوفاج / ميتفورمين", "Metformin", MedicalHistorySection.MEDICATION),
        MedicalHistoryItem("corticosteroids", "كورتيزون", "Corticosteroids", MedicalHistorySection.MEDICATION),
        MedicalHistoryItem("thyroid_medication", "أدوية الغدة الدرقية", "Thyroid medication", MedicalHistorySection.MEDICATION),
        MedicalHistoryItem("anticonvulsants", "أدوية الصرع والتشنجات", "Anticonvulsants", MedicalHistorySection.MEDICATION),
        MedicalHistoryItem("immunosuppressants", "مثبطات المناعة", "Immunosuppressants", MedicalHistorySection.MEDICATION),
        MedicalHistoryItem("antibiotics", "مضادات حيوية", "Antibiotics", MedicalHistorySection.MEDICATION)
    )

    fun itemsForSection(section: MedicalHistorySection): List<MedicalHistoryItem> =
        items.filter { it.section == section }
}
