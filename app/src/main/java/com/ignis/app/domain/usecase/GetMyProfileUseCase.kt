package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.AthleteProfile
import com.ignis.app.domain.repository.AthleteProfileRepository
import javax.inject.Inject

class GetMyProfileUseCase @Inject constructor(private val repository: AthleteProfileRepository) {
    suspend operator fun invoke(): Result<AthleteProfile?> = repository.myProfile()
}
