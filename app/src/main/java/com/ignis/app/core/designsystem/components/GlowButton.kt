package com.ignis.app.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ignis.app.ui.theme.EmberGlow
import com.ignis.app.ui.theme.EmberGradient
import com.ignis.app.ui.theme.IgnisTheme

private val ButtonShape = RoundedCornerShape(16.dp)

@Composable
fun GlowButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .height(56.dp)
            .pressFeedback(interactionSource, enabled)
            .then(
                if (enabled) {
                    Modifier.shadow(20.dp, ButtonShape, ambientColor = EmberGlow, spotColor = EmberGlow)
                } else {
                    Modifier
                },
            )
            .clip(ButtonShape)
            .background(EmberGradient)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled && !loading,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp,
                )
            }
            if (leadingIcon != null) {
                androidx.compose.material3.Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onPrimary)
            }
            Text(
                text = text.uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505)
@Composable
private fun GlowButtonPreview() {
    IgnisTheme {
        Box(Modifier.padding(24.dp)) {
            GlowButton("Get started", onClick = {}, modifier = Modifier.fillMaxWidthCompat())
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505)
@Composable
private fun GlowButtonDisabledPreview() {
    IgnisTheme {
        Box(Modifier.padding(24.dp)) {
            GlowButton("Get started", onClick = {}, enabled = false, modifier = Modifier.fillMaxWidthCompat())
        }
    }
}

private fun Modifier.fillMaxWidthCompat(): Modifier = this.then(Modifier.defaultMinSize(minWidth = 280.dp))