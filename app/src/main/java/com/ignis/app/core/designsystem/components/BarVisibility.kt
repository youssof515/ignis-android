package com.ignis.app.core.designsystem.components

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * A screen inside a tab shell sets this to true to hide the bottom tab bar (the full-screen rest screen) and back to
 * false when it goes away. null outside a shell that supports it.
 */
val LocalBottomBarHidden = staticCompositionLocalOf<MutableState<Boolean>?> { null }
