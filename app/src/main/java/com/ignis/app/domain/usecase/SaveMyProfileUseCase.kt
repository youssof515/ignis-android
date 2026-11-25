package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.AthleteProfile
import com.ignis.app.domain.repository.AthleteProfileRepository
import javax.inject.Inject

class SaveMyProfileUseCase @Inject constructor(private val repository: AthleteProfileRepository) {
    suspend operator fun invoke(profile: AthleteProfile): Result<Unit> = repository.saveMyProfile(profile)
}
