package com.ignis.app.data.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.ignis.app.domain.repository.PendingUploadScheduler
import com.ignis.app.domain.usecase.PendingUploader
import com.ignis.app.domain.usecase.UploadOutcome
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Thin WorkManager wrapper: all the logic is in [PendingUploader]. Uploaded -> success, RetryLater -> retry, Rejected -> failure. */
@HiltWorker
class PendingUploadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val uploader: PendingUploader,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val userId = inputData.getString(KEY_USER_ID) ?: return Result.failure()
        return when (uploader(userId)) {
            UploadOutcome.Uploaded -> Result.success()
            UploadOutcome.RetryLater -> Result.retry()
            UploadOutcome.Rejected -> Result.failure()
        }
    }

    companion object {
        const val KEY_USER_ID = "user_id"
        const val BACKOFF_SECONDS = 30L
    }
}

/** One unique job per client_id (KEEP: scheduling again never doubles it), only when the network is connected. */
@Singleton
class WorkManagerPendingUploadScheduler @Inject constructor(
    private val workManager: WorkManager,
) : PendingUploadScheduler {
    override fun schedule(userId: String, clientId: String) {
        val request = OneTimeWorkRequestBuilder<PendingUploadWorker>()
            .setInputData(workDataOf(PendingUploadWorker.KEY_USER_ID to userId))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, PendingUploadWorker.BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork("upload_workout_$clientId", ExistingWorkPolicy.KEEP, request)
    }
}
