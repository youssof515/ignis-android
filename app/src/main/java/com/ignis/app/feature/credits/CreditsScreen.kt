package com.ignis.app.feature.credits

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.feature.exercises.BackButton
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.TextSecondary

private val FILES = listOf("exercise_media/ATTRIBUTION.md", "THIRD_PARTY_NOTICES.md")

/** Settings -> About -> Credits: shows ATTRIBUTION.md (pictures, body drawings) and the open-source notices. */
@Composable
fun CreditsRoute(onBack: () -> Unit) {
    val context = LocalContext.current
    val blocks = remember {
        FILES.flatMap { path ->
            runCatching { context.assets.open(path).bufferedReader().use { it.readText() } }
                .map { SimpleMarkdown.parse(it) }
                .getOrDefault(emptyList())
        }.ifEmpty { listOf(MdBlock.Paragraph("Credits are not available.")) }
    }
    CreditsScreen(blocks, onBack)
}

@Composable
fun CreditsScreen(blocks: List<MdBlock>, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp)) {
        BackButton(onBack)
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("CREDITS", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            GlassCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    blocks.forEach { block ->
                        when (block) {
                            is MdBlock.Heading -> Text(
                                block.text,
                                style = if (block.level == 1) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                                color = if (block.level == 1) MaterialTheme.colorScheme.onSurface else EmberRedText,
                            )
                            is MdBlock.Paragraph -> Text(block.text, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            is MdBlock.Bullet -> Row {
                                Text("\u2022  ", style = MaterialTheme.typography.bodyMedium, color = EmberRedText)
                                Text(block.text, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}