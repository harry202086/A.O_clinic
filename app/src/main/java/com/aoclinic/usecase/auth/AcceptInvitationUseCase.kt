package com.aoclinic.usecase.auth

import com.aoclinic.data.repo.BackendAuthorityRepository
import com.aoclinic.domain.AppResult
import javax.inject.Inject

class AcceptInvitationUseCase @Inject constructor(
    private val repository: BackendAuthorityRepository
) {
    suspend operator fun invoke(clinicId: String, invitationId: String): AppResult<Map<String, Any>> {
        return repository.acceptInvitation(clinicId, invitationId)
    }
}
