package com.ignis.app.feature.exercises

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ignis.app.core.designsystem.firemap.isReducedMotion
import com.ignis.app.data.exercise.MediaPair
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.GlassBorder
import com.ignis.app.ui.theme.GlassSurface
import com.ignis.app.ui.theme.TextMuted
import kotlinx.coroutines.delay

private const val FRAME_MS = 1200L

/** Puts an assets picture in Coil's memory cache before it is shown. */
fun preloadExercisePicture(context: android.content.Context, path: String) {
    coil.Coil.imageLoader(context).enqueue(coil.request.ImageRequest.Builder(context).data("file:///android_asset/$path").build())
}

/** A picture from the assets folder (for example `exercise_media/male/dumbbell_curl_end.webp`). Never recoloured or edited. */
@Composable
fun ExercisePicture(
    path: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    scale: ContentScale = ContentScale.Crop,
    /** Lists pass the row's size: Coil decodes at that size (inexact) and never crossfades. */
    listSize: androidx.compose.ui.unit.DpSize? = null,
    /** Rounded inside the bitmap (Coil transformation) instead of a clip layer. Lists only. */
    cornerRadius: androidx.compose.ui.unit.Dp? = null,
) {
    val context = LocalContext.current
    val px = listSize?.let { with(androidx.compose.ui.platform.LocalDensity.current) { it.width.roundToPx() to it.height.roundToPx() } }
    val cornerPx = cornerRadius?.let { with(androidx.compose.ui.platform.LocalDensity.current) { it.toPx() } }
    val request = androidx.compose.runtime.remember(path, px, cornerPx) {
        coil.request.ImageRequest.Builder(context)
            .data("file:///android_asset/$path")
            .apply { if (px != null) size(px.first, px.second).precision(coil.size.Precision.INEXACT).crossfade(false) }
            // Rounded corners need the exact row size (centre-cropped first), otherwise the crop would cut the corners off.
            .apply { if (cornerPx != null) precision(coil.size.Precision.EXACT).transformations(coil.transform.RoundedCornersTransformation(cornerPx)) }
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = scale,
        modifier = modifier,
    )
}

/**
 * The MOVE PANEL: START and END side by side with an arrow. A tap starts a 1.2 s crossfade loop between the two
 * (off by default; not offered when the device asks for reduced motion). A single picture is shown centred.
 */
@Composable
fun MovePanel(
    media: MediaPair,
    name: String,
    modifier: Modifier = Modifier,
    /** How long each picture stays fully visible, and the crossfade between them. Female (9H): 1.2 s + 400 ms. */
    holdMs: Long = FRAME_MS / 2,
    fadeMs: Int = FRAME_MS.toInt() / 2,
) {
    val shape = RoundedCornerShape(24.dp)
    val reduced = isReducedMotion(LocalContext.current)
    var looping by remember { mutableStateOf(false) }
    var showEnd by remember { mutableStateOf(false) }
    LaunchedEffect(looping) {
        showEnd = false
        while (looping) {
            delay(holdMs)
            showEnd = !showEnd
            delay(fadeMs.toLong())
        }
    }
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(GlassSurface)
            .border(1.dp, GlassBorder, shape)
            .then(
                if (media.hasPair && !reduced) {
                    Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button) {
                        looping = !looping
                    }
                } else Modifier,
            )
            .padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            media.single != null && !media.hasPair ->
                ExercisePicture(media.single, name, Modifier.fillMaxWidth().height(220.dp), ContentScale.Fit)
            looping -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Crossfade(showEnd, animationSpec = tween(fadeMs), label = "move") { end ->
                    ExercisePicture((if (end) media.end else media.start).orEmpty(), name, Modifier.fillMaxWidth().height(220.dp), ContentScale.Fit)
                }
                PositionLabel(if (showEnd) "END" else "START", highlighted = showEnd)
            }
            else -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    ExercisePicture(media.start.orEmpty(), "$name, start position", Modifier.fillMaxWidth().height(200.dp), ContentScale.Fit)
                    PositionLabel("START", highlighted = false)
                }
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = EmberRed, modifier = Modifier.size(22.dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    ExercisePicture(media.end.orEmpty(), "$name, end position", Modifier.fillMaxWidth().height(200.dp), ContentScale.Fit)
                    PositionLabel("END", highlighted = true)
                }
            }
        }
    }
}

@Composable
private fun PositionLabel(text: String, highlighted: Boolean) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
        color = if (highlighted) EmberRedText else TextMuted,
        modifier = Modifier.padding(top = 6.dp),
    )
}