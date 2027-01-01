# M32：后端切换 Supabase → 腾讯云 CloudBase（已部署环境对接）

## 一、已部署环境（来源：CloudBase环境对接文档_20270101.md）

配置落在 `deploy/cloudbase/cloudbase_env.json`（仅公开端点与表结构，**不含任何密钥**）：

| 项 | 值 |
|---|---|
| envId / alias | `relative-catshark-d8d9pidcf8c875` / `relative-catshark` |
| region / runtime | `ap-shanghai` / PostgreSQL（迁移号 `20270101163000`） |
| functionBackend | `function_v2` |
| HTTP API 域名 | `https://relative-catshark-d8d9pidcf8c875.api.tcloudbasegateway.com` |
| 联机服务端 | `noname-server`（CloudRun，`noname-server-003`，8082，1C2G，normal） |
| 联机 WSS | `wss://noname-server-377465-6-1564448086.sh.run.tcloudbase.com/` |
| 已建 6 表 | `profiles` / `saves` / `matches` / `rooms` / `room_messages` / `friends` |

> 环境内先前存在的 `player` / `gacha` / `gm_admin` 等表非本次创建，暂不改动。

## 二、执行端对接路径（原生 App 不使用 CloudBase SDK）

| 用途 | 官方接口 | 实现 |
|---|---|---|
| 登录 | `POST /auth/v1/signin`（用户名密码或 `verification_token`） | `CloudBaseAdapter.login()`，响应 `sub` 即 uid，`access_token` 仅存内存，`Authorization: Bearer` |
| 云存档 | `GET/POST /v1/rdb/rest/saves`（`user_id` 主键，`data` JSONB 整包 upsert，`Prefer: resolution=merge-duplicates`） | `saveGet/savePut`，按 key 在整包内合并，512KB 上限与 30 次/分限流 |
| 房间/聊天 | `/v1/rdb/rest/rooms`、`/v1/rdb/rest/room_messages` | `roomSync(join/state/chat)`，进房拉历史，5 条/秒限流 |
| 联机对局 | **WSS 直连，不走 HTTP API/SDK，无域名白名单问题** | 连上 2s 内发 `["server","key",[联网key]]`；60s `heartbeat` 回发同名消息；协议为无名杀 v1.11.7 官方协议 |
| 后端选择 | `BackendSelector` 默认 `auto` + `fallbackEnabled=false` | 国内默认 CloudBase；按文档 Supabase 备用适配器**不部署**，仅保留代码层接口，设 `GEWEISHA_BACKEND_FALLBACK=1` 可显式启用回落 |

Android 端默认联机地址已切至上述 WSS：`PresetConfig.DEFAULT_ONLINE_SERVER`、`m26_import/index.html`、`AndroidLauncher.extOnlineInfoJson()`（同时带 `cloudbaseEnvId` / `cloudbaseApiBase`）。用户仍可在联机入口改地址，已保存的地址不被覆盖。

## 三、与早期草案的差异（已收敛）

- 数据库：早期 `db.collection()` 文档集合草案 → 真实 PostgreSQL 6 表；`schema/m32_schema.sql` 改为**已部署表契约（只读核对）**，`schema/collections.json` 改为 PG 表访问映射；`functions/` 下旧文档库云函数为**未部署草案**，执行端不依赖。
- 联机：Render `wss://geweisha-noname-server.onrender.com` → CloudBase 云托管 WSS；`deploy_cloudbase.sh` 改为**对接校验脚本**，不再重复部署线上容器。
- 域名：早期 `*.service.tcloudbase.com` → 官方原生 HTTP API 域名 `*.api.tcloudbasegateway.com`。

## 四、实测结果（2027-01-01）

- WSS 真连：`CloudBaseAdapter.probe()` 132ms 握手成功，收到 `roomlist` 并分配 wsid（探针在 2s 内发送 key，不入房不建房）。
- HTTP 网关：`/v1/rdb/rest/profiles` 返回 `401 MISSING_CREDENTIALS`，域名/TLS/路由正常，等待用户登录 AccessToken。
- 单测：`deploy/backend-adapter` 8/8 PASS；`src` core 单测 BUILD SUCCESSFUL；Android 模块 `compileDebugJavaWithJavac` BUILD SUCCESSFUL。
- 合规门禁：`tools/check_banned_assets.py` PASS 0。
- 真连与一致性验收：`python3 tools/m32_cloudbase_live.py` PASS，报告见 `内测产物/M32/m32_cloudbase_对接报告.json`。

## 五、待办与未实测项（如实标注）

- [ ] CloudBase 控制台「认证」页启用邮箱/用户名密码登录；真实账号登录后才能跑 `profiles`/`saves` 读写与换设备恢复 E2E。
- [ ] CloudRun 保底实例 `MinNum` 目前为 0（冷启动秒级延迟）；如需秒连在控制台调为 1。
- [ ] 试用额度资源点监控（控制台首页）。
- [ ] 未实测：Android 10–15 / HarmonyOS 4/5/7 真机登录 ≤2s、双设备 CloudBase WSS 联机全链路、Supabase 备用源云端回落。
- 安全：`SecretId/SecretKey` 仅用于云端管理，不写客户端、不入库；客户端只使用登录获得的 AccessToken 或公开的 Publishable Key。
