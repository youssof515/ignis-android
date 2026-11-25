package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.repository.AuthRepository
import javax.inject.Inject

/** Network failures are retried with backoff; "email already used" and other answers from the server are not. */
class SignUpUseCase @Inject constructor(private val repository: AuthRepository) {
    suspend operator fun invoke(fullName: String, email: String, password: String, role: UserRole, gender: Gender): Result<Unit> =
        retryResultOnNetwork { repository.signUp(fullName, email, password, role, gender) }
}