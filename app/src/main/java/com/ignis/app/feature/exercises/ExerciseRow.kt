package com.ignis.app.feature.exercises

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.Pill
import com.ignis.app.core.designsystem.components.outerGlow
import com.ignis.app.core.designsystem.firemap.FlameMeter
import com.ignis.app.domain.model.Exercise
import com.ignis.app.domain.model.Gender
import com.ignis.app.ui.body.BodyThumbnail
import com.ignis.app.ui.body.Crop
import com.ignis.app.ui.theme.AshColor
import com.ignis.app.ui.theme.EmberGlow
import com.ignis.app.ui.theme.EmberRedText

/** A list card: a zoomed body picture, the name, flames, a TOP PICK pill for rank 1, and the focus. */
@Composable
fun ExerciseRow(exercise: Exercise, gender: Gender?, thumbnail: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val top = exercise.isTopPick
    if (com.ignis.app.core.common.PerfSwitches.off("nocard")) {
        Row(modifier.fillMaxWidth().padding(16.dp)) { Text(exercise.name, color = MaterialTheme.colorScheme.onSurface) }
        return
    }
    com.ignis.app.core.designsystem.components.ListCard(
        modifier = modifier
            .fillMaxWidth()
            .then(if (top && !com.ignis.app.core.common.PerfSwitches.off("noglow")) Modifier.outerGlow(EmberGlow.copy(alpha = 0.45f), 14.dp, 20.dp) else Modifier)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        highlighted = top,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val thumbShape = Modifier.size(80.dp, 66.dp).clip(RoundedCornerShape(12.dp))
            // Pictures get their corners rounded inside the decoded bitmap (no clip layer per row).
            val pictureSize = Modifier.size(80.dp, 66.dp)
            if (com.ignis.app.core.common.PerfSwitches.off("nothumb")) {
                androidx.compose.foundation.layout.Spacer(thumbShape)
            } else if (thumbnail != null) {
                // The END picture (or the single one) of the athlete's own body; no picture -> the body drawing.
                ExercisePicture(thumbnail, contentDescription = null, modifier = pictureSize, listSize = androidx.compose.ui.unit.DpSize(80.dp, 66.dp), cornerRadius = 12.dp)
            } else {
                if (gender == Gender.FEMALE) {
                    com.ignis.app.ui.body.SleekFemaleBody(exercise, thumbShape, Crop.TARGETS)
                } else {
                    BodyThumbnail(exercise = exercise, gender = gender, cropTo = Crop.TARGETS, modifier = thumbShape)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = exercise.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!com.ignis.app.core.common.PerfSwitches.off("noflames")) FlameMeter(level = exercise.flames, total = 3, size = 16.dp)
                    if (top) Pill("Top pick")
                }
                if (exercise.focus != null) {
                    Text(
                        text = exercise.focus,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                        color = EmberRedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}