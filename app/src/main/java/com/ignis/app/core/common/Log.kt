package com.ignis.app.core.common

import android.util.Log
import com.ignis.app.BuildConfig

const val LOG_TAG = "IGNIS"

/**
 * Debug-only log: role, gender, user ids and server messages (which can contain ids in URLs) are printed only
 * when BuildConfig.DEBUG is true. Release builds print nothing from here.
 */
fun debugLog(message: () -> String) {
    if (BuildConfig.DEBUG) runCatching { Log.i(LOG_TAG, message()) }
}

/** A warning that is safe in release: always the error class; the message and stack trace only in debug builds. */
fun safeWarn(what: String, e: Throwable) {
    runCatching {
        if (BuildConfig.DEBUG) Log.w(LOG_TAG, "$what: ${e::class.simpleName}: ${e.message}", e)
        else Log.w(LOG_TAG, "$what: ${e::class.simpleName}")
    }
}