package com.ignis.app.data.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.ignis.app.domain.repository.FoodLogUploadScheduler
import com.ignis.app.domain.usecase.FoodLogUploader
import com.ignis.app.domain.usecase.UploadOutcome
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Thin WorkManager wrapper: all the logic is in [FoodLogUploader]. Uploaded -> success, RetryLater -> retry, Rejected -> failure (the rows stay visible as "couldn't sync"). */
@HiltWorker
class FoodLogUploadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val uploader: FoodLogUploader,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val userId = inputData.getString(PendingUploadWorker.KEY_USER_ID) ?: return Result.failure()
        return when (uploader(userId)) {
            UploadOutcome.Uploaded -> Result.success()
            UploadOutcome.RetryLater -> Result.retry()
            UploadOutcome.Rejected -> Result.failure()
        }
    }
}

/** One unique job per client_id (KEEP), only with a network connection, exponential backoff from 30 s. */
@Singleton
class WorkManagerFoodLogUploadScheduler @Inject constructor(
    private val workManager: WorkManager,
) : FoodLogUploadScheduler {
    override fun schedule(userId: String, clientId: String) {
        val request = OneTimeWorkRequestBuilder<FoodLogUploadWorker>()
            .setInputData(workDataOf(PendingUploadWorker.KEY_USER_ID to userId))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, PendingUploadWorker.BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork("upload_food_$clientId", ExistingWorkPolicy.KEEP, request)
    }
}
