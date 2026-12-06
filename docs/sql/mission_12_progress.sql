-- =====================================================================================
-- MISSION 12: Progress — read-only RPCs for exercise PRs, per-exercise trends and weekly volume.
--
-- Idempotent (create or replace / create index if not exists). DON'T run from the app.
-- No new tables, no new columns, no policy changes. Relies on workout_sessions / workout_sets (11b/11c),
-- body_measurements and the helper public.is_my_athlete(uuid).
--
-- Security model: every function is SECURITY INVOKER, so the existing RLS decides what is visible:
--   athlete      : only their own sessions / sets
--   linked coach : their athletes' sessions / sets (is_my_athlete), read-only
--   anyone else  : empty result (no error, no data)
--   anon         : no access (execute revoked)
-- p_athlete = NULL means "me" (auth.uid()). A coach passes the athlete's id.
--
-- What counts: only sets that are NOT failed and have reps >= 1 (a failed set is not a record).
--   e1RM  = weight * (1 + reps / 30)   (Epley), only for weight > 0 and reps <= 12 (higher reps are unreliable)
--   volume = weight * reps
--   bodyweight sets (weight = 0) count for "best reps" only.
--
-- Body-weight chart: no RPC needed. The app reads body_measurements (athlete_id, recorded_on, weight_kg),
-- which the athlete (own rows) and the linked coach (read) can already select. Only an index is added.
--
-- Rollback:
--   drop function if exists public.exercise_prs(uuid);
--   drop function if exists public.exercise_progress(uuid, uuid, timestamptz);
--   drop function if exists public.weekly_volume(uuid, int, text);
--   drop index if exists public.body_measurements_athlete_recorded_idx;
-- =====================================================================================

-- -------------------------------------------------------------------------------------
-- Index for the body-weight chart (athlete + date range)
-- -------------------------------------------------------------------------------------
create index if not exists body_measurements_athlete_recorded_idx
    on public.body_measurements (athlete_id, recorded_on desc);

-- -------------------------------------------------------------------------------------
-- exercise_prs(p_athlete): one row per exercise the athlete has ever logged — the personal records.
--   best_weight_*     : heaviest non-failed set (ties: more reps, then earliest)
--   best_e1rm_*       : highest estimated 1RM
--   best_set_volume_kg: biggest single set (weight * reps)
--   best_reps         : most reps at bodyweight (weight = 0), NULL for loaded exercises
--   sessions          : how many sessions included the exercise; last_done_on: most recent one
-- -------------------------------------------------------------------------------------
create or replace function public.exercise_prs(p_athlete uuid default null)
returns table (
    exercise_id        uuid,
    best_weight_kg     numeric,
    best_weight_reps   int,
    best_weight_on     timestamptz,
    best_e1rm_kg       numeric,
    best_e1rm_on       timestamptz,
    best_set_volume_kg numeric,
    best_reps          int,
    sessions           int,
    last_done_on       timestamptz
)
language sql
stable
security invoker
set search_path = ''
as $$
    with sets as (
        select ws.exercise_id, ws.session_id, ws.weight_kg, ws.reps, se.finished_at
          from public.workout_sets ws
          join public.workout_sessions se on se.id = ws.session_id
         where se.athlete_id = coalesce(p_athlete, auth.uid())
           and not ws.failed
           and ws.reps >= 1
    ),
    heaviest as (
        select distinct on (exercise_id) exercise_id, weight_kg, reps, finished_at
          from sets
         where weight_kg > 0
         order by exercise_id, weight_kg desc, reps desc, finished_at asc
    ),
    strongest as (
        select distinct on (exercise_id) exercise_id,
               round(weight_kg * (1 + reps / 30.0), 1) as e1rm, finished_at
          from sets
         where weight_kg > 0 and reps <= 12
         order by exercise_id, weight_kg * (1 + reps / 30.0) desc, finished_at asc
    ),
    totals as (
        select exercise_id,
               max(weight_kg * reps)                         as best_set_volume,
               max(reps) filter (where weight_kg = 0)        as best_reps,
               count(distinct session_id)::int               as sessions,
               max(finished_at)                              as last_done_on
          from sets
         group by exercise_id
    )
    select t.exercise_id,
           h.weight_kg, h.reps, h.finished_at,
           s.e1rm, s.finished_at,
           t.best_set_volume, t.best_reps, t.sessions, t.last_done_on
      from totals t
      left join heaviest  h on h.exercise_id = t.exercise_id
      left join strongest s on s.exercise_id = t.exercise_id
     order by t.last_done_on desc;
$$;

-- -------------------------------------------------------------------------------------
-- exercise_progress(p_exercise, p_athlete, p_from): one row per session that included the exercise,
-- oldest first — the data for the "weight trend per exercise" chart.
--   top_weight_kg / top_weight_reps : the heaviest non-failed set of that session
--   best_e1rm_kg                    : best estimated 1RM of that session (NULL if no eligible set)
--   total_volume_kg                 : sum of weight * reps over non-failed sets
--   sets / failed_sets              : counts
-- p_from NULL = everything.
-- -------------------------------------------------------------------------------------
create or replace function public.exercise_progress(
    p_exercise uuid,
    p_athlete  uuid default null,
    p_from     timestamptz default null
)
returns table (
    session_id      uuid,
    performed_on    timestamptz,
    top_weight_kg   numeric,
    top_weight_reps int,
    best_e1rm_kg    numeric,
    total_volume_kg numeric,
    sets            int,
    failed_sets     int
)
language sql
stable
security invoker
set search_path = ''
as $$
    with mine as (
        select ws.session_id, se.finished_at, ws.weight_kg, ws.reps, ws.failed,
               row_number() over (
                   partition by ws.session_id
                   order by (not ws.failed and ws.reps >= 1) desc, ws.weight_kg desc, ws.reps desc, ws.set_index
               ) as rn
          from public.workout_sets ws
          join public.workout_sessions se on se.id = ws.session_id
         where ws.exercise_id = p_exercise
           and se.athlete_id = coalesce(p_athlete, auth.uid())
           and (p_from is null or se.finished_at >= p_from)
    )
    select m.session_id,
           max(m.finished_at),
           max(m.weight_kg) filter (where m.rn = 1 and not m.failed and m.reps >= 1),
           max(m.reps)      filter (where m.rn = 1 and not m.failed and m.reps >= 1),
           round(max(m.weight_kg * (1 + m.reps / 30.0))
                 filter (where not m.failed and m.reps between 1 and 12 and m.weight_kg > 0), 1),
           coalesce(sum(m.weight_kg * m.reps) filter (where not m.failed), 0),
           count(*)::int,
           (count(*) filter (where m.failed))::int
      from mine m
     group by m.session_id
     order by max(m.finished_at) asc;
$$;

-- -------------------------------------------------------------------------------------
-- weekly_volume(p_athlete, p_weeks, p_tz): the last p_weeks weeks (Monday start, in p_tz), oldest first,
-- INCLUDING weeks with no training (zeros), so the chart has no gaps. p_weeks is clamped to 1..52.
--   sessions   : workouts finished that week
--   sets       : non-failed sets
--   volume_kg  : sum of weight * reps over non-failed sets
-- p_tz is an IANA name (default 'UTC'); the app passes the phone's zone so "this week" matches the Fire Map.
-- -------------------------------------------------------------------------------------
create or replace function public.weekly_volume(
    p_athlete uuid default null,
    p_weeks   int  default 12,
    p_tz      text default 'UTC'
)
returns table (
    week_start date,
    sessions   int,
    sets       int,
    volume_kg  numeric
)
language sql
stable
security invoker
set search_path = ''
as $$
    with bounds as (
        select greatest(1, least(coalesce(p_weeks, 12), 52)) as n,
               date_trunc('week', (now() at time zone p_tz))::date as this_week
    ),
    weeks as (
        select (b.this_week - (g * 7))::date as week_start
          from bounds b, generate_series(0, b.n - 1) g
    ),
    per_session as (
        select date_trunc('week', (se.finished_at at time zone p_tz))::date as week_start,
               se.id as session_id,
               count(ws.id) filter (where not ws.failed)::int as sets,
               coalesce(sum(ws.weight_kg * ws.reps) filter (where not ws.failed), 0) as volume
          from public.workout_sessions se
          left join public.workout_sets ws on ws.session_id = se.id
         where se.athlete_id = coalesce(p_athlete, auth.uid())
         group by 1, se.id
    )
    select w.week_start,
           count(ps.session_id)::int,
           coalesce(sum(ps.sets), 0)::int,
           coalesce(sum(ps.volume), 0)
      from weeks w
      left join per_session ps on ps.week_start = w.week_start
     group by w.week_start
     order by w.week_start asc;
$$;

-- -------------------------------------------------------------------------------------
-- Grants: authenticated only (RLS inside decides the rows); anon and public get nothing
-- -------------------------------------------------------------------------------------
revoke all on function public.exercise_prs(uuid)                         from public, anon;
revoke all on function public.exercise_progress(uuid, uuid, timestamptz) from public, anon;
revoke all on function public.weekly_volume(uuid, int, text)             from public, anon;
grant execute on function public.exercise_prs(uuid)                         to authenticated;
grant execute on function public.exercise_progress(uuid, uuid, timestamptz) to authenticated;
grant execute on function public.weekly_volume(uuid, int, text)             to authenticated;

notify pgrst, 'reload schema';

-- =====================================================================================
-- Checks to run after applying (as an athlete; replace the ids). Expected results in comments.
-- =====================================================================================
-- select * from public.exercise_prs();                       -- one row per exercise ever logged; no failed sets counted
-- select * from public.exercise_progress('<exercise_id>');   -- one row per session, oldest first
-- select * from public.weekly_volume(null, 12, 'Asia/Beirut'); -- exactly 12 rows, Monday dates, zeros for empty weeks
-- As the linked coach:  select * from public.weekly_volume('<athlete_id>');   -- the athlete's rows
-- As a coach NOT linked to that athlete: the same call returns 0 rows (exercise_prs / exercise_progress) or 12 zero rows (weekly_volume).
-- As anon: permission denied for all three.
