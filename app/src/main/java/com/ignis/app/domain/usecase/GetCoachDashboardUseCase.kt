package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.AthleteSummary
import com.ignis.app.domain.repository.DashboardRepository
import javax.inject.Inject

class GetCoachDashboardUseCase @Inject constructor(private val repository: DashboardRepository) {
    suspend operator fun invoke(): Result<List<AthleteSummary>> = repository.coachDashboard()
}