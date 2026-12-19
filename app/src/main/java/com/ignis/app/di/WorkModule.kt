package com.ignis.app.di

import android.content.Context
import androidx.work.WorkManager
import com.ignis.app.data.work.WorkManagerPendingUploadScheduler
import com.ignis.app.domain.repository.PendingUploadScheduler
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object WorkModule {
    @Provides
    @Singleton
    fun provideWorkManager(@ApplicationContext context: Context): WorkManager = WorkManager.getInstance(context)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class WorkBindingsModule {
    @Binds
    @Singleton
    abstract fun bindPendingUploadScheduler(impl: WorkManagerPendingUploadScheduler): PendingUploadScheduler

    @Binds
    @Singleton
    abstract fun bindFoodLogUploadScheduler(impl: com.ignis.app.data.work.WorkManagerFoodLogUploadScheduler): com.ignis.app.domain.repository.FoodLogUploadScheduler
}
