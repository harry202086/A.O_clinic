package com.aoclinic.domain.model.v2

const val CHILD_MAX_AGE_YEARS = 16
const val CHILD_CUTOFF_AGE_YEARS = 16

enum class PatientGender {
    MALE,
    FEMALE
}

enum class PatientAvatarType {
    MAN,
    WOMAN,
    BOY,
    GIRL;

    companion object {
        fun resolve(gender: PatientGender, ageYears: Int, childCutoffAge: Int = CHILD_CUTOFF_AGE_YEARS): PatientAvatarType {
            return when {
                ageYears < childCutoffAge && gender == PatientGender.MALE -> BOY
                ageYears < childCutoffAge && gender == PatientGender.FEMALE -> GIRL
                gender == PatientGender.MALE -> MAN
                else -> WOMAN
            }
        }
    }
}
