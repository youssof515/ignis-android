package com.ignis.app.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ignis.app.core.common.debugLog
import com.ignis.app.ui.theme.IgnisTheme
import dagger.hilt.android.AndroidEntryPoint
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import javax.inject.Inject
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
private data class ProbeProgram(val id: String, @SerialName("coach_id") val coachId: String, val name: String)

@Serializable
private data class ProbeDay(val id: String, @SerialName("program_id") val programId: String)

/**
 * Debug builds only (Mission 10 checks): runs as the signed-in user and asks the REAL database what RLS allows.
 * Start with: adb shell am start -n com.ignis.app/.debug.RlsProbeActivity
 * Every line is also logged as "RLS_PROBE ...".
 */
@AndroidEntryPoint
class RlsProbeActivity : ComponentActivity() {

    @Inject lateinit var client: SupabaseClient

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val lines = remember { mutableStateListOf<String>() }
            LaunchedEffect(Unit) { probe { line -> lines += line; debugLog { "RLS_PROBE $line" } } }
            IgnisTheme {
                Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp).verticalScroll(rememberScrollState())) {
                    Text("RLS probe", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                    lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground) }
                }
            }
        }
    }

    private suspend fun probe(out: (String) -> Unit) {
        val me = client.auth.currentUserOrNull()?.id
        if (me == null) {
            out("not signed in")
            return
        }
        out("me = ${me.take(8)}…")

        // F1: role must not be writable. Writes the CURRENT value, so nothing changes even if it were allowed.
        val myRole = runCatching {
            client.from("profiles").select(Columns.list("id", "role")) { filter { eq("id", me) } }.decodeList<JsonObject>()
                .firstOrNull()?.get("role")?.toString()?.trim('"')
        }.getOrNull()
        if (myRole != null) {
            val patchRole = runCatching {
                client.from("profiles").update(buildJsonObject { put("role", myRole) }) {
                    filter { eq("id", me) }
                    select(Columns.list("id"))
                }.decodeList<JsonObject>()
            }
            out("PATCH profiles.role (same value '$myRole'): " + patchRole.fold({ if (it.isEmpty()) "REFUSED (0 rows)" else "ALLOWED (bad)" }, { "REFUSED (${shortError(it)})" }))
        } else {
            out("PATCH profiles.role: SKIPPED (could not read my role)")
        }

        // F3: anon (no session, anon key only) must not read any table.
        val anon = io.github.jan.supabase.createSupabaseClient(
            supabaseUrl = com.ignis.app.BuildConfig.SUPABASE_URL,
            supabaseKey = com.ignis.app.BuildConfig.SUPABASE_ANON_KEY,
        ) { install(io.github.jan.supabase.postgrest.Postgrest) }
        val tables = listOf(
            "profiles", "athlete_profiles", "body_measurements", "coach_athletes", "invites", "exercises",
            "exercise_regions", "programs", "program_days", "program_exercises", "program_assignments",
        )
        tables.forEach { table ->
            val read = runCatching { anon.from(table).select { limit(1) }.decodeList<JsonObject>() }
            out("ANON SELECT $table: " + read.fold({ if (it.isEmpty()) "REFUSED (0 rows)" else "ALLOWED (bad, ${it.size} row)" }, { "REFUSED (${shortError(it)})" }))
        }
        runCatching { anon.close() }

        val programs = runCatching {
            client.from("programs").select(Columns.list("id", "coach_id", "name")).decodeList<ProbeProgram>()
        }
        programs.onFailure { out("SELECT programs (no filter): ERROR ${it::class.simpleName}") }
        val visible = programs.getOrDefault(emptyList())
        val mine = visible.filter { it.coachId == me }
        val others = visible.filter { it.coachId != me }
        out("SELECT programs (no filter): ${visible.size} visible, ${mine.size} mine, ${others.size} of other coaches ${others.map { it.name }}")

        val insertProgram = runCatching {
            client.from("programs").insert(
                buildJsonObject {
                    put("coach_id", me)
                    put("name", "RLS probe")
                    put("goal", "general")
                },
            ) { select(Columns.list("id", "coach_id", "name")) }.decodeList<ProbeProgram>()
        }
        out("INSERT program as myself: " + insertProgram.fold({ "ALLOWED (only right for a coach)" }, { "REFUSED (${shortError(it)})" }))
        // Never leave a probe row behind.
        insertProgram.getOrNull()?.forEach { row -> runCatching { client.from("programs").delete { filter { eq("id", row.id) } } } }

        // Mission 11: workouts. Athletes see only their own sessions; coaches only their linked athletes'.
        val linked = runCatching {
            client.from("coach_athletes").select(Columns.list("athlete_id")) { filter { eq("coach_id", me) } }
                .decodeList<JsonObject>().mapNotNull { it["athlete_id"]?.toString()?.trim('"') }.toSet()
        }.getOrDefault(emptySet())
        val sessions = runCatching {
            client.from("workout_sessions").select(Columns.list("id", "athlete_id")).decodeList<JsonObject>()
                .map { it["athlete_id"]?.toString()?.trim('"') }
        }
        out(
            "SELECT workout_sessions (no filter): " + sessions.fold(
                { all ->
                    val foreign = all.count { it != me && it !in linked }
                    "${all.size} visible, ${all.count { it == me }} mine, ${all.count { it in linked }} of my athletes, $foreign of others" +
                        if (foreign == 0) " (ok)" else " (BAD)"
                },
                { "ERROR ${shortError(it)}" },
            ),
        )
        val sessionId = runCatching {
            client.from("workout_sessions").select(Columns.list("id")) { limit(1) }.decodeList<JsonObject>().firstOrNull()?.get("id")?.toString()?.trim('"')
        }.getOrNull()
        val insertSet = runCatching {
            client.from("workout_sets").insert(
                buildJsonObject {
                    put("session_id", sessionId ?: "00000000-0000-0000-0000-000000000000")
                    put("exercise_id", "00000000-0000-0000-0000-000000000000")
                    put("set_index", 1)
                    put("weight_kg", 10)
                    put("reps", 5)
                },
            )
        }
        out("INSERT workout_sets directly: " + insertSet.fold({ "ALLOWED (bad)" }, { "REFUSED (${shortError(it)})" }))
        val insertSession = runCatching {
            client.from("workout_sessions").insert(
                buildJsonObject {
                    put("athlete_id", me)
                    put("client_id", java.util.UUID.randomUUID().toString())
                    put("started_at", "2026-01-01T10:00:00Z")
                    put("finished_at", "2026-01-01T11:00:00Z")
                },
            )
        }
        out("INSERT workout_sessions directly: " + insertSession.fold({ "ALLOWED (bad)" }, { "REFUSED (${shortError(it)})" }))

        val assignments = runCatching { client.from("program_assignments").select().decodeList<JsonObject>() }
        out("SELECT program_assignments (no filter): " + assignments.fold({ "${it.size} rows" }, { "ERROR ${it::class.simpleName}" }))

        val insertAssignment = runCatching {
            client.from("program_assignments").insert(
                buildJsonObject {
                    put("program_id", visible.firstOrNull()?.id ?: "00000000-0000-0000-0000-000000000000")
                    put("coach_id", me)
                    put("athlete_id", me)
                },
            )
        }
        out("INSERT program_assignments directly: " + insertAssignment.fold({ "ALLOWED (bad)" }, { "REFUSED (${shortError(it)})" }))

        others.firstOrNull()?.let { other ->
            val update = runCatching {
                client.from("programs").update(buildJsonObject { put("name", "hacked") }) {
                    filter { eq("id", other.id) }
                    select(Columns.list("id", "coach_id", "name"))
                }.decodeList<ProbeProgram>()
            }
            out("UPDATE someone else's program: " + update.fold({ if (it.isEmpty()) "REFUSED (0 rows changed)" else "ALLOWED (bad)" }, { "REFUSED (${shortError(it)})" }))

            val delete = runCatching {
                client.from("programs").delete {
                    filter { eq("id", other.id) }
                    select(Columns.list("id", "coach_id", "name"))
                }.decodeList<ProbeProgram>()
            }
            out("DELETE someone else's program: " + delete.fold({ if (it.isEmpty()) "REFUSED (0 rows deleted)" else "ALLOWED (bad)" }, { "REFUSED (${shortError(it)})" }))

            val day = runCatching {
                client.from("program_days").select(Columns.list("id", "program_id")) { filter { eq("program_id", other.id) } }.decodeList<ProbeDay>().firstOrNull()
            }.getOrNull()
            if (day != null) {
                val insertExercise = runCatching {
                    client.from("program_exercises").insert(
                        buildJsonObject {
                            put("day_id", day.id)
                            put("exercise_id", "00000000-0000-0000-0000-000000000000")
                            put("position", 99)
                            put("sets", 3)
                            put("reps_min", 8)
                            put("reps_max", 12)
                        },
                    )
                }
                out("INSERT exercise into someone else's day: " + insertExercise.fold({ "ALLOWED (bad)" }, { "REFUSED (${shortError(it)})" }))
            }
        }
        progressProbe(linked, out)
        nutritionProbe(linked, out)
        scanProbe(out)
        out("done")
    }

    /**
     * Mission 13: food logs and targets. A coach sees only linked athletes' rows (read-only); nobody writes for someone else;
     * an athlete with a coach cannot change their own targets. Writes re-send the CURRENT targets, so nothing changes even if allowed.
     */
    private suspend fun nutritionProbe(linked: Set<String>, out: (String) -> Unit) {
        val me = client.auth.currentUserOrNull()?.id ?: return
        val target = intent.getStringExtra("athlete") ?: linked.firstOrNull() ?: me
        out("NUTRITION target = $target (me: ${target == me}, linked to me: ${target in linked})")
        val logs = runCatching { client.from("food_logs").select(Columns.list("id", "athlete_id")).decodeList<JsonObject>().map { it["athlete_id"]?.toString()?.trim('"') } }
        out("SELECT food_logs (no filter): " + logs.fold({ all -> "${all.size} visible, ${all.count { it == me }} mine, ${all.count { it == target && it != me }} of the target, ${all.count { it != me && it !in linked }} of others" }, { "ERROR ${shortError(it)}" }))
        val targets = runCatching { client.from("nutrition_targets").select(Columns.list("athlete_id", "kcal", "protein_g", "carbs_g", "fat_g")).decodeList<JsonObject>() }
        out("SELECT nutrition_targets (no filter): " + targets.fold({ "${it.size} visible, ${it.count { r -> r["athlete_id"]?.toString()?.trim('"') == me }} mine" }, { "ERROR ${shortError(it)}" }))
        val current = targets.getOrNull()?.firstOrNull { it["athlete_id"]?.toString()?.trim('"') == target }
        if (current != null) {
            val set = runCatching {
                client.postgrest.rpc(
                    "set_nutrition_targets",
                    buildJsonObject {
                        put("p_athlete", target)
                        put("p_kcal", current["kcal"]?.toString()?.toIntOrNull() ?: 2000)
                        put("p_protein", current["protein_g"]?.toString()?.toIntOrNull() ?: 100)
                        put("p_carbs", current["carbs_g"]?.toString()?.toIntOrNull() ?: 200)
                        put("p_fat", current["fat_g"]?.toString()?.toIntOrNull() ?: 60)
                        put("p_auto", false)
                    },
                )
            }
            out("set_nutrition_targets for target (current values): " + set.fold({ "ALLOWED (right only for the linked coach)" }, { "REFUSED (${shortError(it)}: ${it.message?.take(60)})" }))
        } else {
            out("set_nutrition_targets: SKIPPED (target has no targets row visible to me)")
        }
        val insert = runCatching {
            client.from("food_logs").insert(
                buildJsonObject {
                    put("athlete_id", target)
                    put("client_id", java.util.UUID.randomUUID().toString())
                    put("eaten_on", java.time.LocalDate.now().toString())
                    put("meal", "snack")
                    put("food_name", "RLS probe")
                    put("kcal", 1); put("protein_g", 0); put("carbs_g", 0); put("fat_g", 0)
                },
            ) { select(Columns.list("id", "client_id")) }.decodeList<JsonObject>()
        }
        out("INSERT food_log for target: " + insert.fold({ "ALLOWED (right only if the target is me)" }, { "REFUSED (${shortError(it)})" }))
        insert.getOrNull()?.forEach { row -> runCatching { client.from("food_logs").delete { filter { eq("id", row["id"]?.toString()?.trim('"') ?: "") } } } }
    }

    /**
     * Mission 14: the scanner. A user sees only their own consent row, never scan_usage, and cannot call consume_scan /
     * refund_scan (service role only) nor write ai_consents directly. If consume_scan were allowed, it is refunded at once.
     */
    private suspend fun scanProbe(out: (String) -> Unit) {
        val me = client.auth.currentUserOrNull()?.id ?: return
        val consents = runCatching { client.from("ai_consents").select(Columns.list("user_id", "version")).decodeList<JsonObject>() }
        out("SCAN SELECT ai_consents (no filter): " + consents.fold({ all -> "${all.size} visible, ${all.count { it["user_id"]?.toString()?.trim('"') == me }} mine" }, { "ERROR ${shortError(it)}" }))
        val usage = runCatching { client.from("scan_usage").select(Columns.list("user_id", "count")).decodeList<JsonObject>() }
        out("SCAN SELECT scan_usage: " + usage.fold({ "ALLOWED (bad: ${it.size} rows)" }, { "REFUSED (${shortError(it)})" }))
        val insert = runCatching { client.from("ai_consents").insert(buildJsonObject { put("user_id", me); put("version", 1) }) }
        out("SCAN INSERT ai_consents directly: " + insert.fold({ "ALLOWED (bad)" }, { "REFUSED (${shortError(it)})" }))
        val consume = runCatching { client.postgrest.rpc("consume_scan", buildJsonObject { put("p_user", me); put("p_limit", 10) }) }
        out("SCAN rpc consume_scan: " + consume.fold({ "ALLOWED (bad)" }, { "REFUSED (${shortError(it)})" }))
        if (consume.isSuccess) runCatching { client.postgrest.rpc("refund_scan", buildJsonObject { put("p_user", me) }) }
        val refund = runCatching { client.postgrest.rpc("refund_scan", buildJsonObject { put("p_user", me) }) }
        out("SCAN rpc refund_scan: " + refund.fold({ "ALLOWED (bad)" }, { "REFUSED (${shortError(it)})" }))
        val left = runCatching { client.postgrest.rpc("my_scans_left").decodeAs<Int>() }
        out("SCAN rpc my_scans_left: " + left.fold({ "$it" }, { "ERROR ${shortError(it)}" }))
    }

    /** Mission 12: the progress RPCs (SECURITY INVOKER) must show a coach only their own linked athletes. Target: intent extra "athlete", else my first linked athlete. */
    private suspend fun progressProbe(linked: Set<String>, out: (String) -> Unit) {
        val target = intent.getStringExtra("athlete") ?: linked.firstOrNull()
        if (target == null) {
            out("PROGRESS: no athlete (pass --es athlete <uuid>)")
            return
        }
        out("PROGRESS target = $target (linked to me: ${target in linked})")
        val weeks = runCatching {
            client.postgrest.rpc("weekly_volume", buildJsonObject { put("p_athlete", target); put("p_weeks", 8); put("p_tz", "UTC") }).decodeList<JsonObject>()
        }
        out("weekly_volume: " + weeks.fold({ "${it.size} weeks, ${it.count { w -> (w["sessions"]?.toString()?.toIntOrNull() ?: 0) > 0 }} with workouts, volume ${it.sumOf { w -> w["volume_kg"]?.toString()?.toDoubleOrNull() ?: 0.0 }}" }, { "ERROR ${shortError(it)}: ${it.message?.take(80)}" }))
        val prs = runCatching { client.postgrest.rpc("exercise_prs", buildJsonObject { put("p_athlete", target) }).decodeList<JsonObject>() }
        out("exercise_prs: " + prs.fold({ "${it.size} rows" }, { "ERROR ${shortError(it)}: ${it.message?.take(80)}" }))
    }

    private fun shortError(e: Throwable): String {
        val m = (e.message ?: "").lowercase()
        return when {
            "row-level security" in m -> "row-level security"
            "permission denied" in m || "42501" in m -> "permission denied"
            "foreign key" in m || "23503" in m -> "foreign key"
            else -> e::class.simpleName ?: "error"
        }
    }
}
