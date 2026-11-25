package com.ignis.app.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.core.designsystem.components.GlowButton
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.domain.usecase.RefreshProfileUseCase
import com.ignis.app.domain.usecase.SignOutUseCase
import com.ignis.app.ui.theme.TextSecondary
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

@HiltViewModel
class ProfileErrorViewModel @Inject constructor(
    private val refreshProfile: RefreshProfileUseCase,
    private val signOut: SignOutUseCase,
) : ViewModel() {
    fun onRetry() {
        viewModelScope.launch { refreshProfile() }
    }

    fun onSignOut() {
        viewModelScope.launch { signOut() }
    }
}

/** Shown when the signed-in profile could not be loaded or the role is unknown. */
@Composable
fun ProfileErrorRoute(viewModel: ProfileErrorViewModel = hiltViewModel()) {
    ProfileErrorScreen(onRetry = viewModel::onRetry, onSignOut = viewModel::onSignOut)
}

@Composable
fun ProfileErrorScreen(onRetry: () -> Unit, onSignOut: () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("COULD NOT LOAD YOUR ACCOUNT", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
        Text("Check your connection and try again.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary, textAlign = TextAlign.Center)
        GlowButton("RETRY", onClick = onRetry, modifier = Modifier.fillMaxWidth())
        OutlineGlassButton("Sign out", onClick = onSignOut, modifier = Modifier.fillMaxWidth(0.5f))
    }
}