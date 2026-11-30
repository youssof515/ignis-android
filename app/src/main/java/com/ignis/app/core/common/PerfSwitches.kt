package com.ignis.app.core.common

import com.ignis.app.BuildConfig

/**
 * Debug builds only: parts of a screen can be hidden from adb to find what costs frame time
 * (adb shell setprop debug.ignis.perf "nothumb,noheader"), then restart the app. Release builds: always empty.
 */
object PerfSwitches {
    val flags: Set<String> by lazy {
        if (!BuildConfig.DEBUG) return@lazy emptySet()
        runCatching {
            val p = Runtime.getRuntime().exec(arrayOf("getprop", "debug.ignis.perf"))
            p.inputStream.bufferedReader().readText().trim().split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        }.getOrDefault(emptySet())
    }

    fun off(name: String): Boolean = name in flags
}