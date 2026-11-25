package com.ignis.app.ui.theme

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.repository.ThemeCache
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

/**
 * Which [IgnisVariant] is active. Signed out or no gender yet -> BLEND, female -> VIOLET, male -> EMBER.
 * The last variant is cached, so the first frame after a cold start already has the right colors.
 */
@HiltViewModel
class ThemeViewModel @Inject constructor(
    observeAuthState: ObserveAuthStateUseCase,
    private val cache: ThemeCache,
) : ViewModel() {

    private val cached: IgnisVariant =
        cache.readBlocking()?.let { name -> IgnisVariant.entries.firstOrNull { it.name == name } } ?: IgnisVariant.BLEND

    private data class Themed(val variant: IgnisVariant, val userId: String?)

    val variant: StateFlow<IgnisVariant> = observeAuthState()
        .mapNotNull { state ->
            when (state) {
                // keep what is on screen (the cached variant) until the session is known
                AuthState.Loading, AuthState.ProfileError -> null
                AuthState.SignedOut -> Themed(IgnisVariant.BLEND, null)
                is AuthState.SignedIn -> Themed(state.profile.gender.toVariant(), state.profile.id)
            }
        }
        .distinctUntilChanged()
        .onEach { if (it.userId == null) cache.clear() else cache.write(it.variant.name, it.userId) }
        .map { it.variant }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, cached)
}