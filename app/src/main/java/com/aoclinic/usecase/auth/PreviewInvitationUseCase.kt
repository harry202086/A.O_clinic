package com.aoclinic.usecase.auth

import com.aoclinic.data.repo.BackendAuthorityRepository
import com.aoclinic.data.repo.InvitationPreviewModel
import com.aoclinic.domain.AppResult
import javax.inject.Inject

class PreviewInvitationUseCase @Inject constructor(
    private val repository: BackendAuthorityRepository
) {
    suspend operator fun invoke(clinicId: String, invitationId: String): AppResult<InvitationPreviewModel> {
        return repository.previewInvitation(clinicId, invitationId)
    }
}
