package com.ignis.app.di

import com.ignis.app.BuildConfig
import com.ignis.app.data.sample.EmptyTrainingDataSource
import com.ignis.app.data.sample.SampleTrainingDataSource
import com.ignis.app.domain.training.TrainingDataSource
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object TrainingDataModule {
    @Provides
    @Singleton
    fun provideTrainingDataSource(
        sample: SampleTrainingDataSource,
        empty: EmptyTrainingDataSource,
    ): TrainingDataSource = if (BuildConfig.USE_SAMPLE_TRAINING_DATA) sample else empty
}