-- =====================================================================================
-- MISSION 10: Coach Program Builder (FULL: includes public.is_coach(); only coaches can create programs)
-- programs -> program_days -> program_exercises, program_assignments, RLS, RPCs.
--
-- Idempotent: safe to run more than once (create ... if not exists, drop policy if exists,
-- create or replace function). Run it in the Supabase SQL Editor.
--
-- Existing schema this file relies on (read from the app code):
--   public.coach_athletes(coach_id uuid, athlete_id uuid, created_at)   -- the coach <-> athlete link
--   public.exercises(id ...)                                             -- the read-only library
-- program_exercises.exercise_id gets the SAME type as exercises.id (read from the catalog below).
-- =====================================================================================

-- -------------------------------------------------------------------------------------
-- a) programs
-- -------------------------------------------------------------------------------------
create table if not exists public.programs (
    id          uuid primary key default gen_random_uuid(),
    coach_id    uuid not null references auth.users (id) on delete cascade,
    name        text not null check (char_length(btrim(name)) between 1 and 60),
    goal        text not null check (goal in ('strength', 'hypertrophy', 'fat_loss', 'general')),
    weeks       int  not null default 4 check (weeks between 1 and 16),
    notes       text,
    is_archived boolean not null default false,
    created_at  timestamptz not null default now(),
    updated_at  timestamptz not null default now()
);
create index if not exists programs_coach_idx on public.programs (coach_id);

-- -------------------------------------------------------------------------------------
-- b) program_days
-- -------------------------------------------------------------------------------------
create table if not exists public.program_days (
    id         uuid primary key default gen_random_uuid(),
    program_id uuid not null references public.programs (id) on delete cascade,
    day_index  int  not null check (day_index between 1 and 7),
    title      text not null default '',
    unique (program_id, day_index)
);

-- -------------------------------------------------------------------------------------
-- c) program_exercises  (exercise_id has the same type as exercises.id)
-- -------------------------------------------------------------------------------------
do $$
declare
    v_type text;
begin
    if to_regclass('public.program_exercises') is null then
        select format_type(a.atttypid, a.atttypmod)
          into v_type
          from pg_attribute a
         where a.attrelid = 'public.exercises'::regclass
           and a.attname = 'id'
           and not a.attisdropped;

        execute format($sql$
            create table public.program_exercises (
                id           uuid primary key default gen_random_uuid(),
                day_id       uuid not null references public.program_days (id) on delete cascade,
                exercise_id  %s not null references public.exercises (id),
                position     int  not null,
                sets         int  not null check (sets between 1 and 10),
                reps_min     int  not null check (reps_min between 1 and 50),
                reps_max     int  not null check (reps_max >= reps_min and reps_max <= 50),
                rest_seconds int  not null default 90 check (rest_seconds between 15 and 600),
                target_rpe   numeric(3,1) check (target_rpe between 5 and 10),
                notes        text,
                constraint program_exercises_day_position_key unique (day_id, position) deferrable initially deferred
            )$sql$, v_type);
    end if;
end
$$;
create index if not exists program_exercises_day_idx on public.program_exercises (day_id);

-- -------------------------------------------------------------------------------------
-- d) program_assignments  (one ACTIVE assignment per athlete)
-- -------------------------------------------------------------------------------------
create table if not exists public.program_assignments (
    id         uuid primary key default gen_random_uuid(),
    program_id uuid not null references public.programs (id) on delete cascade,
    coach_id   uuid not null references auth.users (id) on delete cascade,
    athlete_id uuid not null references auth.users (id) on delete cascade,
    start_date date not null default current_date,
    status     text not null default 'active' check (status in ('active', 'ended')),
    created_at timestamptz not null default now()
);
create unique index if not exists program_assignments_one_active_per_athlete
    on public.program_assignments (athlete_id) where status = 'active';
create index if not exists program_assignments_program_idx on public.program_assignments (program_id);
create index if not exists program_assignments_coach_idx on public.program_assignments (coach_id);

-- -------------------------------------------------------------------------------------
-- e) updated_at: on programs itself, and bumped by any change to its days or exercises
-- -------------------------------------------------------------------------------------
create or replace function public.programs_set_updated_at()
returns trigger
language plpgsql
as $$
begin
    new.updated_at := now();
    return new;
end
$$;

drop trigger if exists programs_set_updated_at on public.programs;
create trigger programs_set_updated_at
    before update on public.programs
    for each row execute function public.programs_set_updated_at();

create or replace function public.program_days_touch_program()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
    update public.programs set updated_at = now()
     where id = coalesce(new.program_id, old.program_id);
    return null;
end
$$;

drop trigger if exists program_days_touch_program on public.program_days;
create trigger program_days_touch_program
    after insert or update or delete on public.program_days
    for each row execute function public.program_days_touch_program();

create or replace function public.program_exercises_touch_program()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
    update public.programs p set updated_at = now()
      from public.program_days d
     where d.id = coalesce(new.day_id, old.day_id)
       and p.id = d.program_id;
    return null;
end
$$;

drop trigger if exists program_exercises_touch_program on public.program_exercises;
create trigger program_exercises_touch_program
    after insert or update or delete on public.program_exercises
    for each row execute function public.program_exercises_touch_program();

-- -------------------------------------------------------------------------------------
-- f) Row Level Security
-- Helper functions are SECURITY DEFINER so policies do not recurse through each other's RLS.
-- -------------------------------------------------------------------------------------
create or replace function public.is_program_owner(p_program_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
    select exists (select 1 from public.programs where id = p_program_id and coach_id = auth.uid());
$$;

create or replace function public.is_program_assigned_to_me(p_program_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
    select exists (
        select 1 from public.program_assignments
         where program_id = p_program_id and athlete_id = auth.uid() and status = 'active'
    );
$$;

create or replace function public.program_of_day(p_day_id uuid)
returns uuid
language sql
stable
security definer
set search_path = public
as $$
    select program_id from public.program_days where id = p_day_id;
$$;

revoke all on function public.is_program_owner(uuid) from public;
revoke all on function public.is_program_assigned_to_me(uuid) from public;
revoke all on function public.program_of_day(uuid) from public;
grant execute on function public.is_program_owner(uuid) to authenticated;
grant execute on function public.is_program_assigned_to_me(uuid) to authenticated;
grant execute on function public.program_of_day(uuid) to authenticated;

create or replace function public.is_coach()
returns boolean
language sql
stable
security definer
set search_path = public
as $$
    select exists (select 1 from public.profiles where id = auth.uid() and role::text = 'coach');
$$;
revoke all on function public.is_coach() from public;
grant execute on function public.is_coach() to authenticated;

alter table public.programs            enable row level security;
alter table public.program_days        enable row level security;
alter table public.program_exercises   enable row level security;
alter table public.program_assignments enable row level security;

-- programs: the owner coach does everything; an athlete can only read a program actively assigned to them.
drop policy if exists programs_owner_all on public.programs;
create policy programs_owner_all on public.programs
    for all to authenticated
    using (coach_id = auth.uid())
    with check (coach_id = auth.uid() and public.is_coach());

drop policy if exists programs_athlete_select on public.programs;
create policy programs_athlete_select on public.programs
    for select to authenticated
    using (public.is_program_assigned_to_me(id));

-- program_days
drop policy if exists program_days_owner_all on public.program_days;
create policy program_days_owner_all on public.program_days
    for all to authenticated
    using (public.is_program_owner(program_id))
    with check (public.is_program_owner(program_id));

drop policy if exists program_days_athlete_select on public.program_days;
create policy program_days_athlete_select on public.program_days
    for select to authenticated
    using (public.is_program_assigned_to_me(program_id));

-- program_exercises
drop policy if exists program_exercises_owner_all on public.program_exercises;
create policy program_exercises_owner_all on public.program_exercises
    for all to authenticated
    using (public.is_program_owner(public.program_of_day(day_id)))
    with check (public.is_program_owner(public.program_of_day(day_id)));

drop policy if exists program_exercises_athlete_select on public.program_exercises;
create policy program_exercises_athlete_select on public.program_exercises
    for select to authenticated
    using (public.is_program_assigned_to_me(public.program_of_day(day_id)));

-- program_assignments: read by its coach or its athlete. NO insert/update/delete policies:
-- assignments change only through the RPCs below.
drop policy if exists program_assignments_select on public.program_assignments;
create policy program_assignments_select on public.program_assignments
    for select to authenticated
    using (coach_id = auth.uid() or athlete_id = auth.uid());

revoke insert, update, delete on public.program_assignments from anon, authenticated;

-- -------------------------------------------------------------------------------------
-- g) RPCs
-- -------------------------------------------------------------------------------------
create or replace function public.assign_program(p_program_id uuid, p_athlete_id uuid, p_start_date date default current_date)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
    v_me uuid := auth.uid();
    v_id uuid;
begin
    if v_me is null then
        raise exception 'Not signed in' using errcode = '42501';
    end if;
    if not exists (select 1 from public.programs where id = p_program_id and coach_id = v_me) then
        raise exception 'Not allowed: not your program' using errcode = '42501';
    end if;
    if exists (select 1 from public.programs where id = p_program_id and is_archived) then
        raise exception 'Program is archived' using errcode = '22023';
    end if;
    if not exists (select 1 from public.coach_athletes where coach_id = v_me and athlete_id = p_athlete_id) then
        raise exception 'Not allowed: athlete is not linked to you' using errcode = '42501';
    end if;

    update public.program_assignments
       set status = 'ended'
     where athlete_id = p_athlete_id and status = 'active';

    insert into public.program_assignments (program_id, coach_id, athlete_id, start_date, status)
    values (p_program_id, v_me, p_athlete_id, coalesce(p_start_date, current_date), 'active')
    returning id into v_id;

    return v_id;
end
$$;

create or replace function public.end_assignment(p_assignment_id uuid)
returns void
language plpgsql
security definer
set search_path = public
as $$
begin
    if auth.uid() is null then
        raise exception 'Not signed in' using errcode = '42501';
    end if;
    update public.program_assignments
       set status = 'ended'
     where id = p_assignment_id and coach_id = auth.uid();
    if not found then
        raise exception 'Not allowed: not your assignment' using errcode = '42501';
    end if;
end
$$;

revoke all on function public.assign_program(uuid, uuid, date) from public;
revoke all on function public.end_assignment(uuid) from public;
grant execute on function public.assign_program(uuid, uuid, date) to authenticated;
grant execute on function public.end_assignment(uuid) to authenticated;

-- -------------------------------------------------------------------------------------
-- h) reload the PostgREST schema cache
-- -------------------------------------------------------------------------------------
notify pgrst, 'reload schema';
