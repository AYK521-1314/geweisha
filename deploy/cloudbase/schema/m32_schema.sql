-- M32：Supabase Postgres 表结构平移到 CloudBase PostgreSQL（国内节点）
-- 与 deploy/supabase/m10_schema.sql + m27_room_ext_roster.sql 字段一一对应；
-- 不含任何密钥或真实用户数据；在 CloudBase 控制台 PostgreSQL 或 MCP 中执行。

create extension if not exists pgcrypto;

create table if not exists public.profiles (
  uid text primary key,
  username text not null unique,
  email text,
  display_name text not null default '',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

-- 云存档：战绩 / 设置 / 扩展启用列表（按 uid + key 唯一）
create table if not exists public.saves (
  uid text not null references public.profiles(uid) on delete cascade,
  key text not null,
  data jsonb not null default '{}'::jsonb,
  updated_at timestamptz not null default now(),
  primary key (uid, key)
);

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
  primary key (season_id, stage)
);

create table if not exists public.rooms (
  id text primary key default gen_random_uuid()::text,
  code text not null unique,
  mode text not null default '身份',
  owner_uid text references public.profiles(uid) on delete cascade,
  max_players integer not null default 8,
  status text not null default 'LOBBY',
  online_server text not null default '',
  created_at timestamptz not null default now(),
  constraint rooms_capacity_check check (max_players between 2 and 8)
);

create table if not exists public.room_members (
  room_id text not null references public.rooms(id) on delete cascade,
  uid text not null references public.profiles(uid) on delete cascade,
  seat integer not null,
  ready boolean not null default false,
  hero_cid integer not null default 0,
  trustee boolean not null default false,
  ext_roster jsonb not null default '[]'::jsonb,
  joined_at timestamptz not null default now(),
  primary key (room_id, uid),
  constraint room_seat_unique unique (room_id, seat)
);

create table if not exists public.room_chats (
  id bigserial primary key,
  room_id text not null references public.rooms(id) on delete cascade,
  uid text not null references public.profiles(uid) on delete cascade,
  content text not null,
  created_at timestamptz not null default now(),
  constraint room_chats_content_len check (char_length(content) between 1 and 500)
);

create table if not exists public.match_logs (
  id bigserial primary key,
  room_code text not null,
  room_id text references public.rooms(id) on delete cascade,
  seq bigint not null,
  actor_uid text not null,
  intent_json jsonb not null,
  created_at timestamptz not null default now(),
  constraint match_log_seq_unique unique (room_code, seq)
);

create index if not exists idx_saves_uid on public.saves(uid);
create index if not exists idx_room_members_uid on public.room_members(uid);
create index if not exists idx_room_chats_room on public.room_chats(room_id, id);
create index if not exists idx_match_logs_room_seq on public.match_logs(room_code, seq);
create index if not exists idx_activity_window on public.activity_calendar(start_epoch_ms, end_epoch_ms);
