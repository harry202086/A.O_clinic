package com.aoclinic.usecase.auth

import android.util.Log
import com.aoclinic.data.repo.BackendAuthorityRepository
import com.aoclinic.domain.AppResult
import javax.inject.Inject

class CreateInvitationUseCase @Inject constructor(
    private val repository: BackendAuthorityRepository
) {
    suspend operator fun invoke(clinicId: String, role: String, targetEmail: String): AppResult<Map<String, Any>> {
        Log.d("AO_INVITE_TRACE", "CreateInvitationUseCase invoke: clinicId='$clinicId', role='$role', targetEmail='$targetEmail'")
        val res = repository.createInvitation(clinicId, role, targetEmail)
        Log.d("AO_INVITE_TRACE", "CreateInvitationUseCase completed successfully")
        return res
    }
}
