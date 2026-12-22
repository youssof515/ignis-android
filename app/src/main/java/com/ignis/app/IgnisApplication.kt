package com.ignis.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.ignis.app.data.scan.ScanCameraFiles
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/** WorkManager starts on demand with the Hilt worker factory (its default initializer is removed in the manifest). */
@HiltAndroidApp
class IgnisApplication : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        // Food scanner photos abandoned for more than an hour (onCleared never ran: app killed). Off the main thread.
        Thread({ runCatching { ScanCameraFiles.clearStale(this) } }, "scan-photo-cleanup").start()
    }
}
