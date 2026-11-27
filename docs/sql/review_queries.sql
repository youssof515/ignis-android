-- =====================================================================================
-- DATABASE REVIEW: read-only queries (SELECT only; nothing is changed).
-- Run each block in the Supabase SQL Editor and paste the results back.
-- Tip: the editor shows only the LAST statement's result, so run the blocks one at a time
-- (select a block, then Run), or copy each result table as CSV.
-- =====================================================================================

-- 1) Tables and columns in public: type, nullable, default
select c.table_name, c.ordinal_position as pos, c.column_name,
       c.data_type, c.udt_name, c.is_nullable, c.column_default
  from information_schema.columns c
  join information_schema.tables t on t.table_schema = c.table_schema and t.table_name = c.table_name
 where c.table_schema = 'public' and t.table_type = 'BASE TABLE'
 order by c.table_name, c.ordinal_position;

-- 2) Constraints in public: PK, FK, UNIQUE, CHECK, with their definition
select conrelid::regclass as table_name, conname, contype,
       pg_get_constraintdef(oid) as definition, condeferrable, condeferred
  from pg_constraint
 where connamespace = 'public'::regnamespace
 order by conrelid::regclass::text, contype, conname;

-- 3) RLS: every public table, RLS on/forced, and how many policies it has
select c.relname as table_name, c.relrowsecurity as rls_enabled, c.relforcerowsecurity as rls_forced,
       (select count(*) from pg_policies p where p.schemaname = 'public' and p.tablename = c.relname) as policies
  from pg_class c
 where c.relnamespace = 'public'::regnamespace and c.relkind in ('r', 'p')
 order by c.relrowsecurity, c.relname;

-- 4) Every policy
select tablename, policyname, cmd, roles, permissive, qual as using_expr, with_check
  from pg_policies
 where schemaname = 'public'
 order by tablename, cmd, policyname;

-- 5) Functions in public: security definer?, search_path set?, who may execute
select p.proname as function_name,
       pg_get_function_identity_arguments(p.oid) as args,
       p.prosecdef as security_definer,
       coalesce((select string_agg(cfg, ', ') from unnest(p.proconfig) cfg), '') as config,
       has_function_privilege('anon', p.oid, 'EXECUTE') as anon_can_execute,
       has_function_privilege('authenticated', p.oid, 'EXECUTE') as authenticated_can_execute,
       l.lanname as language
  from pg_proc p
  join pg_language l on l.oid = p.prolang
 where p.pronamespace = 'public'::regnamespace
 order by p.proname;

-- 6) Function bodies (for the definer ones and triggers; long text)
select p.proname as function_name, pg_get_functiondef(p.oid) as definition
  from pg_proc p
 where p.pronamespace = 'public'::regnamespace
 order by p.proname;

-- 7) Triggers on public tables AND on auth.users (handle_new_user)
select event_object_schema as schema, event_object_table as table_name, trigger_name,
       action_timing, string_agg(event_manipulation, ', ' order by event_manipulation) as events,
       action_statement
  from information_schema.triggers
 where event_object_schema in ('public', 'auth')
 group by 1, 2, 3, 4, 6
 order by 1, 2, 3;

-- 8) Table grants for anon and authenticated
select table_name, grantee, string_agg(privilege_type, ', ' order by privilege_type) as privileges
  from information_schema.role_table_grants
 where table_schema = 'public' and grantee in ('anon', 'authenticated')
 group by table_name, grantee
 order by table_name, grantee;

-- 9) Indexes
select tablename, indexname, indexdef
  from pg_indexes
 where schemaname = 'public'
 order by tablename, indexname;

-- 10) Views in public (views can bypass RLS unless security_invoker is set)
select c.relname as view_name, c.reloptions
  from pg_class c
 where c.relnamespace = 'public'::regnamespace and c.relkind in ('v', 'm')
 order by c.relname;

-- 11) Data sanity: values the app relies on (counts only, no personal data)
select 'profiles.role' as what, role::text as value, count(*) from public.profiles group by role
union all
select 'profiles.gender', coalesce(gender::text, '(null)'), count(*) from public.profiles group by gender
order by 1, 2;

-- 12) Athletes with more than one coach (the app assumes at most one)
select athlete_id, count(*) as coaches
  from public.coach_athletes
 group by athlete_id
having count(*) > 1;
