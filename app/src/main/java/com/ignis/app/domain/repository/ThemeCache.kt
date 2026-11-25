package com.ignis.app.domain.repository

/**
 * Remembers the last theme variant so a cold start shows the right colors at once (no flash).
 * It is tied to the account it was written for and is cleared on sign-out, so another account never sees it.
 */
interface ThemeCache {
    /** Blocking on purpose: it is read once, before the first frame. */
    fun readBlocking(): String?
    suspend fun write(variantName: String, userId: String?)
    suspend fun clear()
}