package com.ignis.app.data.exercise

import android.content.Context
import com.ignis.app.BuildConfig
import com.ignis.app.core.common.debugLog
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Female slugs whose media is broken: the slug is not in the exercise library, or its START or END file is missing.
 * Pure, for tests.
 */
fun missingFemaleMedia(female: Map<String, MediaPair>, librarySlugs: Set<String>, fileExists: (String) -> Boolean): List<String> =
    female.filter { (slug, pair) ->
        slug !in librarySlugs || pair.start == null || pair.end == null || !fileExists(pair.start) || !fileExists(pair.end)
    }.keys.sorted()

/** Debug builds only: at startup, logs "MEDIA_MISSING female <slug>" for every broken female entry of manifest.json. */
@Singleton
class MediaStartupCheck @Inject constructor(
    @ApplicationContext private val context: Context,
    private val exercises: ExerciseRepository,
    private val media: ExerciseMediaRepository,
) {
    fun runInDebug(scope: CoroutineScope) {
        if (!BuildConfig.DEBUG) return
        scope.launch(Dispatchers.IO) {
            // Before sign-in the library is not readable (RLS) and a fresh install has no cache: try again for ~2 minutes.
            var library: Set<String>? = null
            for (attempt in 1..12) {
                library = runCatching { exercises.all().map { it.slug }.toSet() }.getOrNull()?.takeIf { it.isNotEmpty() }
                if (library != null) break
                kotlinx.coroutines.delay(10_000)
            }
            val slugs = library
            if (slugs == null) {
                debugLog { "MEDIA_CHECK skipped: exercise library not available" }
                return@launch
            }
            val female = media.femaleEntries()
            val missing = missingFemaleMedia(female, slugs) { path -> runCatching { context.assets.open(path).close() }.isSuccess }
            missing.forEach { slug -> debugLog { "MEDIA_MISSING female $slug" } }
            debugLog { "MEDIA_CHECK female: ${female.size} slugs, ${missing.size} missing" }
        }
    }
}