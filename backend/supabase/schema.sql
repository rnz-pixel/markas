-- Markas backend schema (Supabase Postgres + Auth + RLS)
-- Run once in the Supabase dashboard SQL editor.
-- The app only ever uses the publishable key; every table is protected by RLS.

create extension if not exists pgcrypto;

-- Profile per authenticated user
create table if not exists public.profiles (
  id uuid primary key references auth.users (id) on delete cascade,
  display_name text not null default '',
  created_at timestamptz not null default now()
);

create table if not exists public.teams (
  id uuid primary key default gen_random_uuid(),
  name text not null,
  owner_id uuid not null references public.profiles (id) on delete cascade,
  created_at timestamptz not null default now()
);

create table if not exists public.team_members (
  team_id uuid not null references public.teams (id) on delete cascade,
  user_id uuid not null references public.profiles (id) on delete cascade,
  role text not null default 'member' check (role in ('owner', 'admin', 'member')),
  joined_at timestamptz not null default now(),
  primary key (team_id, user_id)
);

-- Division rooms inside a team
create table if not exists public.rooms (
  id uuid primary key default gen_random_uuid(),
  team_id uuid not null references public.teams (id) on delete cascade,
  name text not null,
  created_at timestamptz not null default now()
);

create table if not exists public.messages (
  id uuid primary key default gen_random_uuid(),
  room_id uuid not null references public.rooms (id) on delete cascade,
  author_id uuid not null references public.profiles (id) on delete cascade,
  body text not null,
  created_at timestamptz not null default now()
);

-- Content stock shared with the team
create table if not exists public.content_stock (
  id uuid primary key default gen_random_uuid(),
  team_id uuid not null references public.teams (id) on delete cascade,
  title text not null,
  body text not null default '',
  created_by uuid references public.profiles (id) on delete set null,
  created_at timestamptz not null default now()
);

-- Skill registry entries shared with the team
create table if not exists public.skills (
  id uuid primary key default gen_random_uuid(),
  team_id uuid not null references public.teams (id) on delete cascade,
  name text not null,
  description text not null default '',
  payload jsonb not null default '{}'::jsonb,
  created_by uuid references public.profiles (id) on delete set null,
  assignee_id uuid references public.profiles (id) on delete set null,
  created_at timestamptz not null default now()
);

-- Existing databases: skill transfer assignee (applied 2026-12-23).
alter table public.skills
  add column if not exists assignee_id uuid
  references public.profiles (id) on delete set null;

-- Helper: is the current user a member of this team?
create or replace function public.is_team_member(check_team uuid)
returns boolean
language sql
security definer
set search_path = public
stable
as $$
  select exists (
    select 1 from public.team_members
    where team_id = check_team and user_id = auth.uid()
  );
$$;

alter table public.profiles enable row level security;
alter table public.teams enable row level security;
alter table public.team_members enable row level security;
alter table public.rooms enable row level security;
alter table public.messages enable row level security;
alter table public.content_stock enable row level security;
alter table public.skills enable row level security;

-- Profiles: readable by authenticated users, writable only by self
drop policy if exists profiles_select on public.profiles;
create policy profiles_select on public.profiles
  for select to authenticated using (true);
drop policy if exists profiles_upsert_self on public.profiles;
create policy profiles_upsert_self on public.profiles
  for all to authenticated
  using (id = auth.uid()) with check (id = auth.uid());

-- Teams: members can read, owner manages
drop policy if exists teams_select on public.teams;
create policy teams_select on public.teams
  for select to authenticated using (public.is_team_member(id) or owner_id = auth.uid());
drop policy if exists teams_insert on public.teams;
create policy teams_insert on public.teams
  for insert to authenticated with check (owner_id = auth.uid());
drop policy if exists teams_update on public.teams;
create policy teams_update on public.teams
  for update to authenticated using (owner_id = auth.uid());
drop policy if exists teams_delete on public.teams;
create policy teams_delete on public.teams
  for delete to authenticated using (owner_id = auth.uid());

-- Membership: members read the roster, owner/admin manage it, users can leave
drop policy if exists members_select on public.team_members;
create policy members_select on public.team_members
  for select to authenticated
  using (user_id = auth.uid() or public.is_team_member(team_id));
drop policy if exists members_insert on public.team_members;
create policy members_insert on public.team_members
  for insert to authenticated with check (
    (user_id = auth.uid() and role = 'member')
    or exists (select 1 from public.teams t where t.id = team_id and t.owner_id = auth.uid())
  );
drop policy if exists members_delete on public.team_members;
create policy members_delete on public.team_members
  for delete to authenticated using (
    user_id = auth.uid()
    or exists (select 1 from public.teams t where t.id = team_id and t.owner_id = auth.uid())
  );

-- Rooms, messages, stock, skills: team members only
drop policy if exists rooms_all on public.rooms;
drop policy if exists rooms_select on public.rooms;
create policy rooms_select on public.rooms for select to authenticated
  using (public.is_team_member(team_id));
drop policy if exists rooms_insert on public.rooms;
create policy rooms_insert on public.rooms for insert to authenticated
  with check (public.is_team_member(team_id));
drop policy if exists rooms_delete on public.rooms;
create policy rooms_delete on public.rooms for delete to authenticated
  using (exists (select 1 from public.teams t
                 where t.id = team_id and t.owner_id = auth.uid()));

drop policy if exists messages_select on public.messages;
create policy messages_select on public.messages
  for select to authenticated using (
    exists (select 1 from public.rooms r where r.id = room_id and public.is_team_member(r.team_id))
  );
drop policy if exists messages_insert on public.messages;
create policy messages_insert on public.messages
  for insert to authenticated with check (
    author_id = auth.uid()
    and exists (select 1 from public.rooms r where r.id = room_id and public.is_team_member(r.team_id))
  );

drop policy if exists stock_all on public.content_stock;
create policy stock_all on public.content_stock
  for all to authenticated
  using (public.is_team_member(team_id))
  with check (public.is_team_member(team_id));

drop policy if exists skills_all on public.skills;
create policy skills_all on public.skills
  for all to authenticated
  using (public.is_team_member(team_id))
  with check (public.is_team_member(team_id));

-- Realtime for team chat
do $$ begin
  alter publication supabase_realtime add table public.messages;
exception when duplicate_object then null;
end $$;
