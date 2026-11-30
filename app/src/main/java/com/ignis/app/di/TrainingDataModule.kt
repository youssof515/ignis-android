package com.ignis.app.di

import com.ignis.app.data.remote.SupabaseTrainingDataSource
import com.ignis.app.domain.training.TrainingDataSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Real training numbers from logged workouts; the per-build fallback (sample / empty) is in src/debug and src/release. */
@Module
@InstallIn(SingletonComponent::class)
abstract class TrainingDataModule {
    @Binds
    @Singleton
    abstract fun bindTrainingDataSource(impl: SupabaseTrainingDataSource): TrainingDataSource
}
