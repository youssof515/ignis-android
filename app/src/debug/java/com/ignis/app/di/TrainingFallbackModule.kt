package com.ignis.app.di

import com.ignis.app.data.remote.SupabaseTrainingDataSource
import com.ignis.app.data.sample.SampleTrainingDataSource
import com.ignis.app.domain.training.TrainingDataSource
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Named
import javax.inject.Singleton

/** Debug builds only: until an athlete has logged a workout, the Fire Map shows the fixed sample week. */
@Module
@InstallIn(SingletonComponent::class)
object TrainingFallbackModule {
    @Provides
    @Singleton
    @Named(SupabaseTrainingDataSource.FALLBACK)
    fun provideFallback(sample: SampleTrainingDataSource): TrainingDataSource = sample
}
