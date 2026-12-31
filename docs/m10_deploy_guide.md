# M10 真实部署步骤清单（Supabase + Render，默认 0 元）

> 本清单按 M10 规则 13 交付。沙盒内 `SUPABASE_URL` / `SUPABASE_ANON_KEY` / `SUPABASE_SERVICE_ROLE_KEY` / `RENDER_API_KEY` 均未配置（仅检查布尔存在性），本轮已完成契约层 + 本地可运行模拟后端 + 双客户端/四客户端联机自测；**未进行真实云端部署与真云 E2E**，不编造凭据。后续拿到凭据后按下列步骤操作。

## 0. 凭据与本地配置安全纪律
- 所有密钥、token、数据库口令、账号密码只放**环境变量**或**本地未跟踪文件**（`.gitignore` 已忽略 `*.local.env`、`m10_local.properties`、`local.cloud.properties`、`.secrets/`）。
- 严禁写入代码、报告、截图、stateTrace、properties 存档或命令行 `-x` 日志。客户端只用 `SUPABASE_URL` + `SUPABASE_ANON_KEY`（publishable/anon key）+ 用户登录后的 JWT；`SUPABASE_SERVICE_ROLE_KEY` 只能配置在 Render 服务端与 Supabase Edge Function 环境变量中。
- 本地生成强随机密钥的命令（自己本地终端执行，值不要发到聊天或提交仓库）：
  - 时间签名密钥：`openssl rand -hex 32`（用于 `M10_TIME_SIGN_SECRET`）
  - Cron 同步令牌：`openssl rand -hex 32`（用于 `CRON_TRIGGER_TOKEN`）

## 1. Supabase 项目初始化（免费档 Free）
1. 在 Supabase Dashboard 新建 Free 项目（免费档含 500 MB Postgres、Realtime Postgres Changes、Edge Functions 500,000 次/月、Realtime 200 并发 / 200 万条消息/月；配额来源见报告官方对齐表）。
2. 在 SQL Editor 执行 `deploy/supabase/m10_schema.sql`：
   - 创建 `activity_calendar`、`season_schedule`、`rooms`、`room_members`、`match_logs` 5 张表；
   - 5 张表全部开启 RLS，客户端角色（`anon`/`authenticated`）写权限全部 `revoke`，仅授予带 SELECT 策略的 `authenticated` 读权限（对局日志仅本房间成员可读）；
   - 加入 `supabase_realtime` publication 并设 `replica identity full`（对齐 2026-12-01 更新后的 Postgres Changes 官方三要素：publication + SELECT grant/RLS policy + 用户 JWT 订阅）。
3. 在 Supabase Dashboard **Project Settings → API** 查看 URL、anon key 与 service_role key（仅复制到密码管理器或环境变量，不粘贴进代码文件）。

## 2. 部署两个 Supabase Edge Functions
使用 Supabase CLI（先在本机登录并链接项目；`$VAR` 均指你在本地 shell 已 export 的环境变量，不要把值写进脚本文件）：
```bash
export SUPABASE_PROJECT_REF='<你的项目 ref>'
export SUPABASE_URL="https://${SUPABASE_PROJECT_REF}.supabase.co"
# 设置 Edge 运行时密钥（在终端读环境变量传值，不写死字面量）
supabase secrets set SUPABASE_URL="$SUPABASE_URL"
supabase secrets set CRON_TRIGGER_TOKEN="$CRON_TRIGGER_TOKEN"
# SUPABASE_URL / SUPABASE_ANON_KEY / SUPABASE_SERVICE_ROLE_KEY 由 Supabase Edge 运行时默认注入（也可确认设置）
# 1) 日历同步函数：自带 CRON_TRIGGER_TOKEN 校验，不用用户 JWT，故部署加 --no-verify-jwt（函数内部已强制校验 Authorization: Bearer）
supabase functions deploy m10-calendar-sync --no-verify-jwt
# 2) 房间意图守卫函数：客户端携带真实 Supabase 用户 JWT，保持平台默认 JWT 校验，不加 --no-verify-jwt
supabase functions deploy m10-room-intent-guard
```
- 函数名：`m10-calendar-sync` 源码 `deploy/supabase/functions/m10-calendar-sync/index.ts`；`m10-room-intent-guard` 源码 `deploy/supabase/functions/m10-room-intent-guard/index.ts`。
- `m10-room-intent-guard` 用 `/auth/v1/user` 验证用户 JWT、查 `room_members` 成员资格、拒绝携带全量手牌/牌堆字段的 payload、幂等写入 `match_logs`。

## 3. 免费定时同步配置（主：Supabase Cron；兜底与心跳：GitHub Actions）
### 3.1 主调度（0 元）：Supabase Cron（`pg_cron` + `pg_net`）→ Edge Function
1. 在 SQL Editor 先把两个值写入 Vault（界面内输入，提交 SQL 文件不含真实值）：
   ```sql
   select vault.create_secret('https://你的项目ref.supabase.co', 'project_url');
   select vault.create_secret('你的CRON_TRIGGER_TOKEN实际值', 'cron_sync_token');
   ```
2. 再执行 `deploy/supabase/m10_cron.sql`：注册 `m10-calendar-sync-30m`（每 30 分钟一次，`*/30 * * * *`，按 UTC 解释；pg_net 异步投递立即返回 request_id）。
3. 校验额度：每天 48 次 × 30 天 = 1,440～2,880 次/月（间隔 30 分钟即 2,880 次/月），仅占 Edge Functions 免费 500,000 次/月的 **0.58%**。
4. 查看任务与日志（SQL Editor）：
   - `select jobid, jobname, schedule, active from cron.job where jobname='m10-calendar-sync-30m';`
   - `select status, return_message, start_time from cron.job_run_details order by start_time desc limit 10;`
5. 免费档防暂停：Supabase Free 连续 7 天低用户数据库活动会暂停（提前约 1 周邮件预警；暂停后数据保留，可在 Dashboard 点 Resume project 恢复，官方文档写最长 1 年恢复窗口）。**不要把 `pg_cron` 内部执行是否计入防暂停活动当保证**——用下面的 GitHub Actions 真实 API 心跳兜底，并在客户端保留自动离线降级。

### 3.2 免费兜底与防暂停心跳：GitHub Actions（按用户两条约束配置）
- 工作流文件已交付：`.github/workflows/m10-calendar-sync.yml`（内含 `schedule`、`workflow_dispatch` 手动触发，无硬编码值）。
- 在 GitHub 仓库 **Settings → Secrets and variables → Actions → New repository secret** 添加：
  - `M10_SYNC_URL`：填 `https://<你的项目ref>.supabase.co/functions/v1/m10-calendar-sync`
  - `M10_SYNC_TOKEN`：填与 `CRON_TRIGGER_TOKEN` 相同的令牌值
- 手动兜底操作：GitHub 网页 **Actions → 选 `m10-calendar-sync-heartbeat` → Run workflow → 选分支 Run**。
- 60 天自动停用约束：**公共仓库连续 60 天无仓库活动 GitHub 会自动停用 schedule**。需保持日常 `push` 活动，或定期手动 `workflow_dispatch` 兜底；若页面提示 scheduled workflows disabled，重新启用即可。
- UTC 延迟/丢弃约束：工作流 `schedule` 按 **UTC** 触发（当前配置每日 01:23 / 07:23 / 13:23 / 19:23 UTC 错开整点高峰），高峰时段可能延迟或丢弃——所以它只用于兜底同步与真实 API 心跳，**绝不参与精确奖励判定**。精确奖励开关/结算一律走「Supabase Cron 刷新数据 + Render `/api/time` 校准后的单调权威时钟比较窗口」，且结算幂等。

## 4. Render Web Service（免费档 Free，$0/月）
1. 将仓库推送到你自己的私有/自建 Git 仓库（确认仓库内没有任何真实密钥；`.gitignore` 已拦本地密钥文件）。
2. 在 Render Dashboard 点 **New → Blueprint**，选择仓库根目录 `render.yaml`。Blueprint 会自动识别：
   - `type: web`、`name: sgs-m10-server`、`runtime: docker`、`plan: free`；
   - `dockerfilePath: ./src/Dockerfile.m10`、`dockerContext: ./src`（多阶段构建生成 `m10-server-1.0.0-all.jar`，内含 m10 服务端与 core 确定性内核 jar，不含 libGDX）；
   - `healthCheckPath: /api/health`；
   - 默认蓝图**不包含 `type: cron`**，保证 Render 账单 $0。
3. Blueprint 提示填写 `sync: false` 环境变量（在 Render Dashboard 输入，不写入仓库）：
   - `M10_TIME_SIGN_SECRET`：与本地客户端一致的随机时间签名密钥；
   - `CRON_TRIGGER_TOKEN`：与 Edge/Vault 一致或独立的 Cron 令牌（注意 `render.yaml` 里 Render 的 `/api/cron/sync` 也受它保护）；
   - `SUPABASE_URL`、`SUPABASE_ANON_KEY`、`SUPABASE_SERVICE_ROLE_KEY`：填第 1 步 Supabase 项目的真实值（`service_role` 只在 Render 服务端容器内）。
   - 若启用 Render 上 `RENDER` 环境变量（平台自动注入），`M10_TIME_SIGN_SECRET` 或 `CRON_TRIGGER_TOKEN` 为空时服务会拒绝启动（安全 fail-fast）。
4. 免费档预期行为（官方 `render.com/docs/free`）：
   - 连续 15 分钟无 HTTP 或 WebSocket 入站流量会休眠；下次 HTTP 请求冷启动官方写约 1 分钟（常见实测 30–60s）。每月含 **750 免费实例小时**（休眠不计时，整月不熄约 744 小时）；文件系统为临时的（重启/休眠后本地改动丢失）。
   - 因此核心存档与日历/赛季数据必须落 Supabase Postgres 与客户端本地存档，Render 内存中的临时房间在休眠后不可依赖持久——断线重连以 Postgres `match_logs` / 服务端日志与客户端本地快照恢复（`RoomServerCore.restoreFromLogLines` 与 `reconnectLog` 已实现）。

## 5. 客户端接入自建服务（仍绝不连游卡服）
- `M10ServerClient` 有 `ServerEndpointPolicy` 硬拦截：拒绝任何 `sanguosha.com` / `sanguosha.cn` / `yoka.com` 域名与非回环明文 HTTP，只允许本地回环 HTTP 或外部 HTTPS 自建服务。
- 本地联机页（F9 / `--screen m10` / 大厅底部透明热区）默认在客户端进程内拉起**本地模拟后端**（JDK `HttpServer`），不连云即可完整建房、邀请码加入、对局与断线重放。
- 连远端自建 Render：在本地未跟踪环境配置设置（不写进仓库）：
  - `M10_SERVER_URL=https://<你的render服务>.onrender.com`
  - `M10_TIME_SIGN_SECRET=<与 Render Dashboard 中一致的时间签名密钥>`
- 用户账号登录：生产用户先经 `SupabaseAuthClient`（`signUp(email,password)` / `signInWithPassword`）拿到 Supabase Auth 用户 JWT 后访问房间接口（Render `M10HttpServer` 已实现对未命中本地会话的 token 调用 `/auth/v1/user` 验签）；本地模拟账号则走 `/api/auth/register`、`/api/auth/login`（PBKDF2 哈希，不存明文密码）。

## 6. 拿到真实凭据后的端到端联调核对清单（本轮未执行）
1. `GET $RENDER_URL/api/health` 返回 `ok=true` 与日历版本；`GET /api/time` 返回 `utcEpochMs`、`beijingTime`、`configVersion` 与非空 `signature`。
2. 带正确 `X-Cron-Token` POST `/api/cron/sync` 返回 200；错误/空 token 返回 401；触发后 Supabase 表 `activity_calendar` 的 `calendar_version` 更新。
3. Edge 手动 curl（在本地 shell 用 `$CRON_TRIGGER_TOKEN` 变量，不打 `-v`）：POST 到 Edge URL 返回 `{ok:true,...}`；Supabase Realtime 客户端订阅 `activity_calendar` 收到 Postgres Changes（前提：用户已登录并带 JWT，RLS SELECT 策略允许）。
4. Supabase Auth 注册/登录两个测试账号 → 两客户端分别 `join` 同一房间码 → `OperationIntent` 对战 → 服务端校验双端 `stateTrace` / `traceSha256` 全等；强杀一端再重连拉 `/api/rooms/log` 重放恢复一致。
5. 模拟 Render 休眠（暂停访问 15 分钟以上）→ 客户端自动回退「离线仿真时间 + 本地存档」且奖励不重发；唤醒后恢复校准无重复结算。
