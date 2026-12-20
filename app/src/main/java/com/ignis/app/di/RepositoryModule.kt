package com.ignis.app.di

import com.ignis.app.data.local.DataStoreRoleRepository
import com.ignis.app.data.remote.SupabaseAuthRepository
import com.ignis.app.data.exercise.DataStoreExerciseCache
import com.ignis.app.data.exercise.ExerciseCache
import com.ignis.app.data.exercise.ExerciseRemoteSource
import com.ignis.app.data.exercise.SupabaseExerciseRemoteSource
import com.ignis.app.data.local.DataStoreThemeCache
import com.ignis.app.data.remote.SupabaseAthleteProfileRepository
import com.ignis.app.domain.repository.ThemeCache
import com.ignis.app.data.remote.SupabaseCoachingRepository
import com.ignis.app.data.remote.SupabaseDashboardRepository
import com.ignis.app.domain.repository.DashboardRepository
import com.ignis.app.domain.repository.AthleteProfileRepository
import com.ignis.app.domain.repository.CoachingRepository
import com.ignis.app.domain.repository.AuthRepository
import com.ignis.app.domain.repository.RoleRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    /** Only remembers the role picked on Welcome; the server profile is the source of truth. */
    @Binds
    @Singleton
    abstract fun bindRoleRepository(impl: DataStoreRoleRepository): RoleRepository

    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: SupabaseAuthRepository): AuthRepository

    @Binds
    @Singleton
    abstract fun bindCoachingRepository(impl: SupabaseCoachingRepository): CoachingRepository

    @Binds
    @Singleton
    abstract fun bindAthleteProfileRepository(impl: SupabaseAthleteProfileRepository): AthleteProfileRepository

    @Binds
    @Singleton
    abstract fun bindDashboardRepository(impl: SupabaseDashboardRepository): DashboardRepository

    @Binds
    @Singleton
    abstract fun bindThemeCache(impl: DataStoreThemeCache): ThemeCache

    @Binds
    @Singleton
    abstract fun bindExerciseRemoteSource(impl: SupabaseExerciseRemoteSource): ExerciseRemoteSource

    @Binds
    @Singleton
    abstract fun bindExerciseCache(impl: DataStoreExerciseCache): ExerciseCache

    @Binds
    @Singleton
    abstract fun bindProgramRepository(impl: com.ignis.app.data.remote.RoleGuardedProgramRepository): com.ignis.app.domain.repository.ProgramRepository

    @Binds
    @Singleton
    abstract fun bindWorkoutRepository(impl: com.ignis.app.data.remote.RoleGuardedWorkoutRepository): com.ignis.app.domain.repository.WorkoutRepository

    @Binds
    @Singleton
    abstract fun bindWorkoutDraftStore(impl: com.ignis.app.data.local.DataStoreWorkoutDraftStore): com.ignis.app.domain.repository.WorkoutDraftStore

    @Binds
    @Singleton
    abstract fun bindProgressRepository(impl: com.ignis.app.data.remote.SupabaseProgressRepository): com.ignis.app.domain.repository.ProgressRepository

    @Binds
    @Singleton
    abstract fun bindRecordsCache(impl: com.ignis.app.data.local.DataStoreRecordsCache): com.ignis.app.domain.repository.RecordsCache

    @Binds
    @Singleton
    abstract fun bindNutritionRepository(impl: com.ignis.app.data.remote.SupabaseNutritionRepository): com.ignis.app.domain.repository.NutritionRepository

    @Binds
    @Singleton
    abstract fun bindFoodLogStore(impl: com.ignis.app.data.local.DataStoreFoodLogStore): com.ignis.app.domain.repository.FoodLogStore

    @Binds
    @Singleton
    abstract fun bindScanRepository(impl: com.ignis.app.data.remote.SupabaseScanRepository): com.ignis.app.domain.repository.ScanRepository

    @Binds
    abstract fun bindPhotoCompressor(impl: com.ignis.app.data.scan.AndroidPhotoCompressor): com.ignis.app.domain.scan.PhotoCompressor

    @Binds
    @Singleton
    abstract fun bindNetworkMonitor(impl: com.ignis.app.data.scan.AndroidNetworkMonitor): com.ignis.app.domain.repository.NetworkMonitor
}