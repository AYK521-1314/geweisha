-- M10 免费定时同步主方案：Supabase 内置 Cron（pg_cron）+ pg_net 异步调用 Edge Function
-- 0 元额外月费；Edge Functions Free 配额 500,000 次/月。每 30 分钟一次 = 2,880 次/月（约 0.58% 免费配额）。
-- 首次执行前请在 Supabase SQL Editor 手动把以下两个值写入 Vault（不要把真实值提交到代码库）：
--   select vault.create_secret('<你的 SUPABASE_URL>', 'project_url');
--   select vault.create_secret('<你的 CRON_TRIGGER_TOKEN>', 'cron_sync_token');
-- 若同名 secret 已存在，请用 Dashboard 的 Vault 页面更新其值（decrypted_secret 自动取最新有效值）。

create extension if not exists pg_cron;
create extension if not exists pg_net;

do $$
declare
  existing_job bigint;
begin
  select jobid into existing_job from cron.job where jobname = 'm10-calendar-sync-30m' limit 1;
  if existing_job is not null then
    perform cron.unschedule(existing_job);
  end if;
end $$;

-- cron 表达式在 Supabase Cron 中按 UTC 解释；每 30 分钟触发一次异步 HTTP（pg_net 投递队列立即返回 request_id）
select cron.schedule(
  'm10-calendar-sync-30m',
  '*/30 * * * *',
  $cron$
  select net.http_post(
    url := (select decrypted_secret from vault.decrypted_secrets where name = 'project_url' order by created_at desc limit 1)
           || '/functions/v1/m10-calendar-sync',
    body := '{"trigger":"supabase_cron"}'::jsonb,
    headers := jsonb_build_object(
      'Content-Type', 'application/json',
      'Authorization', 'Bearer ' || (select decrypted_secret from vault.decrypted_secrets where name = 'cron_sync_token' order by created_at desc limit 1)
    )
  );
  $cron$
);

-- 可选：赛季到期巡检仅作提醒/触发标记，精确开关与发奖仍由服务端权威时钟比较窗口决定（幂等结算）
-- 查看运行历史：select * from cron.job_run_details where jobid = (select jobid from cron.job where jobname='m10-calendar-sync-30m') order by start_time desc limit 10;
