package com.ignis.app

import com.ignis.app.domain.model.AthleteSummary
import com.ignis.app.domain.repository.DashboardRepository

class FakeDashboardRepository : DashboardRepository {
    var result: Result<List<AthleteSummary>> = Result.success(emptyList())
    var calls = 0

    override suspend fun coachDashboard(): Result<List<AthleteSummary>> {
        calls++
        return result
    }
}