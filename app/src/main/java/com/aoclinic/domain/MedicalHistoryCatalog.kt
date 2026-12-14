package com.aoclinic.domain

enum class MedicalHistorySection { ALLERGY, CONDITION, MEDICATION }

data class MedicalHistoryItem(
    val key: String,
    val labelAr: String,
    val labelEn: String,
    val section: MedicalHistorySection
)

object MedicalHistoryCatalog {
    val items: List<MedicalHistoryItem> = listOf(
        // ALLERGY
        MedicalHistoryItem("penicillin", "بنسلين", "Penicillin", MedicalHistorySection.ALLERGY),
        MedicalHistoryItem("amoxicillin", "أموكسيسيلين", "Amoxicillin", MedicalHistorySection.ALLERGY),
        MedicalHistoryItem("sulfa_drugs", "أدوية السلفا", "Sulfa drugs", MedicalHistorySection.ALLERGY),
        MedicalHistoryItem("aspirin", "أسبرين", "Aspirin", MedicalHistorySection.ALLERGY),
        MedicalHistoryItem("ibuprofen_nsaids", "إيبوبروفين ومسكنات NSAIDs", "Ibuprofen & NSAIDs", MedicalHistorySection.ALLERGY),
        MedicalHistoryItem("paracetamol", "باراسيتامول", "Paracetamol", MedicalHistorySection.ALLERGY),
        MedicalHistoryItem("codeine", "كودايين", "Codeine", MedicalHistorySection.ALLERGY),
        MedicalHistoryItem("anesthesia", "مخدر موضعي / تخدير", "Anesthesia", MedicalHistorySection.ALLERGY),
        MedicalHistoryItem("latex", "لاتكس", "Latex", MedicalHistorySection.ALLERGY),
        MedicalHistoryItem("iodine_contrast", "يود وصبغات الأشعة", "Iodine & Contrast", MedicalHistorySection.ALLERGY),
        MedicalHistoryItem("eggs", "بيض", "Eggs", MedicalHistorySection.ALLERGY),
        MedicalHistoryItem("nuts", "مكسرات", "Nuts", MedicalHistorySection.ALLERGY),
        MedicalHistoryItem("shellfish", "مأكولات بحرية", "Shellfish", MedicalHistorySection.ALLERGY),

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
