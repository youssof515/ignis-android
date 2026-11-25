package com.ignis.app.feature.coach.athletes

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.ui.theme.BottomBarSurface
import com.ignis.app.ui.theme.EmberGlow
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.ui.theme.SheetSurface
import com.ignis.app.ui.theme.TextMuted
import com.ignis.app.ui.theme.TextSecondary
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.GlowButton
import com.ignis.app.core.designsystem.components.InitialsAvatar
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.domain.model.LinkedPerson
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.delay

@Composable
fun CoachAthletesRoute(
    onAthleteClick: (LinkedPerson) -> Unit,
    openInvite: Boolean = false,
    onInviteHandled: () -> Unit = {},
    viewModel: CoachAthletesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    // Refresh whenever the tab is opened.
    LaunchedEffect(Unit) { viewModel.onScreenShown() }
    LaunchedEffect(openInvite) {
        if (openInvite) {
            viewModel.onInviteClick()
            onInviteHandled()
        }
    }

    CoachAthletesScreen(
        uiState = uiState,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
        onInviteClick = viewModel::onInviteClick,
        onDismissInvite = viewModel::onDismissInvite,
        onCopyCode = { code -> clipboard.setText(AnnotatedString(code)) },
        onShareCode = { code ->
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "Join me on IGNIS. Your coach code is $code")
            }
            context.startActivity(Intent.createChooser(send, null))
        },
        onRemoveRequested = viewModel::onRemoveRequested,
        onRemoveConfirmed = viewModel::onRemoveConfirmed,
        onRemoveDismissed = viewModel::onRemoveDismissed,
        onAthleteClick = onAthleteClick,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoachAthletesScreen(
    uiState: CoachAthletesUiState,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onInviteClick: () -> Unit,
    onDismissInvite: () -> Unit,
    onCopyCode: (String) -> Unit,
    onShareCode: (String) -> Unit,
    onRemoveRequested: (LinkedPerson) -> Unit,
    onRemoveConfirmed: () -> Unit,
    onRemoveDismissed: () -> Unit,
    onAthleteClick: (LinkedPerson) -> Unit = {},
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(24.dp))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "ATHLETES",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (!uiState.isLoading && uiState.errorMessage == null) {
                Text(
                    text = uiState.athletes.size.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    color = EmberRed,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
        }
        Spacer(Modifier.height(16.dp))

        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when {
                    uiState.isLoading -> item {
                        Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = EmberRed)
                        }
                    }
                    uiState.errorMessage != null -> item {
                        GlassCard(Modifier.fillMaxWidth(), highlighted = true) {
                            Text(uiState.errorMessage, style = MaterialTheme.typography.bodyLarge, color = EmberRedText)
                            Spacer(Modifier.height(12.dp))
                            OutlineGlassButton("Retry", onClick = onRetry, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    uiState.isEmpty -> item {
                        GlassCard(Modifier.fillMaxWidth()) {
                            Text(
                                "No athletes yet. Invite your first athlete.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    else -> items(uiState.athletes, key = { it.id }) { athlete ->
                        AthleteCard(athlete, onClick = { onAthleteClick(athlete) }, onRemove = { onRemoveRequested(athlete) })
                    }
                }
            }
        }

        if (uiState.actionError != null) {
            Spacer(Modifier.height(8.dp))
            Text(uiState.actionError, style = MaterialTheme.typography.bodyMedium, color = EmberRedText)
        }
        Spacer(Modifier.height(12.dp))
        GlowButton(
            text = "INVITE ATHLETE",
            onClick = onInviteClick,
            modifier = Modifier.fillMaxWidth(),
            loading = uiState.isCreatingInvite,
        )
        Spacer(Modifier.height(12.dp))
    }

    if (uiState.inviteCode != null) {
        InviteSheet(uiState.inviteCode, onDismissInvite, onCopyCode, onShareCode)
    }
    uiState.athletePendingRemoval?.let { person ->
        AlertDialog(
            onDismissRequest = onRemoveDismissed,
            containerColor = SheetSurface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = TextSecondary,
            shape = RoundedCornerShape(24.dp),
            title = { Text("REMOVE ATHLETE", style = MaterialTheme.typography.titleLarge) },
            text = { Text("${person.fullName} will no longer be linked to you.", style = MaterialTheme.typography.bodyLarge) },
            confirmButton = { GlowButton("Remove", onClick = onRemoveConfirmed, modifier = Modifier.size(width = 120.dp, height = 56.dp)) },
            dismissButton = { OutlineGlassButton("Cancel", onClick = onRemoveDismissed, modifier = Modifier.size(width = 120.dp, height = 56.dp)) },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AthleteCard(athlete: LinkedPerson, onClick: () -> Unit, onRemove: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    GlassCard(
        Modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onLongClick = onRemove,
                onClick = onClick,
            ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            InitialsAvatar(athlete.fullName)
            Column(Modifier.weight(1f)) {
                Text(athlete.fullName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text("Joined ${formatJoined(athlete.linkedAt)}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
            Box {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = { menuOpen = true },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "More options for ${athlete.fullName}", tint = TextMuted)
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    containerColor = BottomBarSurface,
                ) {
                    DropdownMenuItem(
                        text = { Text("Remove athlete", color = EmberRedText) },
                        onClick = {
                            menuOpen = false
                            onRemove()
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InviteSheet(
    code: String,
    onDismiss: () -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
) {
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2_000)
            copied = false
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = TextMuted) },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("INVITE CODE", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Spacer(Modifier.height(12.dp))
            Text(
                text = code,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 56.sp,
                    letterSpacing = 8.sp,
                    shadow = Shadow(color = EmberGlow, offset = Offset.Zero, blurRadius = 28f),
                ),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text("Valid for 7 days, one athlete", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlineGlassButton(
                    text = if (copied) "COPIED" else "COPY",
                    onClick = {
                        onCopy(code)
                        copied = true
                    },
                    modifier = Modifier.weight(1f),
                )
                GlowButton(text = "SHARE", onClick = { onShare(code) }, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** "2026-11-17T09:12:03.123+00:00" -> "Nov 17, 2026" (falls back to the raw date part). */
internal fun formatJoined(iso: String): String = try {
    OffsetDateTime.parse(iso).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
} catch (e: Exception) {
    iso.take(10)
}

@Preview(showBackground = true, backgroundColor = 0xFF050505, heightDp = 700)
@Composable
private fun CoachAthletesPreview() {
    IgnisTheme {
        CoachAthletesScreen(
            uiState = CoachAthletesUiState(
                isLoading = false,
                athletes = listOf(LinkedPerson("1", "Sam Athlete", "2026-11-17T09:12:03+00:00")),
            ),
            onRefresh = {}, onRetry = {}, onInviteClick = {}, onDismissInvite = {}, onCopyCode = {},
            onShareCode = {}, onRemoveRequested = {}, onRemoveConfirmed = {}, onRemoveDismissed = {},
        )
    }
}