package com.ignis.app.domain.usecase

import com.ignis.app.domain.repository.AuthRepository
import javax.inject.Inject

/** Network failures (e.g. the first DNS lookup after install) are retried with backoff; wrong credentials never are. */
class SignInUseCase @Inject constructor(private val repository: AuthRepository) {
    suspend operator fun invoke(email: String, password: String): Result<Unit> =
        retryResultOnNetwork { repository.signIn(email, password) }
}