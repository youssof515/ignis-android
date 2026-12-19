-- =====================================================================================
-- MISSION 13a: Nutrition — foods, nutrition_targets, food_logs, RLS, set_nutrition_targets(), search_foods().
--
-- Idempotent (if not exists / drop policy if exists / create or replace). DON'T run from the app.
-- Relies on existing helpers: public.my_role(), public.my_coach_id(), public.is_my_athlete(uuid)
-- and the tables profiles, coach_athletes(coach_id, athlete_id).
-- The seed data is in mission_13b_foods_seed.sql (run this file first).
--
-- Who can do what:
--   foods           athlete / coach : SELECT the library (created_by is null) + custom foods that are their own
--                                     or belong to the person they are linked with (coach <-> athlete)
--                                     INSERT custom foods only (source = 'custom', created_by = me). No update/delete.
--   nutrition_targets athlete + linked coach : SELECT. Writes ONLY via set_nutrition_targets()
--                                     (the athlete's linked coach, or the athlete when they have NO coach).
--   food_logs       athlete : SELECT own; INSERT / UPDATE / DELETE own rows, only for days in the last 7 days
--                   linked coach : SELECT only
--   anyone else / anon : nothing.
--
-- Things worth knowing when you review:
--   * ACCOUNT DELETION IS NEVER BLOCKED by these tables (Play Store "Delete my account"):
--       - food_logs.food_id is nullable, ON DELETE SET NULL (a deleted custom food keeps the log row);
--       - food_logs keeps its own snapshot (food_name, grams, kcal, protein_g, carbs_g, fat_g), so it stays readable;
--       - nutrition_targets.set_by is nullable, ON DELETE SET NULL (the coach who set the targets may delete their account).
--   * food_logs for a LIBRARY / CUSTOM food (food_id not null): food_name and the macros are a SNAPSHOT filled by a trigger
--     (food row x grams / 100); whatever the client sends is ignored. grams is required.
--     Later edits or deletion of the food never change old logs.
--   * QUICK ADD (kcal + macros only, no food row): food_id = null AND grams = null; food_name defaults to 'Quick add';
--     the client's macros are kept after validation (kcal 0-5000, each macro 0-500). No "Quick add" rows in foods.
--   * When a food is deleted the FK sets food_id to null on the logs; the trigger then keeps the old snapshot
--     (including grams), so the row still reads as "<food_name> <grams> g".
--   * Idempotency: client_id is unique; the app upserts (on_conflict = client_id). athlete_id and client_id of an existing
--     row can never be changed (trigger).
--   * Day window: eaten_on is the PHONE's local date, the server only checks current_date - 7 .. current_date + 1
--     (one day of slack for time zones).
--   * foods.external_key (not in your column list) is a stable key for idempotent seeding: 'usda:<fdc_id>' / 'ignis:<slug>'.
--     NULL for custom foods.
--
-- Rollback (nothing else depends on these objects yet; dropping food_logs / nutrition_targets DELETES the athletes' logs and targets,
-- so only use it before the app has shipped these tables):
--   drop function if exists public.search_foods(text, int);
--   drop function if exists public.set_nutrition_targets(uuid, int, int, int, int, boolean);
--   drop table if exists public.food_logs;  drop table if exists public.nutrition_targets;  drop table if exists public.foods;
--   drop function if exists public.food_log_snapshot();  drop function if exists public.can_see_food_owner(uuid);
-- =====================================================================================

-- Trigram search lives in the "extensions" schema on Supabase.
create extension if not exists pg_trgm with schema extensions;

-- -------------------------------------------------------------------------------------
-- Tables
-- -------------------------------------------------------------------------------------
create table if not exists public.foods (
    id           uuid primary key default gen_random_uuid(),
    name         text not null check (char_length(btrim(name)) between 2 and 80),
    brand        text null check (brand is null or char_length(brand) <= 80),
    source       text not null check (source in ('usda', 'ignis', 'custom')),
    external_key text null unique,
    kcal_100g    numeric(6,1) not null check (kcal_100g    between 0 and 900),
    protein_100g numeric(5,1) not null check (protein_100g between 0 and 100),
    carbs_100g   numeric(5,1) not null check (carbs_100g   between 0 and 100),
    fat_100g     numeric(5,1) not null check (fat_100g     between 0 and 100),
    serving_g    numeric(6,1) null check (serving_g is null or serving_g between 1 and 2000),
    serving_name text null check (serving_name is null or char_length(serving_name) <= 40),
    created_by   uuid null references public.profiles (id) on delete cascade,
    created_at   timestamptz not null default now(),
    -- library rows (usda / ignis) have no owner; custom rows always have one
    constraint foods_owner_check check ((source = 'custom') = (created_by is not null))
);

create table if not exists public.nutrition_targets (
    athlete_id uuid primary key references public.profiles (id) on delete cascade,
    kcal       int not null check (kcal between 800 and 6000),
    protein_g  int not null check (protein_g between 0 and 600),
    carbs_g    int not null check (carbs_g   between 0 and 1000),
    fat_g      int not null check (fat_g     between 0 and 400),
    -- NULL after the coach deleted their account (ON DELETE SET NULL): never block account deletion
    set_by     uuid null references public.profiles (id) on delete set null,
    auto       boolean not null default false,
    updated_at timestamptz not null default now()
);

create table if not exists public.food_logs (
    id         uuid primary key default gen_random_uuid(),
    athlete_id uuid not null references public.profiles (id) on delete cascade,
    client_id  uuid not null unique,
    eaten_on   date not null,
    meal       text not null check (meal in ('breakfast', 'lunch', 'dinner', 'snack')),
    -- NULL = quick add, or the food (a custom food) was deleted; the snapshot below always stays
    food_id    uuid null references public.foods (id) on delete set null,
    -- NULL only for a quick add (or when that already was the case)
    grams      numeric(6,1) null check (grams is null or grams between 1 and 3000),
    -- snapshot, filled / kept by the trigger below (no defaults: a quick add must send its macros)
    food_name  text not null check (char_length(food_name) between 2 and 80),
    kcal       numeric(7,1) not null,
    protein_g  numeric(6,1) not null,
    carbs_g    numeric(6,1) not null,
    fat_g      numeric(6,1) not null,
    source     text not null default 'manual' check (source in ('manual', 'scan')),
    created_at timestamptz not null default now()
);

-- -------------------------------------------------------------------------------------
-- Indexes
-- -------------------------------------------------------------------------------------
create index if not exists foods_name_trgm_idx on public.foods using gin (lower(name) extensions.gin_trgm_ops);
create index if not exists foods_created_by_idx on public.foods (created_by) where created_by is not null;
create index if not exists food_logs_athlete_day_idx on public.food_logs (athlete_id, eaten_on desc);
create index if not exists food_logs_food_idx on public.food_logs (food_id);

-- -------------------------------------------------------------------------------------
-- Helper: may I see custom foods created by this person? (me, my coach, or my athletes)
-- SECURITY DEFINER so the policy does not depend on coach_athletes policies.
-- -------------------------------------------------------------------------------------
create or replace function public.can_see_food_owner(p_owner uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
    select p_owner is not null and (
        p_owner = auth.uid()
        or exists (
            select 1 from public.coach_athletes ca
             where (ca.coach_id = auth.uid() and ca.athlete_id = p_owner)
                or (ca.athlete_id = auth.uid() and ca.coach_id = p_owner)
        )
    );
$$;

revoke all on function public.can_see_food_owner(uuid) from public, anon;
grant execute on function public.can_see_food_owner(uuid) to authenticated;

-- -------------------------------------------------------------------------------------
-- Trigger: food_logs snapshot + immutability of athlete_id / client_id
-- Runs as the caller, so a food must be visible to the caller (library, own, or linked person's custom food).
--   food_id not null (insert / update) : grams required; food_name + macros = food x grams / 100 (client values ignored)
--   update, food_id becomes null from a value (the FK set null after the food's owner deleted their account,
--     or a client trying it)                : keep the OLD snapshot (food_name, grams, macros)
--   food_id null on insert, or on update of a row that already was null = QUICK ADD:
--                                            grams must be null; food_name defaults to 'Quick add';
--                                            the client's macros are kept after validation
-- -------------------------------------------------------------------------------------
create or replace function public.food_log_snapshot()
returns trigger
language plpgsql
set search_path = ''
as $$
declare
    f public.foods%rowtype;
begin
    if tg_op = 'UPDATE' and (new.athlete_id is distinct from old.athlete_id or new.client_id is distinct from old.client_id) then
        raise exception 'invalid_food_log: athlete_id and client_id cannot change' using errcode = '22023';
    end if;

    if new.food_id is not null then
        if new.grams is null then
            raise exception 'invalid_food_log: grams' using errcode = '22023';
        end if;
        select * into f from public.foods where id = new.food_id;
        if not found then
            raise exception 'invalid_food_log: unknown food' using errcode = '22023';
        end if;
        new.food_name := f.name;
        new.kcal      := round(f.kcal_100g    * new.grams / 100.0, 1);
        new.protein_g := round(f.protein_100g * new.grams / 100.0, 1);
        new.carbs_g   := round(f.carbs_100g   * new.grams / 100.0, 1);
        new.fat_g     := round(f.fat_100g     * new.grams / 100.0, 1);

    elsif tg_op = 'UPDATE' and old.food_id is not null then
        -- food_id was set to null (the food was deleted): keep the snapshot exactly as it was
        new.food_name := old.food_name;
        new.grams     := old.grams;
        new.kcal      := old.kcal;
        new.protein_g := old.protein_g;
        new.carbs_g   := old.carbs_g;
        new.fat_g     := old.fat_g;

    else
        -- quick add
        if new.grams is not null then
            raise exception 'invalid_food_log: grams must be empty for a quick add' using errcode = '22023';
        end if;
        new.food_name := coalesce(nullif(btrim(new.food_name), ''), 'Quick add');
        if new.kcal is null or new.kcal not between 0 and 5000 then
            raise exception 'invalid_food_log: kcal' using errcode = '22023';
        end if;
        if new.protein_g is null or new.protein_g not between 0 and 500 then
            raise exception 'invalid_food_log: protein_g' using errcode = '22023';
        end if;
        if new.carbs_g is null or new.carbs_g not between 0 and 500 then
            raise exception 'invalid_food_log: carbs_g' using errcode = '22023';
        end if;
        if new.fat_g is null or new.fat_g not between 0 and 500 then
            raise exception 'invalid_food_log: fat_g' using errcode = '22023';
        end if;
    end if;
    return new;
end;
$$;

revoke all on function public.food_log_snapshot() from public, anon;

drop trigger if exists food_logs_snapshot on public.food_logs;
create trigger food_logs_snapshot
    before insert or update on public.food_logs
    for each row execute function public.food_log_snapshot();

-- -------------------------------------------------------------------------------------
-- RLS
-- -------------------------------------------------------------------------------------
alter table public.foods             enable row level security;
alter table public.nutrition_targets enable row level security;
alter table public.food_logs         enable row level security;

-- foods
drop policy if exists foods_read on public.foods;
create policy foods_read on public.foods
    for select to authenticated
    using (created_by is null or public.can_see_food_owner(created_by));

drop policy if exists foods_insert_custom on public.foods;
create policy foods_insert_custom on public.foods
    for insert to authenticated
    with check (source = 'custom' and created_by = auth.uid() and external_key is null);

-- nutrition_targets (read only; writes through set_nutrition_targets)
drop policy if exists nutrition_targets_read on public.nutrition_targets;
create policy nutrition_targets_read on public.nutrition_targets
    for select to authenticated
    using (athlete_id = auth.uid() or public.is_my_athlete(athlete_id));

-- food_logs
drop policy if exists food_logs_read on public.food_logs;
create policy food_logs_read on public.food_logs
    for select to authenticated
    using (athlete_id = auth.uid() or public.is_my_athlete(athlete_id));

drop policy if exists food_logs_insert on public.food_logs;
create policy food_logs_insert on public.food_logs
    for insert to authenticated
    with check (
        athlete_id = auth.uid()
        and public.my_role()::text = 'athlete'
        and eaten_on between current_date - 7 and current_date + 1
    );

drop policy if exists food_logs_update on public.food_logs;
create policy food_logs_update on public.food_logs
    for update to authenticated
    using (
        athlete_id = auth.uid()
        and public.my_role()::text = 'athlete'
        and eaten_on between current_date - 7 and current_date + 1
    )
    with check (
        athlete_id = auth.uid()
        and public.my_role()::text = 'athlete'
        and eaten_on between current_date - 7 and current_date + 1
    );

drop policy if exists food_logs_delete on public.food_logs;
create policy food_logs_delete on public.food_logs
    for delete to authenticated
    using (
        athlete_id = auth.uid()
        and public.my_role()::text = 'athlete'
        and eaten_on between current_date - 7 and current_date + 1
    );

-- -------------------------------------------------------------------------------------
-- Grants: authenticated only, nothing to anon
-- -------------------------------------------------------------------------------------
revoke all on public.foods             from anon;
revoke all on public.nutrition_targets from anon;
revoke all on public.food_logs         from anon;

revoke insert, update, delete, truncate on public.foods             from authenticated;
revoke insert, update, delete, truncate on public.nutrition_targets from authenticated;
revoke truncate                          on public.food_logs         from authenticated;

grant select on public.foods             to authenticated;
grant insert on public.foods             to authenticated;
grant select on public.nutrition_targets to authenticated;
grant select, insert, update, delete on public.food_logs to authenticated;

-- -------------------------------------------------------------------------------------
-- set_nutrition_targets(p_athlete, p_kcal, p_protein, p_carbs, p_fat, p_auto)
--   allowed: the athlete's linked coach, OR the athlete themself when they have NO coach.
--   errors : 42501 not_allowed: …, 22023 invalid_targets: <field>
-- -------------------------------------------------------------------------------------
create or replace function public.set_nutrition_targets(
    p_athlete uuid,
    p_kcal    int,
    p_protein int,
    p_carbs   int,
    p_fat     int,
    p_auto    boolean default false
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_me uuid := auth.uid();
begin
    if v_me is null then
        raise exception 'not_allowed: not signed in' using errcode = '42501';
    end if;
    if p_athlete is null then
        raise exception 'invalid_targets: athlete' using errcode = '22023';
    end if;

    if exists (select 1 from public.coach_athletes where coach_id = v_me and athlete_id = p_athlete) then
        null; -- the linked coach
    elsif v_me = p_athlete
          and public.my_role()::text = 'athlete'
          and not exists (select 1 from public.coach_athletes where athlete_id = p_athlete) then
        null; -- an athlete without a coach
    else
        raise exception 'not_allowed: cannot set targets for this athlete' using errcode = '42501';
    end if;

    if p_kcal is null or p_kcal not between 800 and 6000 then
        raise exception 'invalid_targets: kcal' using errcode = '22023';
    end if;
    if p_protein is null or p_protein not between 0 and 600 then
        raise exception 'invalid_targets: protein' using errcode = '22023';
    end if;
    if p_carbs is null or p_carbs not between 0 and 1000 then
        raise exception 'invalid_targets: carbs' using errcode = '22023';
    end if;
    if p_fat is null or p_fat not between 0 and 400 then
        raise exception 'invalid_targets: fat' using errcode = '22023';
    end if;

    insert into public.nutrition_targets (athlete_id, kcal, protein_g, carbs_g, fat_g, set_by, auto, updated_at)
    values (p_athlete, p_kcal, p_protein, p_carbs, p_fat, v_me, coalesce(p_auto, false), now())
    on conflict (athlete_id) do update
        set kcal = excluded.kcal, protein_g = excluded.protein_g, carbs_g = excluded.carbs_g,
            fat_g = excluded.fat_g, set_by = excluded.set_by, auto = excluded.auto, updated_at = now();
end;
$$;

revoke all on function public.set_nutrition_targets(uuid, int, int, int, int, boolean) from public, anon;
grant execute on function public.set_nutrition_targets(uuid, int, int, int, int, boolean) to authenticated;

-- -------------------------------------------------------------------------------------
-- search_foods(p_q, p_limit): read-only (SECURITY INVOKER, so foods RLS decides what is visible).
-- The user's text is matched literally: \ % _ are escaped for LIKE (LIKE ... ESCAPE '\'), so typing "%" or "_" finds nothing special.
-- Filter: substring match OR the trigram operator % (uses the GIN index); similarity() is used for ordering only.
-- Order: name starts with the query, then word starts, then trigram similarity, then shorter names.
-- The app puts "recent / frequent" foods first on its own side (from the athlete's own logs).
-- -------------------------------------------------------------------------------------
create or replace function public.search_foods(p_q text, p_limit int default 30)
returns setof public.foods
language sql
stable
security invoker
set search_path = ''
as $$
    with q as (
        select lower(btrim(coalesce(p_q, '')))                                                   as t,
               replace(replace(replace(lower(btrim(coalesce(p_q, ''))), '\', '\\'), '%', '\%'), '_', '\_') as e
    )
    select f.*
      from public.foods f, q
     where length(q.t) >= 2
       and (lower(f.name) like ('%' || q.e || '%') escape '\'
            or lower(f.name) operator(extensions.%) q.t)
     order by (lower(f.name) like (q.e || '%') escape '\') desc,
              (lower(f.name) like ('% ' || q.e || '%') escape '\') desc,
              extensions.similarity(lower(f.name), q.t) desc,
              char_length(f.name) asc
     limit greatest(1, least(coalesce(p_limit, 30), 50));
$$;

revoke all on function public.search_foods(text, int) from public, anon;
grant execute on function public.search_foods(text, int) to authenticated;

notify pgrst, 'reload schema';

-- =====================================================================================
-- Checks to run after applying (replace the ids). Expected results in comments.
-- =====================================================================================
-- select count(*) from public.foods;                                  -- 0 until 13b is run, then ~340
-- select * from public.search_foods('lab');                           -- labneh first (after 13b)
-- As coach2 (linked to violet1):  select public.set_nutrition_targets('<violet1_id>', 2000, 140, 220, 60, true);   -- ok
-- As violet1 (has a coach):       select public.set_nutrition_targets('<violet1_id>', 1500, 100, 150, 50, false); -- 42501 not_allowed
-- As coach1 (not linked):         select public.set_nutrition_targets('<violet1_id>', 2000, 140, 220, 60, true);   -- 42501 not_allowed
-- As an athlete WITHOUT a coach:  the same call for themself succeeds
-- As violet1: insert into public.food_logs (athlete_id, client_id, eaten_on, meal, food_id, grams)
--             values (auth.uid(), gen_random_uuid(), current_date, 'lunch', '<food_id>', 150);   -- ok, macros filled by the trigger
-- As violet1: the same with eaten_on = current_date - 10                                         -- row-level security violation
-- As violet1: update public.food_logs set kcal = 1 where id = '<log_id>';                       -- ok but kcal is recomputed
-- As coach2: select * from public.food_logs where athlete_id = '<violet1_id>';                  -- violet1's rows (read-only)
-- As coach2: insert / update / delete on food_logs                                              -- refused
-- As coach1: select * from public.food_logs / nutrition_targets where athlete_id = '<violet1_id>'; -- 0 rows
-- As anon: permission denied for all three tables and both functions.
--
-- Quick add (as violet1; food_id and grams are null, the client's macros are kept):
--   insert into public.food_logs (athlete_id, client_id, eaten_on, meal, food_id, grams, food_name, kcal, protein_g, carbs_g, fat_g)
--   values (auth.uid(), gen_random_uuid(), current_date, 'snack', null, null, null, 250, 10, 30, 8);   -- ok, food_name = 'Quick add'
--   the same with grams = 150                                                                           -- 22023 invalid_food_log: grams must be empty for a quick add
--   the same with kcal = 6000, or a null macro                                                          -- 22023 invalid_food_log: kcal (or the macro)
--
-- Account deletion is never blocked. Run as postgres (SQL editor), each block in its own transaction, then ROLLBACK:
--   (a) a custom food's owner deletes their account; the log keeps its snapshot:
--       begin;
--         insert into public.foods (name, source, kcal_100g, protein_100g, carbs_100g, fat_100g, created_by)
--           values ('Check food', 'custom', 200, 10, 20, 5, '<coach2_id>') returning id;                -- = <food_id>
--         insert into public.food_logs (athlete_id, client_id, eaten_on, meal, food_id, grams)
--           values ('<violet1_id>', gen_random_uuid(), current_date, 'lunch', '<food_id>', 150);
--         delete from public.profiles where id = '<coach2_id>';       -- (real accounts: delete from auth.users, which cascades)
--         select food_id, food_name, grams, kcal, protein_g from public.food_logs
--          where athlete_id = '<violet1_id>' and food_name = 'Check food';   -- food_id NULL, 'Check food', 150, 300.0, 15.0
--       rollback;
--   (b) a coach who set targets deletes their account; the targets stay:
--       begin;
--         insert into public.nutrition_targets (athlete_id, kcal, protein_g, carbs_g, fat_g, set_by, auto)
--           values ('<violet1_id>', 2000, 140, 220, 60, '<coach2_id>', true)
--           on conflict (athlete_id) do update set set_by = excluded.set_by;
--         delete from public.profiles where id = '<coach2_id>';
--         select kcal, set_by from public.nutrition_targets where athlete_id = '<violet1_id>';    -- 2000, NULL
--       rollback;
--
-- search_foods: select name from public.search_foods('%a');  -- only names containing a literal "%a" (none), not everything with an a
--               select name from public.search_foods('%%');   -- 0 rows;  search_foods('_x') does not match every 2-letter name
--               select * from public.search_foods('ab\');   -- no error, 0 rows (a trailing backslash is escaped)
