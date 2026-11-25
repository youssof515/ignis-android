package com.ignis.app.domain.repository

import com.ignis.app.domain.model.LinkedPerson

/** Failures are `Result.failure(LinkException(linkError))`. */
interface CoachingRepository {
    suspend fun myAthletes(): Result<List<LinkedPerson>>
    suspend fun myCoach(): Result<LinkedPerson?>
    suspend fun createInvite(): Result<String>
    suspend fun acceptInvite(code: String): Result<Unit>
    suspend fun removeLink(otherId: String): Result<Unit>
}