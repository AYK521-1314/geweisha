-- M32 已部署 CloudBase PostgreSQL 表契约（环境 relative-catshark-d8d9pidcf8c875，迁移号 20270101163000）
-- 说明：以下 6 张表已由沙盒侧在真环境创建，本文件仅作执行端字段核对与对齐依据，
--       不再是待执行建表脚本；请勿在无备份情况下重跑 DDL 或改动既有表结构。
-- 来源：CloudBase环境对接文档_20270101.md

-- public.profiles      主键 id（用户资料，对接 CloudBase 内置登录 uid）
--   id text PK, nickname text, avatar text, created_at timestamptz, updated_at timestamptz
-- public.saves         主键 user_id（云端存档，data 为 JSONB 整包 upsert）
--   user_id text PK, data jsonb, updated_at timestamptz
-- public.matches       主键 id（对局记录）
--   id, user_id, mode, result, detail jsonb, created_at
-- public.rooms         主键 room_id（房间状态，与 WS 房间服务互补）
--   room_id PK, owner_id, status, settings jsonb, created_at, updated_at
-- public.room_messages 主键 id（房间聊天记录，进房后拉一次历史）
--   id, room_id, sender_id, sender_name, content, created_at
-- public.friends       联合主键 user_id + friend_id（好友关系）
--   user_id, friend_id, created_at
--
-- 环境内先前存在的 player / gacha / gm_admin 等表非本次创建，暂不改动。

-- 只读核对：在 CloudBase 控制台 PostgreSQL 查询窗口执行，确认执行端字段契约与线上一致
select table_name, column_name, data_type, is_nullable
from information_schema.columns
where table_schema = 'public'
  and table_name in ('profiles', 'saves', 'matches', 'rooms', 'room_messages', 'friends')
order by table_name, ordinal_position;
