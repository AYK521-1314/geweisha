-- M27：Supabase 侧房间扩展清单与房间内文字聊天（与 M10/M23 共用同一免费项目）
-- 分工：对局同步走无名杀官方 WebSocket 协议（Render），账号/云存档/房间文字聊天走 Supabase。
-- 幂等执行；RLS 保持「客户端只读、写入经服务端/Edge Function」口径。

alter table public.room_members
  add column if not exists ext_roster jsonb not null default '[]'::jsonb;

create table if not exists public.room_chats (
  id bigserial primary key,
  room_id uuid not null references public.rooms(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  content text not null,
  created_at timestamptz not null default now(),
  constraint room_chats_content_len check (char_length(content) between 1 and 500)
);

create index if not exists idx_room_chats_room on public.room_chats(room_id, id);

alter table public.room_chats enable row level security;
grant select on public.room_chats to authenticated;
revoke insert, update, delete on public.room_chats from anon, authenticated;

drop policy if exists m27_room_chats_select on public.room_chats;
create policy m27_room_chats_select on public.room_chats for select to authenticated using (
  exists (
    select 1 from public.room_members m
    where m.room_id = room_chats.room_id and m.user_id = (select auth.uid())
  )
);

do $$
begin
  if exists (select 1 from pg_publication where pubname = 'supabase_realtime') then
    alter publication supabase_realtime add table public.room_chats;
  end if;
exception when duplicate_object then null;
end $$;
