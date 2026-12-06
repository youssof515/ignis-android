package com.ignis.app.di

import com.ignis.app.data.remote.SupabaseTrainingDataSource
import com.ignis.app.data.sample.EmptyTrainingDataSource
import com.ignis.app.domain.training.TrainingDataSource
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Named
import javax.inject.Singleton

/** Release (and benchmark) builds: no sample data; before the first workout everything is ash. */
@Module
@InstallIn(SingletonComponent::class)
object TrainingFallbackModule {
    @Provides
    @Singleton
    @Named(SupabaseTrainingDataSource.FALLBACK)
    fun provideFallback(empty: EmptyTrainingDataSource): TrainingDataSource = empty
}
