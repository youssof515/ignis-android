package com.ignis.app.feature.welcome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ignis.app.core.designsystem.components.BrandMark
import com.ignis.app.core.designsystem.components.GlowButton
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.ui.theme.IgnisVariant
import com.ignis.app.ui.theme.TextMuted
import com.ignis.app.ui.theme.TextSecondary

/** The home of signed-out users. It always uses the BLEND colors (red + violet mixed). */
@Composable
fun WelcomeRoute(onCreateAccount: () -> Unit, onSignIn: () -> Unit) {
    WelcomeScreen(onCreateAccount = onCreateAccount, onSignIn = onSignIn)
}

@Composable
fun WelcomeScreen(onCreateAccount: () -> Unit, onSignIn: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        BrandMark()
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Train smarter. Coach closer.",
            style = MaterialTheme.typography.bodyLarge,
            color = TextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.weight(1.2f))
        GlowButton("CREATE ACCOUNT", onClick = onCreateAccount, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        OutlineGlassButton("SIGN IN", onClick = onSignIn, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Your colors switch to red or violet after you sign up.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(32.dp))
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505, heightDp = 800)
@Composable
private fun WelcomePreview() {
    IgnisTheme(IgnisVariant.BLEND) { WelcomeScreen({}, {}) }
}