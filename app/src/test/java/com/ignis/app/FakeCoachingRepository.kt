package com.ignis.app

import com.ignis.app.domain.model.LinkedPerson
import com.ignis.app.domain.repository.CoachingRepository

class FakeCoachingRepository : CoachingRepository {
    var athletes: Result<List<LinkedPerson>> = Result.success(emptyList())
    var coach: Result<LinkedPerson?> = Result.success(null)
    var invite: Result<String> = Result.success("A7F2K9")
    var acceptResult: suspend (String) -> Result<Unit> = { Result.success(Unit) }
    var removeResult: Result<Unit> = Result.success(Unit)

    var acceptedCodes = mutableListOf<String>()
    var removedIds = mutableListOf<String>()

    override suspend fun myAthletes() = athletes
    override suspend fun myCoach() = coach
    override suspend fun createInvite() = invite
    override suspend fun acceptInvite(code: String): Result<Unit> {
        acceptedCodes += code
        return acceptResult(code)
    }
    override suspend fun removeLink(otherId: String): Result<Unit> {
        removedIds += otherId
        return removeResult
    }
}