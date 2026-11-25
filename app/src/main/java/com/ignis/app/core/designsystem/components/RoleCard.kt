package com.ignis.app.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ignis.app.ui.theme.EmberGlow
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedDeep
import com.ignis.app.ui.theme.GlassBorderStrong
import com.ignis.app.ui.theme.GlassSurface
import com.ignis.app.ui.theme.IgnisTheme

private val CardShape = RoundedCornerShape(20.dp)

@Composable
fun RoleCard(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val base = modifier.height(104.dp).pressFeedback(interactionSource)
    val styled = if (selected) {
        base
            .outerGlow(EmberGlow.copy(alpha = 0.6f), 20.dp, 20.dp)
            .clip(CardShape)
            .background(
                Brush.verticalGradient(
                    listOf(EmberRed.copy(alpha = 0.35f), EmberRedDeep.copy(alpha = 0.25f)),
                ),
            )
            .border(1.dp, EmberRed.copy(alpha = 0.7f), CardShape)
    } else {
        base
            .clip(CardShape)
            .background(GlassSurface)
            .border(1.dp, GlassBorderStrong, CardShape)
    }
    Column(
        // No indication: no ripple, hover or focus layer. Press feedback is scale + alpha.
        modifier = styled.selectable(
            selected = selected,
            interactionSource = interactionSource,
            indication = null,
            role = Role.RadioButton,
            onClick = onClick,
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505)
@Composable
private fun RoleCardPreview() {
    IgnisTheme {
        Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RoleCard("COACH", Icons.Outlined.BarChart, selected = true, onClick = {}, modifier = Modifier.weight(1f))
            RoleCard("ATHLETE", Icons.Outlined.Person, selected = false, onClick = {}, modifier = Modifier.weight(1f))
        }
    }
}