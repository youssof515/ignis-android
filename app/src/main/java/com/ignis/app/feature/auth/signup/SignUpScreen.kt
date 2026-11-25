package com.ignis.app.feature.auth.signup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.ui.theme.EmberGradient
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.GlassBorderStrong
import com.ignis.app.ui.theme.GlassSurface
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.core.designsystem.components.GenderCards
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.GlowButton
import com.ignis.app.core.designsystem.components.IgnisBackground
import com.ignis.app.core.designsystem.components.IgnisLinkRow
import com.ignis.app.core.designsystem.components.IgnisTextField
import com.ignis.app.core.designsystem.components.pressFeedback
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.UserRole
import com.ignis.app.ui.theme.toVariant

/** No navigation after success: the root graph reacts to the auth state. */
@Composable
fun SignUpRoute(
    onNavigateToSignIn: () -> Unit,
    viewModel: SignUpViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Live preview: the whole screen (colors and smoke) follows the chosen gender.
    IgnisTheme(variant = uiState.gender.toVariant()) {
    SignUpScreen(
        uiState = uiState,
        onFullNameChange = viewModel::onFullNameChange,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onConfirmPasswordChange = viewModel::onConfirmPasswordChange,
        onRoleSelected = viewModel::onRoleSelected,
        onCreateAccountClick = viewModel::onCreateAccountClick,
        onSignInClick = onNavigateToSignIn,
        onGenderSelected = viewModel::onGenderSelected,
    )
    }
}

@Composable
fun SignUpScreen(
    uiState: SignUpUiState,
    onFullNameChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onRoleSelected: (UserRole) -> Unit,
    onCreateAccountClick: () -> Unit,
    onSignInClick: () -> Unit,
    onGenderSelected: (Gender) -> Unit,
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
        Text(
            text = "CREATE ACCOUNT",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(24.dp))
        IgnisTextField(
            label = "Full name",
            value = uiState.fullName,
            onValueChange = onFullNameChange,
            error = uiState.nameError,
            enabled = !uiState.isLoading,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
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
            enabled = !uiState.isLoading,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        IgnisTextField(
            label = "Confirm password",
            value = uiState.confirmPassword,
            onValueChange = onConfirmPasswordChange,
            error = uiState.confirmError,
            isPassword = true,
            imeAction = ImeAction.Done,
            onImeAction = onCreateAccountClick,
            enabled = !uiState.isLoading,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = "I AM",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        GenderCards(
            selected = uiState.gender,
            onSelect = onGenderSelected,
            error = uiState.genderError,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = "ACCOUNT TYPE",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RoleChip("COACH", uiState.role == UserRole.COACH, { onRoleSelected(UserRole.COACH) }, Modifier.weight(1f))
            RoleChip("ATHLETE", uiState.role == UserRole.ATHLETE, { onRoleSelected(UserRole.ATHLETE) }, Modifier.weight(1f))
        }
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
                    com.ignis.app.core.designsystem.components.OutlineGlassButton("Retry", onClick = onCreateAccountClick, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        GlowButton(
            text = "CREATE ACCOUNT",
            onClick = onCreateAccountClick,
            modifier = Modifier.fillMaxWidth(),
            loading = uiState.isLoading,
        )
        Spacer(Modifier.height(8.dp))
        IgnisLinkRow(prefix = "Already have an account?", linkText = "Sign in", onClick = onSignInClick)
    }
}

@Composable
private fun RoleChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .height(48.dp)
            .pressFeedback(interactionSource)
            .clip(shape)
            .then(
                if (selected) Modifier.background(EmberGradient)
                else Modifier.background(GlassSurface).border(1.dp, GlassBorderStrong, shape),
            )
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505, heightDp = 900)
@Composable
private fun SignUpScreenPreview() {
    IgnisTheme {
        IgnisBackground {
            SignUpScreen(
                uiState = SignUpUiState(fullName = "Alex", emailError = "Enter a valid email", role = UserRole.COACH),
                onFullNameChange = {}, onEmailChange = {}, onPasswordChange = {}, onConfirmPasswordChange = {},
                onRoleSelected = {}, onCreateAccountClick = {}, onSignInClick = {}, onGenderSelected = {},
            )
        }
    }
}