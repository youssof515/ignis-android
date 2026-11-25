package com.ignis.app.feature.coach.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.core.common.formatKg
import com.ignis.app.ui.theme.EmberBlack
import com.ignis.app.ui.theme.EmberGlow
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedDeep
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.ui.theme.TextSecondary
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.GlowButton
import com.ignis.app.core.designsystem.components.InitialsAvatar
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.core.designsystem.components.Pill
import com.ignis.app.core.designsystem.components.outerGlow
import com.ignis.app.domain.model.AthleteSummary
import com.ignis.app.domain.model.AttentionReason
import com.ignis.app.domain.model.CoachDashboard
import java.time.Instant
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun CoachHomeRoute(
    onOpenAthletes: () -> Unit,
    onOpenAthlete: (id: String, name: String) -> Unit,
    onInviteAthlete: () -> Unit,
    onOpenSettings: () -> Unit = {},
    viewModel: CoachHomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Refresh every time the screen comes back to the foreground or the tab is opened.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onScreenShown() }
    CoachHomeScreen(
        uiState = uiState,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
        onSignOut = viewModel::onSignOutClick,
        onIntroPlayed = viewModel::onIntroPlayed,
        onOpenAthletes = onOpenAthletes,
        onOpenAthlete = onOpenAthlete,
        onInviteAthlete = onInviteAthlete,
        onOpenSettings = onOpenSettings,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoachHomeScreen(
    uiState: CoachHomeUiState,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onSignOut: () -> Unit,
    onIntroPlayed: () -> Unit,
    onOpenAthletes: () -> Unit,
    onOpenAthlete: (String, String) -> Unit,
    onInviteAthlete: () -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Header(uiState.greeting, onSignOut, onOpenSettings)
            when (val content = uiState.content) {
                CoachHomeContent.Loading -> Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = EmberRed)
                }
                CoachHomeContent.Empty -> GlassCard(Modifier.fillMaxWidth()) {
                    Text("Invite your first athlete", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(4.dp))
                    Text("Share a code and they will show up here.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Spacer(Modifier.height(16.dp))
                    GlowButton("INVITE ATHLETE", onClick = onInviteAthlete, modifier = Modifier.fillMaxWidth())
                }
                is CoachHomeContent.Error -> GlassCard(Modifier.fillMaxWidth(), highlighted = true) {
                    Text(content.message, style = MaterialTheme.typography.bodyLarge, color = EmberRedText)
                    Spacer(Modifier.height(12.dp))
                    OutlineGlassButton("Retry", onClick = onRetry, modifier = Modifier.fillMaxWidth())
                }
                is CoachHomeContent.Content -> DashboardContent(
                    dashboard = content.dashboard,
                    today = uiState.today,
                    playIntro = uiState.playIntro,
                    onIntroPlayed = onIntroPlayed,
                    onOpenAthletes = onOpenAthletes,
                    onOpenAthlete = onOpenAthlete,
                )
            }
        }
    }
}

@Composable
private fun Header(greeting: String, onSignOut: () -> Unit, onOpenSettings: () -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            if (greeting.isNotBlank()) {
                Text(greeting, style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
            }
            Text("DASHBOARD", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
        }
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onOpenSettings,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = TextSecondary, modifier = Modifier.size(22.dp))
        }
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onSignOut,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = "Sign out", tint = TextSecondary, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun DashboardContent(
    dashboard: CoachDashboard,
    today: LocalDate,
    playIntro: Boolean,
    onIntroPlayed: () -> Unit,
    onOpenAthletes: () -> Unit,
    onOpenAthlete: (String, String) -> Unit,
) {
    HeroCard(dashboard, playIntro, onIntroPlayed)

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatTileSmall("Profiles incomplete", dashboard.profilesIncomplete, Modifier.weight(1f))
        StatTileSmall("No weigh-in 7d", dashboard.noWeighIn7d, Modifier.weight(1f), warn = dashboard.noWeighIn7d > 0)
        StatTileSmall("New this week", dashboard.newThisWeek, Modifier.weight(1f))
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("NEEDS ATTENTION", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
        Box(
            modifier = Modifier
                .height(48.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onOpenAthletes,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text("See all", style = MaterialTheme.typography.bodyMedium, color = EmberRed)
        }
    }
    if (dashboard.needsAttention.isEmpty()) {
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = EmberRed, modifier = Modifier.size(28.dp))
                Text("Everyone is on track", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    } else {
        dashboard.needsAttention.take(MAX_ATTENTION).forEach { (athlete, reason) ->
            AttentionRow(athlete, reason, onClick = { onOpenAthlete(athlete.id, athlete.fullName) })
        }
    }

    Text("RECENT ACTIVITY", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
    GlassCard(Modifier.fillMaxWidth()) {
        if (dashboard.recentWeighIns.isEmpty()) {
            Text("No weigh-ins yet", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
        } else {
            dashboard.recentWeighIns.forEach { athlete ->
                val kg = athlete.latestWeightKg?.let(::formatKg)?.let { "$it kg" } ?: "a weight"
                Text(
                    text = "${athlete.fullName} logged $kg \u00B7 ${relativeDay(athlete.lastWeighIn ?: today, today)}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
        }
    }
}

private const val MAX_ATTENTION = 4

@Composable
private fun HeroCard(dashboard: CoachDashboard, playIntro: Boolean, onIntroPlayed: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val ring = remember { Animatable(if (playIntro) 0f else dashboard.weighInConsistencyPercent.toFloat()) }
    val count = remember { Animatable(if (playIntro) 0f else dashboard.activeAthletes.toFloat()) }
    LaunchedEffect(dashboard.weighInConsistencyPercent) { ring.animateTo(dashboard.weighInConsistencyPercent.toFloat(), tween(800)) }
    LaunchedEffect(dashboard.activeAthletes) { count.animateTo(dashboard.activeAthletes.toFloat(), tween(600)) }
    LaunchedEffect(playIntro) { if (playIntro) { kotlinx.coroutines.delay(900); onIntroPlayed() } }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .outerGlow(EmberGlow.copy(alpha = 0.5f), 24.dp, 24.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(EmberRed, EmberRedDeep, EmberBlack)))
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("ACTIVE ATHLETES", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
            Text(
                text = count.value.roundToInt().toString(),
                style = MaterialTheme.typography.displayLarge,
                color = Color.White,
            )
        }
        Column(Modifier.width(112.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 10.dp.toPx()
                    val topLeft = Offset(stroke / 2, stroke / 2)
                    val arc = Size(size.width - stroke, size.height - stroke)
                    drawArc(Color.Black.copy(alpha = 0.3f), -90f, 360f, false, topLeft, arc, style = Stroke(stroke))
                    drawArc(Color.White, -90f, 360f * ring.value / 100f, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                Text("${ring.value.roundToInt()}%", style = MaterialTheme.typography.titleLarge, color = Color.White)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Weigh-in consistency \u00B7 7 days",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp, lineHeight = 13.sp),
                color = Color.White.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun StatTileSmall(label: String, value: Int, modifier: Modifier = Modifier, warn: Boolean = false) {
    GlassCard(modifier) {
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.headlineLarge.copy(
                shadow = if (warn) Shadow(EmberGlow, Offset.Zero, 24f) else null,
            ),
            color = if (warn) EmberRedText else MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, lineHeight = 14.sp), color = TextSecondary)
    }
}

@Composable
private fun AttentionRow(athlete: AthleteSummary, reason: AttentionReason, onClick: () -> Unit) {
    GlassCard(
        Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            InitialsAvatar(athlete.fullName)
            Column(Modifier.weight(1f)) {
                Text(athlete.fullName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(reason.toText(), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
            Pill("Review")
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505, heightDp = 1000)
@Composable
private fun CoachHomePreview() {
    val sam = AthleteSummary("1", "Sam Athlete", Instant.parse("2026-11-15T09:00:00Z"), true, LocalDate.of(2026, 11, 17), 81.9, 3)
    val kim = AthleteSummary("2", "Kim Runner", Instant.parse("2026-10-01T09:00:00Z"), false, null, null, 0)
    IgnisTheme {
        CoachHomeScreen(
            uiState = CoachHomeUiState(
                greeting = "Good evening, Alex",
                today = LocalDate.of(2026, 11, 17),
                content = CoachHomeContent.Content(
                    CoachDashboard(2, 21, 1, 0, 1, listOf(kim to AttentionReason.ProfileIncomplete), listOf(sam)),
                    "Alex",
                ),
            ),
            onRefresh = {}, onRetry = {}, onSignOut = {}, onIntroPlayed = {}, onOpenAthletes = {}, onOpenAthlete = { _, _ -> }, onInviteAthlete = {},
        )
    }
}