-- M10 Supabase Postgres schema + RLS + Realtime publication（服务端特权角色写入，客户端仅公开 anon/publishable key + 用户 JWT）
-- 在 Supabase Dashboard SQL Editor 或 supabase db push 执行；不含任何真实密钥值。

create extension if not exists pgcrypto;

create table if not exists public.activity_calendar (
  id text primary key,
  title text not null,
  start_epoch_ms bigint not null,
  end_epoch_ms bigint not null,
  daily_start time not null default '00:00:00',
  daily_end time not null default '23:59:59',
  source_url text not null default '',
  source_date text not null default '',
  calendar_version text not null default '',
  updated_at timestamptz not null default now(),
  constraint activity_calendar_window_valid check (end_epoch_ms >= start_epoch_ms)
);

create table if not exists public.season_schedule (
  season_id text not null,
  stage text not null,
  start_epoch_ms bigint not null,
  end_epoch_ms bigint not null,
  daily_start time not null default '00:00:00',
  daily_end time not null default '23:59:59',
  calendar_version text not null default '',
  updated_at timestamptz not null default now(),
  primary key (season_id, stage),
  constraint season_window_valid check (end_epoch_ms >= start_epoch_ms)
);

create table if not exists public.rooms (
  id uuid primary key default gen_random_uuid(),
  code text not null unique,
  mode text not null,
  owner_id uuid references auth.users(id) on delete cascade,
  max_players integer not null default 4,
  status text not null default 'LOBBY',
  created_at timestamptz not null default now(),
  constraint rooms_mode_check check (mode in ('身份', '2v2', '欢乐成双')),
  constraint rooms_capacity_check check (max_players between 2 and 8)
);

create table if not exists public.room_members (
  room_id uuid not null references public.rooms(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  seat integer not null,
  ready boolean not null default false,
  hero_cid integer not null default 0,
  trustee boolean not null default false,
  joined_at timestamptz not null default now(),
  primary key (room_id, user_id),
  constraint room_seat_unique unique (room_id, seat)
);

create table if not exists public.match_logs (
  id bigserial primary key,
  room_code text not null,
  room_id uuid references public.rooms(id) on delete cascade,
  seq bigint not null,
  actor_id text not null,
  intent_json jsonb not null,
  created_at timestamptz not null default now(),
  constraint match_log_seq_unique unique (room_code, seq)
);

create index if not exists idx_room_members_user on public.room_members(user_id);
create index if not exists idx_match_logs_room_seq on public.match_logs(room_code, seq);
create index if not exists idx_activity_window on public.activity_calendar(start_epoch_ms, end_epoch_ms);

-- 行级安全：全部开启；客户端只能 SELECT，写权限全部收回，只能经 Render API / Edge Function 服务端写入
alter table public.activity_calendar enable row level security;
alter table public.season_schedule enable row level security;
alter table public.rooms enable row level security;
alter table public.room_members enable row level security;
alter table public.match_logs enable row level security;

grant select on public.activity_calendar, public.season_schedule to authenticated;
grant select on public.rooms, public.room_members, public.match_logs to authenticated;
revoke insert, update, delete on public.activity_calendar, public.season_schedule from anon, authenticated;
revoke insert, update, delete on public.rooms, public.room_members, public.match_logs from anon, authenticated;

drop policy if exists m10_cal_select on public.activity_calendar;
create policy m10_cal_select on public.activity_calendar for select to authenticated using (true);
drop policy if exists m10_season_select on public.season_schedule;
create policy m10_season_select on public.season_schedule for select to authenticated using (true);
drop policy if exists m10_rooms_select on public.rooms;
create policy m10_rooms_select on public.rooms for select to authenticated using (true);
drop policy if exists m10_members_select on public.room_members;
create policy m10_members_select on public.room_members for select to authenticated using (true);
drop policy if exists m10_logs_select on public.match_logs;
create policy m10_logs_select on public.match_logs for select to authenticated using (
  exists (
    select 1 from public.room_members m
    where m.room_id = match_logs.room_id and m.user_id = (select auth.uid())
  )
);

alter table public.activity_calendar replica identity full;
alter table public.season_schedule replica identity full;

-- Realtime Postgres Changes：加入 publication（官方三要素：publication + SELECT grant/RLS policy + 用户 JWT 订阅）
do $$
declare
  t text;
begin
  foreach t in array array['activity_calendar', 'season_schedule', 'rooms', 'room_members', 'match_logs']
  loop
    if not exists (
      select 1 from pg_publication_tables
      where pubname = 'supabase_realtime' and schemaname = 'public' and tablename = t
    ) then
      execute format('alter publication supabase_realtime add table public.%I', t);
    end if;
  end loop;
end $$;
