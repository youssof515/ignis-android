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
            val library = runCatching { exercises.all().map { it.slug }.toSet() }.getOrNull()
            if (library.isNullOrEmpty()) {
                debugLog { "MEDIA_CHECK skipped: exercise library not available" }
                return@launch
            }
            val female = media.femaleEntries()
            val missing = missingFemaleMedia(female, library) { path -> runCatching { context.assets.open(path).close() }.isSuccess }
            missing.forEach { slug -> debugLog { "MEDIA_MISSING female $slug" } }
            debugLog { "MEDIA_CHECK female: ${female.size} slugs, ${missing.size} missing" }
        }
    }
}