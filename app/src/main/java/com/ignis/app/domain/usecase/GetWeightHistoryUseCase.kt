package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.WeightEntry
import com.ignis.app.domain.repository.AthleteProfileRepository
import javax.inject.Inject

class GetWeightHistoryUseCase @Inject constructor(private val repository: AthleteProfileRepository) {
    suspend operator fun invoke(athleteId: String, days: Int): Result<List<WeightEntry>> = repository.weightHistory(athleteId, days)
}
