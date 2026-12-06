-- =====================================================================================
-- MISSION 11c: actual rest per set.  IDEMPOTENT (safe to run twice).  NOT RUN BY CLAUDE: owner reviews and runs it.
--
-- 1) workout_sets.rest_seconds int null, 0..1800.
--    = seconds between the previous set's "Done" and this set's "Done" in the same exercise.
--    null for the first set of an exercise, for a pause over 1800 s, and for sessions saved before this mission.
-- 1b) workout_sets.planned_rest_seconds int null, 0..600: the rest the PROGRAM asked for, SNAPSHOT at workout time, so a
--    coach editing the program later never changes the meaning of an old session. null for extra exercises.
-- 2) finish_workout(p jsonb): the same function as mission_11b, now reading "rest_seconds" and "planned_rest_seconds" from each set of the
--    payload (null / missing -> null, so older app versions keep working). Nothing else changes.
--
-- Rollback: alter table public.workout_sets drop column rest_seconds, drop column planned_rest_seconds;  then re-run mission_11b_workouts.sql
-- (its finish_workout does not know the column).
-- =====================================================================================

alter table public.workout_sets
    add column if not exists rest_seconds int null,
    add column if not exists planned_rest_seconds int null;

-- named check, added only once (a column check from "add column ... check" would be unnamed and not idempotent)
do $$
begin
    if not exists (
        select 1 from pg_constraint
         where conname = 'workout_sets_rest_seconds_check'
           and conrelid = 'public.workout_sets'::regclass
    ) then
        alter table public.workout_sets
            add constraint workout_sets_rest_seconds_check
            check (rest_seconds is null or rest_seconds between 0 and 1800);
    end if;
end
$$;

do $$
begin
    if not exists (
        select 1 from pg_constraint
         where conname = 'workout_sets_planned_rest_seconds_check'
           and conrelid = 'public.workout_sets'::regclass
    ) then
        alter table public.workout_sets
            add constraint workout_sets_planned_rest_seconds_check
            check (planned_rest_seconds is null or planned_rest_seconds between 0 and 600);
    end if;
end
$$;

-- -------------------------------------------------------------------------------------
-- finish_workout(p jsonb) -> session id          (mission_11b + rest_seconds)
--
-- Payload set: { "exercise_id", "set_index", "weight_kg", "reps", "rpe" | null, "failed", "planned_rest_seconds": 90 | null,
--                "rest_seconds": 95 | null | (missing) }
-- Errors: 42501 not_allowed: …, 22023 invalid_workout: <field>
-- -------------------------------------------------------------------------------------
create or replace function public.finish_workout(p jsonb)
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_me        uuid := auth.uid();
    v_client    uuid := nullif(p ->> 'client_id', '')::uuid;
    v_assign    uuid := nullif(p ->> 'assignment_id', '')::uuid;
    v_day       uuid := nullif(p ->> 'program_day_id', '')::uuid;
    v_started   timestamptz := (p ->> 'started_at')::timestamptz;
    v_finished  timestamptz := (p ->> 'finished_at')::timestamptz;
    v_notes     text := nullif(btrim(coalesce(p ->> 'notes', '')), '');
    v_sets      jsonb := coalesce(p -> 'sets', '[]'::jsonb);
    v_program   uuid;
    v_id        uuid;
    v_owner     uuid;
    v_set       jsonb;
    v_exercise  uuid;
    v_coach     uuid;
begin
    if v_me is null then
        raise exception 'not_allowed: not signed in' using errcode = '42501';
    end if;
    if public.my_role()::text is distinct from 'athlete' then
        raise exception 'not_allowed: only athletes log workouts' using errcode = '42501';
    end if;
    if v_client is null then
        raise exception 'invalid_workout: client_id' using errcode = '22023';
    end if;

    -- idempotency: the same client_id again returns the session already saved (no duplicate)
    select id, athlete_id into v_id, v_owner from public.workout_sessions where client_id = v_client;
    if v_id is not null then
        if v_owner <> v_me then
            raise exception 'not_allowed: client_id' using errcode = '42501';
        end if;
        return v_id;
    end if;

    if v_started is null or v_finished is null or v_finished < v_started
       or v_finished - v_started > interval '6 hours'
       or v_finished > now() + interval '5 minutes' then
        raise exception 'invalid_workout: time' using errcode = '22023';
    end if;
    if v_notes is not null and char_length(v_notes) > 500 then
        raise exception 'invalid_workout: notes' using errcode = '22023';
    end if;
    if jsonb_typeof(v_sets) <> 'array' or jsonb_array_length(v_sets) not between 1 and 200 then
        raise exception 'invalid_workout: sets' using errcode = '22023';
    end if;

    -- program link: the caller's ACTIVE assignment, and a day of that program
    if v_assign is not null then
        select program_id into v_program
          from public.program_assignments
         where id = v_assign and athlete_id = v_me and status = 'active';
        if v_program is null then
            raise exception 'not_allowed: assignment' using errcode = '42501';
        end if;
        if v_day is not null and not exists (
            select 1 from public.program_days where id = v_day and program_id = v_program
        ) then
            raise exception 'invalid_workout: program_day' using errcode = '22023';
        end if;
    elsif v_day is not null then
        raise exception 'invalid_workout: program_day without assignment' using errcode = '22023';
    end if;

    v_coach := public.my_coach_id();

    insert into public.workout_sessions (athlete_id, assignment_id, program_day_id, client_id, started_at, finished_at, notes)
    values (v_me, v_assign, v_day, v_client, v_started, v_finished, v_notes)
    on conflict (client_id) do nothing
    returning id into v_id;

    if v_id is null then
        -- a concurrent retry won the race: return its session
        select id into v_id from public.workout_sessions where client_id = v_client and athlete_id = v_me;
        if v_id is null then
            raise exception 'not_allowed: client_id' using errcode = '42501';
        end if;
        return v_id;
    end if;

    for v_set in select value from jsonb_array_elements(v_sets)
    loop
        v_exercise := (v_set ->> 'exercise_id')::uuid;
        -- only exercises the caller can read: the library, their own, or their coach's
        if not exists (
            select 1 from public.exercises e
             where e.id = v_exercise
               and (e.created_by is null or e.slug is not null or e.created_by = v_me
                    or (v_coach is not null and e.created_by = v_coach))
        ) then
            raise exception 'invalid_workout: exercise' using errcode = '22023';
        end if;

        -- table checks validate the ranges; a bad value aborts the whole transaction
        insert into public.workout_sets (session_id, exercise_id, set_index, weight_kg, reps, rpe, failed, rest_seconds, planned_rest_seconds)
        values (
            v_id,
            v_exercise,
            (v_set ->> 'set_index')::int,
            (v_set ->> 'weight_kg')::numeric,
            (v_set ->> 'reps')::int,
            nullif(v_set ->> 'rpe', '')::numeric,
            coalesce((v_set ->> 'failed')::boolean, false),
            nullif(v_set ->> 'rest_seconds', '')::int,            -- null / missing / JSON null -> null (older apps)
            nullif(v_set ->> 'planned_rest_seconds', '')::int   -- the program's rest at workout time (snapshot)
        );
    end loop;

    return v_id;
end
$$;

-- same grants as 11b (create or replace keeps them, restated so the file is self-contained)
revoke all on function public.finish_workout(jsonb) from public, anon;
grant execute on function public.finish_workout(jsonb) to authenticated;

-- Checks to run after:
--   select column_name, data_type, is_nullable from information_schema.columns
--    where table_schema='public' and table_name='workout_sets' and column_name in ('rest_seconds','planned_rest_seconds');
--   select conname from pg_constraint where conname in ('workout_sets_rest_seconds_check','workout_sets_planned_rest_seconds_check');
