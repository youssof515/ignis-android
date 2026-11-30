-- =====================================================================================
-- MISSION 11b: workout logging — workout_sessions, workout_sets, RLS, finish_workout(), delete_workout().
--
-- Idempotent (if not exists / drop policy if exists / create or replace). DON'T run from the app.
-- Relies on existing helpers: public.my_role(), public.my_coach_id(), public.is_my_athlete(uuid).
--
-- Who can do what:
--   athlete      : SELECT own sessions + sets; write ONLY via finish_workout() / delete_workout()
--   linked coach : SELECT their athletes' sessions + sets (is_my_athlete); never writes
--   anyone else  : nothing.  anon: nothing at all.
-- =====================================================================================

-- -------------------------------------------------------------------------------------
-- Tables
-- -------------------------------------------------------------------------------------
create table if not exists public.workout_sessions (
    id             uuid primary key default gen_random_uuid(),
    athlete_id     uuid not null references public.profiles (id) on delete cascade,
    assignment_id  uuid null references public.program_assignments (id) on delete set null,
    program_day_id uuid null references public.program_days (id) on delete set null,
    -- idempotency key from the app: a retry after a network drop returns the same session
    client_id      uuid not null unique,
    started_at     timestamptz not null,
    finished_at    timestamptz not null,
    notes          text check (notes is null or char_length(notes) <= 500),
    created_at     timestamptz not null default now(),
    constraint workout_sessions_time_check
        check (finished_at >= started_at and finished_at - started_at <= interval '6 hours')
);

create table if not exists public.workout_sets (
    id          uuid primary key default gen_random_uuid(),
    session_id  uuid not null references public.workout_sessions (id) on delete cascade,
    exercise_id uuid not null references public.exercises (id),
    set_index   int not null check (set_index between 1 and 20),
    weight_kg   numeric(6,2) not null check (weight_kg between 0 and 500),
    reps        int not null check (reps between 0 and 100),
    rpe         numeric(3,1) null check (rpe between 5 and 10),
    failed      boolean not null default false,
    unique (session_id, exercise_id, set_index)
);

-- -------------------------------------------------------------------------------------
-- Indexes
-- -------------------------------------------------------------------------------------
create index if not exists workout_sessions_athlete_started_idx on public.workout_sessions (athlete_id, started_at desc);
create index if not exists workout_sets_session_idx  on public.workout_sets (session_id);
create index if not exists workout_sets_exercise_idx on public.workout_sets (exercise_id);

-- -------------------------------------------------------------------------------------
-- Helper (SECURITY DEFINER: set -> session ownership without policy recursion)
-- -------------------------------------------------------------------------------------
create or replace function public.can_read_workout_session(p_session uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
    select exists (
        select 1 from public.workout_sessions s
         where s.id = p_session
           and (s.athlete_id = auth.uid() or public.is_my_athlete(s.athlete_id))
    );
$$;

revoke all on function public.can_read_workout_session(uuid) from public, anon;
grant execute on function public.can_read_workout_session(uuid) to authenticated;

-- -------------------------------------------------------------------------------------
-- RLS: read-only policies; NO insert/update/delete policies
-- -------------------------------------------------------------------------------------
alter table public.workout_sessions enable row level security;
alter table public.workout_sets     enable row level security;

drop policy if exists workout_sessions_read on public.workout_sessions;
create policy workout_sessions_read on public.workout_sessions
    for select to authenticated
    using (athlete_id = auth.uid() or public.is_my_athlete(athlete_id));

drop policy if exists workout_sets_read on public.workout_sets;
create policy workout_sets_read on public.workout_sets
    for select to authenticated
    using (public.can_read_workout_session(session_id));

revoke all on public.workout_sessions from anon;
revoke all on public.workout_sets     from anon;
revoke insert, update, delete, truncate on public.workout_sessions from authenticated;
revoke insert, update, delete, truncate on public.workout_sets     from authenticated;
grant select on public.workout_sessions to authenticated;
grant select on public.workout_sets     to authenticated;

-- -------------------------------------------------------------------------------------
-- finish_workout(p jsonb) -> session id
--
-- Payload:
-- {
--   "client_id": "<uuid>",                       -- required, idempotency key
--   "assignment_id": "<uuid>" | null,            -- must be the caller's ACTIVE assignment
--   "program_day_id": "<uuid>" | null,           -- must belong to that assignment's program
--   "started_at": "2026-12-01T18:05:00Z", "finished_at": "2026-12-01T19:10:00Z",
--   "notes": "…" | null,
--   "sets": [ { "exercise_id": "<uuid>", "set_index": 1, "weight_kg": 60, "reps": 10,
--               "rpe": 8 | null, "failed": false } ]              -- 1..200 sets
-- }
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
        insert into public.workout_sets (session_id, exercise_id, set_index, weight_kg, reps, rpe, failed)
        values (
            v_id,
            v_exercise,
            (v_set ->> 'set_index')::int,
            (v_set ->> 'weight_kg')::numeric,
            (v_set ->> 'reps')::int,
            nullif(v_set ->> 'rpe', '')::numeric,
            coalesce((v_set ->> 'failed')::boolean, false)
        );
    end loop;

    return v_id;
end
$$;

-- -------------------------------------------------------------------------------------
-- delete_workout(p_session_id): only the owner athlete, only within 24 h of finished_at
-- -------------------------------------------------------------------------------------
create or replace function public.delete_workout(p_session_id uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
    if auth.uid() is null then
        raise exception 'not_allowed: not signed in' using errcode = '42501';
    end if;
    delete from public.workout_sessions
     where id = p_session_id
       and athlete_id = auth.uid()
       and finished_at > now() - interval '24 hours';
    if not found then
        raise exception 'not_allowed: not yours or older than 24 hours' using errcode = '42501';
    end if;
end
$$;

revoke all on function public.finish_workout(jsonb) from public, anon;
revoke all on function public.delete_workout(uuid) from public, anon;
grant execute on function public.finish_workout(jsonb) to authenticated;
grant execute on function public.delete_workout(uuid) to authenticated;

notify pgrst, 'reload schema';
