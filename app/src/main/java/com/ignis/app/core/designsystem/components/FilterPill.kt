package com.ignis.app.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ignis.app.ui.theme.EmberGradient
import com.ignis.app.ui.theme.GlassBorderStrong
import com.ignis.app.ui.theme.GlassSurface
import com.ignis.app.ui.theme.IgnisTheme

private val PillShape = RoundedCornerShape(50)

/** Text chip for filters and single choices (radio semantics, no hover or ripple layer). */
@Composable
fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    androidx.compose.foundation.layout.Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .pressFeedback(interactionSource)
            .padding(vertical = 6.dp)
            .clip(PillShape)
            .then(
                if (selected) Modifier.background(EmberGradient)
                else Modifier.background(GlassSurface).border(1.dp, GlassBorderStrong, PillShape),
            )
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505)
@Composable
private fun FilterPillPreview() {
    IgnisTheme {
        androidx.compose.foundation.layout.Row(Modifier.padding(16.dp)) {
            FilterPill("All", selected = true, onClick = {})
            FilterPill("Triceps", selected = false, onClick = {})
        }
    }
}