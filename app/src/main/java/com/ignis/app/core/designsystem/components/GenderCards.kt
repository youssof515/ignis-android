package com.ignis.app.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Female
import androidx.compose.material.icons.outlined.Male
import androidx.compose.material3.Icon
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
import com.ignis.app.domain.model.Gender
import com.ignis.app.ui.theme.ErrorRed
import com.ignis.app.ui.theme.GlassBorderStrong
import com.ignis.app.ui.theme.GlassSurface
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.ui.theme.paletteFor
import com.ignis.app.ui.theme.toVariant

private val CardShape = RoundedCornerShape(20.dp)

/**
 * MALE / FEMALE choice. The selected card glows in THAT gender's own accent (red or violet), whatever
 * theme is active, so the choice previews the colors the account will get.
 */
@Composable
fun GenderCards(
    selected: Gender?,
    onSelect: (Gender) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Gender.entries.forEach { gender ->
                GenderCard(gender, selected == gender, { onSelect(gender) }, Modifier.weight(1f))
            }
        }
        if (error != null) {
            Spacer(Modifier.height(6.dp))
            Text(error, style = MaterialTheme.typography.bodyMedium, color = ErrorRed)
        }
    }
}

@Composable
private fun GenderCard(gender: Gender, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val accent = paletteFor(gender.toVariant()).accent
    val look = if (selected) {
        Modifier
            .outerGlow(accent.copy(alpha = 0.6f), 16.dp, 20.dp)
            .clip(CardShape)
            .background(accent.copy(alpha = 0.18f))
            .border(2.dp, accent, CardShape)
    } else {
        Modifier
            .clip(CardShape)
            .background(GlassSurface)
            .border(1.dp, GlassBorderStrong, CardShape)
    }
    Column(
        modifier = modifier
            .height(96.dp)
            .pressFeedback(interactionSource)
            .then(look)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = if (gender == Gender.MALE) Icons.Outlined.Male else Icons.Outlined.Female,
            contentDescription = null,
            tint = if (selected) accent else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(30.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (gender == Gender.MALE) "MALE" else "FEMALE",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505)
@Composable
private fun GenderCardsPreview() {
    IgnisTheme {
        GenderCards(selected = Gender.FEMALE, onSelect = {}, modifier = Modifier.padding(24.dp))
    }
}