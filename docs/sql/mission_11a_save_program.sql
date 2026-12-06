-- =====================================================================================
-- MISSION 11a: save_program(p jsonb) — save a whole program tree in ONE transaction.
-- Replaces the app's multi-step save (insert/update program, delete days, insert days, insert exercises).
--
-- Idempotent (create or replace). DON'T run from the app; the owner runs it in the SQL Editor.
--
-- Payload (the app sends exactly this shape):
-- {
--   "id": "<uuid>" | null,            -- null = create; else update a program the caller owns
--   "name": "Push Pull Legs",         -- 1..60 chars after trim
--   "goal": "hypertrophy",            -- strength | hypertrophy | fat_loss | general
--   "weeks": 4,                       -- 1..16
--   "notes": "…" | null,
--   "days": [                         -- 1..7 days; day_index = position in this array (1-based)
--     { "title": "Push",
--       "exercises": [                -- position = position in this array (1-based)
--         { "exercise_id": "<uuid>", "sets": 3, "reps_min": 8, "reps_max": 12,
--           "rest_seconds": 90, "target_rpe": 8 | null, "notes": "…" | null } ] } ]
-- }
-- Returns the program id. is_archived is not touched by save (archive/restore stay separate).
--
-- Errors (the app maps them to friendly text, never shown raw):
--   42501 not_allowed: …   (not signed in, not a coach, or not the owner)
--   22023 invalid_program: <field>
-- =====================================================================================

create or replace function public.save_program(p jsonb)
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_me       uuid := auth.uid();
    v_id       uuid := nullif(p ->> 'id', '')::uuid;
    v_name     text := btrim(coalesce(p ->> 'name', ''));
    v_goal     text := p ->> 'goal';
    v_weeks    int  := (p ->> 'weeks')::int;
    v_notes    text := nullif(btrim(coalesce(p ->> 'notes', '')), '');
    v_days     jsonb := coalesce(p -> 'days', '[]'::jsonb);
    v_day      jsonb;
    v_ex       jsonb;
    v_day_id   uuid;
    v_day_i    int := 0;
    v_ex_i     int;
    v_sets     int;
    v_min      int;
    v_max      int;
    v_rest     int;
    v_rpe      numeric;
    v_exercise uuid;
begin
    -- who may save
    if v_me is null then
        raise exception 'not_allowed: not signed in' using errcode = '42501';
    end if;
    if not public.is_coach() then
        raise exception 'not_allowed: only coaches build programs' using errcode = '42501';
    end if;

    -- the same limits as the table checks
    if char_length(v_name) not between 1 and 60 then
        raise exception 'invalid_program: name' using errcode = '22023';
    end if;
    if v_goal is null or v_goal not in ('strength', 'hypertrophy', 'fat_loss', 'general') then
        raise exception 'invalid_program: goal' using errcode = '22023';
    end if;
    if v_weeks is null or v_weeks not between 1 and 16 then
        raise exception 'invalid_program: weeks' using errcode = '22023';
    end if;
    if jsonb_typeof(v_days) <> 'array' or jsonb_array_length(v_days) not between 1 and 7 then
        raise exception 'invalid_program: days' using errcode = '22023';
    end if;

    -- create, or update a program the caller owns
    if v_id is null then
        insert into public.programs (coach_id, name, goal, weeks, notes)
        values (v_me, v_name, v_goal, v_weeks, v_notes)
        returning id into v_id;
    else
        update public.programs
           set name = v_name, goal = v_goal, weeks = v_weeks, notes = v_notes
         where id = v_id and coach_id = v_me;
        if not found then
            raise exception 'not_allowed: not your program' using errcode = '42501';
        end if;
        -- replace the children (program_exercises go with their days by cascade)
        delete from public.program_days where program_id = v_id;
    end if;

    for v_day in select value from jsonb_array_elements(v_days)
    loop
        v_day_i := v_day_i + 1;
        insert into public.program_days (program_id, day_index, title)
        values (v_id, v_day_i, left(btrim(coalesce(v_day ->> 'title', '')), 30))
        returning id into v_day_id;

        v_ex_i := 0;
        for v_ex in select value from jsonb_array_elements(coalesce(v_day -> 'exercises', '[]'::jsonb))
        loop
            v_ex_i     := v_ex_i + 1;
            v_exercise := (v_ex ->> 'exercise_id')::uuid;
            v_sets     := (v_ex ->> 'sets')::int;
            v_min      := (v_ex ->> 'reps_min')::int;
            v_max      := (v_ex ->> 'reps_max')::int;
            v_rest     := coalesce((v_ex ->> 'rest_seconds')::int, 90);
            v_rpe      := nullif(v_ex ->> 'target_rpe', '')::numeric;

            -- the exercise must be one the coach can read: the library, or their own
            if not exists (
                select 1 from public.exercises e
                 where e.id = v_exercise
                   and (e.created_by is null or e.slug is not null or e.created_by = v_me)
            ) then
                raise exception 'invalid_program: exercise' using errcode = '22023';
            end if;
            if v_sets is null or v_sets not between 1 and 10 then
                raise exception 'invalid_program: sets' using errcode = '22023';
            end if;
            if v_min is null or v_max is null or v_min not between 1 and 50 or v_max not between 1 and 50 or v_min > v_max then
                raise exception 'invalid_program: reps' using errcode = '22023';
            end if;
            if v_rest not between 15 and 600 then
                raise exception 'invalid_program: rest' using errcode = '22023';
            end if;
            if v_rpe is not null and v_rpe not between 5 and 10 then
                raise exception 'invalid_program: rpe' using errcode = '22023';
            end if;

            insert into public.program_exercises
                (day_id, exercise_id, position, sets, reps_min, reps_max, rest_seconds, target_rpe, notes)
            values
                (v_day_id, v_exercise, v_ex_i, v_sets, v_min, v_max, v_rest, v_rpe,
                 nullif(btrim(coalesce(v_ex ->> 'notes', '')), ''));
        end loop;
    end loop;

    return v_id;
end
$$;

revoke all on function public.save_program(jsonb) from public, anon;
grant execute on function public.save_program(jsonb) to authenticated;

notify pgrst, 'reload schema';
