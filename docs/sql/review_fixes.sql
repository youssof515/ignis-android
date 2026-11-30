-- =====================================================================================
-- DATABASE REVIEW FIXES (IGNIS) — from docs/DATABASE_REVIEW.md
-- Idempotent: safe to run more than once. Run in the Supabase SQL Editor (new query, nothing selected).
-- =====================================================================================

-- -------------------------------------------------------------------------------------
-- F1 (HIGH) A user can change their own ROLE (athlete -> coach) through profiles UPDATE.
-- Fix: users may update only full_name. Gender is set once via set_my_gender() (SECURITY DEFINER,
-- not affected by these grants). Role never changes from the app.
-- -------------------------------------------------------------------------------------
revoke update on public.profiles from anon, authenticated;
grant update (full_name) on public.profiles to authenticated;

-- -------------------------------------------------------------------------------------
-- F2 (MEDIUM) Unlinking a coach leaves the athlete's program assignment ACTIVE,
-- so the athlete keeps seeing the old coach's program.
-- Fix: remove_link() also ends the active assignments between the two people.
-- -------------------------------------------------------------------------------------
create or replace function public.remove_link(p_other uuid)
returns void
language plpgsql
security definer
set search_path to ''
as $$
begin
  update public.program_assignments
     set status = 'ended'
   where status = 'active'
     and ((coach_id = auth.uid() and athlete_id = p_other)
       or (athlete_id = auth.uid() and coach_id = p_other));

  delete from public.coach_athletes
   where (coach_id = auth.uid() and athlete_id = p_other)
      or (athlete_id = auth.uid() and coach_id = p_other);
end;
$$;

-- -------------------------------------------------------------------------------------
-- F3 (MEDIUM) anon (not signed in) has every table privilege, including TRUNCATE, and can
-- execute every function. RLS blocks rows today, but this is one policy mistake away from a leak.
-- Fix: anon gets nothing it doesn't need; authenticated loses TRUNCATE / TRIGGER / REFERENCES.
-- program_assignments stays read-only for authenticated (writes only through the RPCs).
-- -------------------------------------------------------------------------------------
revoke all on all tables in schema public from anon;
revoke truncate, trigger, references on all tables in schema public from authenticated;

revoke execute on all functions in schema public from anon;
revoke execute on all functions in schema public from public;
grant execute on function public.accept_invite(text)                   to authenticated;
grant execute on function public.assign_program(uuid, uuid, date)       to authenticated;
grant execute on function public.coach_dashboard()                      to authenticated;
grant execute on function public.create_invite()                        to authenticated;
grant execute on function public.end_assignment(uuid)                   to authenticated;
grant execute on function public.is_coach()                             to authenticated;
grant execute on function public.is_my_athlete(uuid)                    to authenticated;
grant execute on function public.is_program_assigned_to_me(uuid)        to authenticated;
grant execute on function public.is_program_owner(uuid)                 to authenticated;
grant execute on function public.my_coach_id()                          to authenticated;
grant execute on function public.my_role()                              to authenticated;
grant execute on function public.program_of_day(uuid)                   to authenticated;
grant execute on function public.remove_link(uuid)                      to authenticated;
grant execute on function public.set_my_gender(text)                    to authenticated;
-- Trigger functions (handle_new_user, *_touch_program, programs_set_updated_at) need no grant:
-- triggers run them regardless of EXECUTE privilege.

-- New tables/functions created later by the postgres role: no automatic grants to anon.
alter default privileges in schema public revoke all on tables from anon;
alter default privileges in schema public revoke execute on functions from anon;
alter default privileges in schema public revoke execute on functions from public;

-- -------------------------------------------------------------------------------------
-- F4 (LOW) athlete_profiles.sex duplicates profiles.gender and drifted (the athlete1 bug).
-- Fix: the server always copies sex from profiles.gender (when gender is set).
-- -------------------------------------------------------------------------------------
create or replace function public.athlete_profiles_sync_sex()
returns trigger
language plpgsql
security definer
set search_path to ''
as $$
declare g text;
begin
  select gender into g from public.profiles where id = new.athlete_id;
  if g is not null then
    new.sex := g;
  end if;
  return new;
end;
$$;

drop trigger if exists athlete_profiles_sync_sex on public.athlete_profiles;
create trigger athlete_profiles_sync_sex
  before insert or update on public.athlete_profiles
  for each row execute function public.athlete_profiles_sync_sex();

update public.athlete_profiles ap
   set sex = p.gender
  from public.profiles p
 where p.id = ap.athlete_id and p.gender is not null and ap.sex is distinct from p.gender;

-- -------------------------------------------------------------------------------------
-- F5 (LOW) Missing indexes on columns used by policies / lookups.
-- -------------------------------------------------------------------------------------
create index if not exists invites_coach_idx        on public.invites (coach_id);
create index if not exists exercises_created_by_idx on public.exercises (created_by);

notify pgrst, 'reload schema';
