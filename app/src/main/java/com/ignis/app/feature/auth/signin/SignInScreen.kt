package com.ignis.app.feature.auth.signin

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.GlowButton
import com.ignis.app.core.designsystem.components.IgnisBackground
import com.ignis.app.core.designsystem.components.IgnisLinkRow
import com.ignis.app.core.designsystem.components.IgnisTextField

/** No navigation after success: the root graph reacts to the auth state. */
@Composable
fun SignInRoute(
    onNavigateToSignUp: () -> Unit,
    viewModel: SignInViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SignInScreen(
        uiState = uiState,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onSignInClick = viewModel::onSignInClick,
        onCreateAccountClick = onNavigateToSignUp,
    )
}

@Composable
fun SignInScreen(
    uiState: SignInUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onSignInClick: () -> Unit,
    onCreateAccountClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(32.dp))
        Text(
            text = "SIGN IN",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(32.dp))
        IgnisTextField(
            label = "Email",
            value = uiState.email,
            onValueChange = onEmailChange,
            error = uiState.emailError,
            keyboardType = KeyboardType.Email,
            enabled = !uiState.isLoading,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        IgnisTextField(
            label = "Password",
            value = uiState.password,
            onValueChange = onPasswordChange,
            error = uiState.passwordError,
            isPassword = true,
            imeAction = ImeAction.Done,
            onImeAction = onSignInClick,
            enabled = !uiState.isLoading,
            modifier = Modifier.fillMaxWidth(),
        )
        if (uiState.generalError != null) {
            Spacer(Modifier.height(16.dp))
            GlassCard(Modifier.fillMaxWidth(), highlighted = true) {
                Text(
                    text = uiState.generalError,
                    style = MaterialTheme.typography.bodyLarge,
                    color = EmberRedText,
                )
                if (uiState.generalError == com.ignis.app.feature.auth.NO_CONNECTION_MESSAGE) {
                    Spacer(Modifier.height(12.dp))
                    com.ignis.app.core.designsystem.components.OutlineGlassButton("Retry", onClick = onSignInClick, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        GlowButton(
            text = "SIGN IN",
            onClick = onSignInClick,
            modifier = Modifier.fillMaxWidth(),
            loading = uiState.isLoading,
        )
        Spacer(Modifier.height(8.dp))
        IgnisLinkRow(prefix = "New here?", linkText = "Create account", onClick = onCreateAccountClick)
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505, heightDp = 800)
@Composable
private fun SignInScreenPreview() {
    IgnisTheme {
        IgnisBackground {
            SignInScreen(
                uiState = SignInUiState(email = "coach@ignis.app", generalError = "Wrong email or password"),
                onEmailChange = {}, onPasswordChange = {}, onSignInClick = {}, onCreateAccountClick = {},
            )
        }
    }
}