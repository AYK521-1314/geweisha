# M32：后端切换 Supabase → 腾讯云 CloudBase（国内直连）

## 一、切换口径
- **主后端**：腾讯云 CloudBase（国内节点直连、数据合规、内置登录、6 个月免费个人版；超出按量计费，与 Supabase 免费额度同级）。
- **海外备用源**：Supabase 与 Render 均**保留不删除**，仅作异常回落 / 海外节点备用；默认不启用。
- **解码约束**：所有服务端代码与配置开源入库并逐仓署名（见 `deploy/cloudbase/UPSTREAM.txt`），不存储任何三国杀官方素材。

## 二、映射
| 用途 | 原（Supabase / Render） | 现（CloudBase） |
|---|---|---|
| 账号登录 | Supabase Auth | CloudBase 内置登录（邮箱/用户名密码起步，后续可加微信一键登录） |
| 云存档 | Postgres `saves` / `profiles` | CloudBase 数据库（PG + 文档集合权限），`m32_schema.sql` 平移 |
| 房间状态与聊天 | Supabase Realtime | CloudBase 实时数据推送（`collections.json` 中 rooms/room_members/room_chats） |
| 联机对局服务 | Render Web Service | CloudBase 云托管（Cloud Run 容器，`container/Dockerfile` 跑官方 Node 联机服务端，8080 / `/api/health`） |
| 时间基准 / 额度告警 | Supabase Cron / 云函数 | CloudBase 云函数 `quota-guard` |

## 三、接入步骤（执行端）
1. 开通 CloudBase 免费个人版环境，记录 `CLOUDBASE_ENV_ID`。
2. 配置 CloudBase MCP（模板 `deploy/cloudbase/mcp_config.template.json`；国内站 `https://tcb-api.cloud.tencent.com/mcp/v1`，推荐 OAuth，CI 用 `X-TencentCloud-SecretId` / `X-TencentCloud-SecretKey` 请求头，凭据不入库）。
3. 通过 MCP 或控制台执行 `deploy/cloudbase/schema/m32_schema.sql` 与 `collections.json` 建库、建集合权限。
4. 部署：`CLOUDBASE_ENV_ID=... TENCENTCLOUD_SECRET_ID=... TENCENTCLOUD_SECRET_KEY=... bash deploy/cloudbase/deploy_cloudbase.sh`。
5. App 端后端选择由 `deploy/backend-adapter/src/selector.mjs` 控制：
   - `GEWEISHA_BACKEND_MODE=auto`（默认）：国内默认 CloudBase；探测失败或连续 3 次失败自动回落 Supabase。
   - `GEWEISHA_BACKEND_FALLBACK=0`：关闭回落；`GEWEISHA_BACKEND_MODE=cloudbase|supabase`：锁定单一后端。
6. 限流与额度：`quota-guard` 默认房间上限 48、24h 聊天 10000、80% 提前告警；云函数侧另限单用户 5 条/秒聊天、30 次/分存档写入。

## 四、当前沙盒未执行项（如实标注）
本沙盒无腾讯云账号凭据、无 CloudBase MCP 连接，也未接入国内/鸿蒙真机，故**未实际开通环境、未云端部署、未跑真机 ≤2s 登录与双设备 CloudBase 云托管联机 E2E**。可离线验证的部分见 `tools/m32_acceptance.py`（BackendAdapter 契约、探测/回落、限流、schema 平移、语法与零残留门禁）。
