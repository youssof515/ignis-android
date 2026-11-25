package com.ignis.app.domain.repository

import com.ignis.app.domain.model.AthleteSummary

interface DashboardRepository {
    suspend fun coachDashboard(): Result<List<AthleteSummary>>
}