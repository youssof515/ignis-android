-- =====================================================================================
-- MISSION 14: AI food scanner (Beta) — ai_consents, scan_usage, consent RPCs, daily scan limit.
--
-- Idempotent (if not exists / drop policy if exists / create or replace). DON'T run from the app.
-- Relies on the existing helper public.my_role() and the table profiles.
-- The scanner itself is the Edge Function supabase/functions/scan-food (it holds the Gemini key; the app never does).
--
-- Who can do what:
--   ai_consents  signed-in user : SELECT own row. Writes ONLY via accept_scan_consent() (athletes) / revoke_scan_consent().
--   scan_usage   nobody signed in: RLS on, NO policies. Only the Edge Function's service role touches it,
--                                  through consume_scan() / refund_scan() (EXECUTE for service_role only).
--   my_scans_left()  signed-in user: how many scans are left today (UTC day) for themself.
--   anon : nothing.
--
-- Things worth knowing when you review:
--   * ACCOUNT DELETION IS NEVER BLOCKED: both tables reference profiles ON DELETE CASCADE (nothing else points at them).
--   * The daily limit lives in ONE place on the database side, public.scan_daily_limit() (= 10). The Edge Function
--     passes the same number to consume_scan(user, 10) (DAILY_LIMIT in scan-food/index.ts): change both together.
--   * "Day" = the UTC calendar day (not the phone's local day), for both consume_scan() and my_scans_left().
--   * consume_scan() is ONE statement (insert ... on conflict do update ... where count < limit), so two scans sent at the
--     same moment can never both take the last slot: the row lock serialises them.
--   * Over the limit consume_scan() raises 'daily_limit: …' (SQLSTATE P0001). The Edge Function looks for the
--     'daily_limit' prefix and answers 429.
--   * refund_scan() undoes one consume_scan() when Gemini fails after the scan was counted. It decrements TODAY's row
--     (never below 0). A scan counted at 23:59:59 UTC and refunded after midnight is not refunded (that day is over anyway).
--   * accept_scan_consent() stores the version the user just accepted (the text they saw) and the time; accepting again
--     updates both. The Edge Function requires version >= 1 (CURRENT_CONSENT_VERSION in index.ts).
--   * No photo, prompt or model answer is stored anywhere in the database.
--
-- Rollback (deletes every consent and the usage counters; the app then shows the consent screen again):
--   drop function if exists public.my_scans_left();
--   drop function if exists public.refund_scan(uuid);
--   drop function if exists public.consume_scan(uuid, int);
--   drop function if exists public.revoke_scan_consent();
--   drop function if exists public.accept_scan_consent(int);
--   drop function if exists public.scan_daily_limit();
--   drop table if exists public.scan_usage;  drop table if exists public.ai_consents;
-- =====================================================================================

-- -------------------------------------------------------------------------------------
-- Tables
-- -------------------------------------------------------------------------------------
create table if not exists public.ai_consents (
    user_id     uuid primary key references public.profiles (id) on delete cascade,
    version     int not null check (version between 1 and 1000),
    accepted_at timestamptz not null default now()
);

create table if not exists public.scan_usage (
    user_id uuid not null references public.profiles (id) on delete cascade,
    day     date not null,
    count   int  not null default 0 check (count >= 0),
    primary key (user_id, day)
);

alter table public.ai_consents enable row level security;
alter table public.scan_usage  enable row level security;

-- -------------------------------------------------------------------------------------
-- RLS
-- -------------------------------------------------------------------------------------
drop policy if exists ai_consents_select_own on public.ai_consents;
create policy ai_consents_select_own on public.ai_consents
    for select to authenticated
    using (user_id = auth.uid());

-- scan_usage: deliberately NO policies (the service role bypasses RLS; signed-in users read it only via my_scans_left()).

-- -------------------------------------------------------------------------------------
-- Table grants
-- -------------------------------------------------------------------------------------
revoke all on public.ai_consents from anon;
revoke all on public.scan_usage  from anon;

revoke insert, update, delete, truncate on public.ai_consents from authenticated;
revoke all                              on public.scan_usage  from authenticated;

grant select on public.ai_consents to authenticated;
grant select on public.ai_consents to service_role;                          -- the Edge Function checks the consent
grant select, insert, update on public.scan_usage to service_role;

-- -------------------------------------------------------------------------------------
-- scan_daily_limit(): the one place the database keeps the daily limit.
-- -------------------------------------------------------------------------------------
create or replace function public.scan_daily_limit()
returns int
language sql
immutable
set search_path = ''
as $$
    select 10;
$$;

revoke all on function public.scan_daily_limit() from public, anon;
grant execute on function public.scan_daily_limit() to authenticated, service_role;

-- -------------------------------------------------------------------------------------
-- accept_scan_consent(p_version): the signed-in ATHLETE accepts the scanner's consent text version p_version.
--   errors: 42501 not_allowed: …, 22023 invalid_consent: version
-- -------------------------------------------------------------------------------------
create or replace function public.accept_scan_consent(p_version int)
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
    if public.my_role()::text is distinct from 'athlete' then
        raise exception 'not_allowed: athletes only' using errcode = '42501';
    end if;
    if p_version is null or p_version not between 1 and 1000 then
        raise exception 'invalid_consent: version' using errcode = '22023';
    end if;

    insert into public.ai_consents (user_id, version, accepted_at)
    values (v_me, p_version, now())
    on conflict (user_id) do update
        set version = excluded.version, accepted_at = excluded.accepted_at;
end;
$$;

revoke all on function public.accept_scan_consent(int) from public, anon;
grant execute on function public.accept_scan_consent(int) to authenticated;

-- -------------------------------------------------------------------------------------
-- revoke_scan_consent(): deletes the caller's own consent (any signed-in user; a no-op when there is none).
-- -------------------------------------------------------------------------------------
create or replace function public.revoke_scan_consent()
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
    delete from public.ai_consents where user_id = v_me;
end;
$$;

revoke all on function public.revoke_scan_consent() from public, anon;
grant execute on function public.revoke_scan_consent() to authenticated;

-- -------------------------------------------------------------------------------------
-- consume_scan(p_user, p_limit): count one scan for p_user today (UTC) and return how many are LEFT after it.
--   Called only by the Edge Function with the service role (SECURITY INVOKER: the service role owns the rights).
--   errors: P0001 daily_limit: … (already at the limit), 22023 invalid_scan: …
-- -------------------------------------------------------------------------------------
create or replace function public.consume_scan(p_user uuid, p_limit int)
returns int
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_day   date := (now() at time zone 'utc')::date;
    v_count int;
begin
    if p_user is null then
        raise exception 'invalid_scan: user' using errcode = '22023';
    end if;
    if p_limit is null or p_limit not between 1 and 1000 then
        raise exception 'invalid_scan: limit' using errcode = '22023';
    end if;

    insert into public.scan_usage as u (user_id, day, count)
    values (p_user, v_day, 1)
    on conflict (user_id, day) do update
        set count = u.count + 1
        where u.count < p_limit
    returning u.count into v_count;

    if v_count is null then
        raise exception 'daily_limit: % scans per day', p_limit using errcode = 'P0001';
    end if;
    return greatest(p_limit - v_count, 0);
end;
$$;

revoke all on function public.consume_scan(uuid, int) from public, anon, authenticated;
grant execute on function public.consume_scan(uuid, int) to service_role;

-- -------------------------------------------------------------------------------------
-- refund_scan(p_user): undo one consume_scan() of today (UTC) when the AI call failed. Returns the new count (0 if no row).
-- -------------------------------------------------------------------------------------
create or replace function public.refund_scan(p_user uuid)
returns int
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_count int;
begin
    update public.scan_usage as u
       set count = greatest(u.count - 1, 0)
     where u.user_id = p_user
       and u.day = (now() at time zone 'utc')::date
    returning u.count into v_count;
    return coalesce(v_count, 0);
end;
$$;

revoke all on function public.refund_scan(uuid) from public, anon, authenticated;
grant execute on function public.refund_scan(uuid) to service_role;

-- -------------------------------------------------------------------------------------
-- my_scans_left(): scans left today (UTC) for the caller, 0..scan_daily_limit().
-- -------------------------------------------------------------------------------------
create or replace function public.my_scans_left()
returns int
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
    v_me   uuid := auth.uid();
    v_used int;
begin
    if v_me is null then
        raise exception 'not_allowed: not signed in' using errcode = '42501';
    end if;
    select su.count into v_used
      from public.scan_usage su
     where su.user_id = v_me
       and su.day = (now() at time zone 'utc')::date;
    return greatest(public.scan_daily_limit() - coalesce(v_used, 0), 0);
end;
$$;

revoke all on function public.my_scans_left() from public, anon;
grant execute on function public.my_scans_left() to authenticated;

notify pgrst, 'reload schema';

-- =====================================================================================
-- Checks to run after applying (replace the ids). Expected results in comments.
-- =====================================================================================
-- Objects:
--   select relname, relrowsecurity from pg_class where relname in ('ai_consents', 'scan_usage');   -- both true
--   select count(*) from pg_policies where tablename = 'ai_consents';                            -- 1
--   select count(*) from pg_policies where tablename = 'scan_usage';                             -- 0
--   select proname, prosecdef from pg_proc
--    where proname in ('accept_scan_consent', 'revoke_scan_consent', 'consume_scan', 'refund_scan', 'my_scans_left', 'scan_daily_limit')
--    order by proname;
--   -- accept_scan_consent t, consume_scan f, my_scans_left t, refund_scan f, revoke_scan_consent t, scan_daily_limit f
--   select has_function_privilege('authenticated', 'public.consume_scan(uuid, int)', 'execute');  -- false
--   select has_function_privilege('anon', 'public.my_scans_left()', 'execute');                   -- false
--   select has_function_privilege('service_role', 'public.consume_scan(uuid, int)', 'execute');   -- true
--
-- Consent (in the app / with a user's JWT):
--   As violet1 (athlete):  select public.accept_scan_consent(1);                 -- ok
--                          select version from public.ai_consents;               -- 1 (only her own row is visible)
--                          select public.revoke_scan_consent();                  -- ok, then 0 rows
--   As coach2 (coach):     select public.accept_scan_consent(1);                 -- 42501 not_allowed: athletes only
--   As violet1:            select public.accept_scan_consent(0);                 -- 22023 invalid_consent: version
--   As violet1:            insert into public.ai_consents values (auth.uid(), 1, now());   -- permission denied
--   As violet1:            select * from public.scan_usage;                      -- permission denied
--   As violet1:            select public.consume_scan(auth.uid(), 10);           -- permission denied for function
--   As violet1:            select public.my_scans_left();                        -- 10 on a fresh day
--
-- Daily limit (SQL editor as postgres, in a transaction, then ROLLBACK):
--   begin;
--     select public.consume_scan('<violet1_id>', 10);                            -- 9
--     select public.consume_scan('<violet1_id>', 10) from generate_series(1, 9); -- 8, 7, …, 0
--     select public.consume_scan('<violet1_id>', 10);                            -- P0001 daily_limit: 10 scans per day
--   rollback;
--   begin;
--     select public.consume_scan('<violet1_id>', 10);                            -- 9
--     select public.refund_scan('<violet1_id>');                                 -- 0 (count back to 0)
--     select public.refund_scan('<violet1_id>');                                 -- 0 (never below 0)
--   rollback;
--
-- Account deletion is never blocked (postgres, then ROLLBACK):
--   begin;
--     insert into public.ai_consents (user_id, version) values ('<violet1_id>', 1) on conflict do nothing;
--     select public.consume_scan('<violet1_id>', 10);
--     delete from public.profiles where id = '<violet1_id>';                     -- ok (real accounts: delete from auth.users)
--     select count(*) from public.ai_consents where user_id = '<violet1_id>';   -- 0
--     select count(*) from public.scan_usage  where user_id = '<violet1_id>';   -- 0
--   rollback;
--
-- As anon: permission denied for both tables and every function above.
