package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.repository.AuthRepository
import javax.inject.Inject

class SetGenderUseCase @Inject constructor(private val repository: AuthRepository) {
    suspend operator fun invoke(gender: Gender): Result<Unit> = repository.setGender(gender)
}