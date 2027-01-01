# M32：后端切换 Supabase → 腾讯云 CloudBase（已部署环境对接）

## 一、已部署环境（来源：CloudBase环境对接文档_20270101.md，2027-01-01 更新版）

配置落在 `deploy/cloudbase/cloudbase_env.json`（仅公开端点、表结构与策略，**不含任何密钥或密码**）：

| 项 | 值 |
|---|---|
| envId / alias | `relative-catshark-d8d9pidcf8c875` / `relative-catshark` |
| region / runtime | `ap-shanghai` / PostgreSQL（建表迁移 `20270101163000`、RLS 迁移 `20270101171000`） |
| functionBackend | `function_v2` |
| HTTP API 域名 | `https://relative-catshark-d8d9pidcf8c875.api.tcloudbasegateway.com` |
| 联机服务端 | `noname-server`（CloudRun，`noname-server-003`，8082，1C2G，MinNum 0 / MaxNum 5，normal） |
| 联机 WSS | `wss://noname-server-377465-6-1564448086.sh.run.tcloudbase.com/` |
| 已建 6 表 | `profiles` / `saves` / `matches` / `rooms` / `room_messages` / `friends`（模板残留 21 表与 2 个旧 demo 用户已清理） |

## 二、执行端对接路径（原生 App 不使用 CloudBase SDK）

| 用途 | 官方接口 | 实现 |
|---|---|---|
| 登录 | `POST /auth/v1/signin`（用户名密码或 `verification_token`） | `CloudBaseAdapter.login()`，响应 `sub` 即 uid，`access_token` 仅存内存，`Authorization: Bearer`；默认 transport 为全局 `fetch` |
| 云存档 | `GET/POST /v1/rdb/rest/saves`（`user_id` 主键，`data` JSONB 整包 upsert，`Prefer: resolution=merge-duplicates`） | `saveGet/savePut`，按 key 在整包内合并，保留 `lv`/`hero` 等既有键；512KB 上限与 30 次/分限流 |
| 房间/聊天 | `/v1/rdb/rest/rooms`、`/v1/rdb/rest/room_messages` | `roomSync(join/state/chat)`，进房拉历史，5 条/秒限流；RLS 无 DELETE 策略，E2E 默认不写聊天记录 |
| 联机对局 | **WSS 直连，不走 HTTP API/SDK，无域名白名单问题** | 连上 2s 内发 `["server","key",[联网key]]`；60s `heartbeat` 回发同名消息；无名杀 v1.11.7 官方协议 |
| 后端选择 | `BackendSelector` 默认 `auto` + `fallbackEnabled=false` | 国内默认 CloudBase；Supabase 备用适配器**不部署**，仅保留代码层接口，`GEWEISHA_BACKEND_FALLBACK=1` 可启用回落 |

Android 端默认联机地址已切至上述 WSS：`PresetConfig.DEFAULT_ONLINE_SERVER`、`m26_import/index.html`、`AndroidLauncher.extOnlineInfoJson()`（同时带 `cloudbaseEnvId` / `cloudbaseApiBase`）。用户仍可在联机入口改地址，已保存地址不被覆盖。

## 三、RLS 与登录（2027-01-01 实测）

六张表已全部 `ENABLE RLS`，仅放行 `authenticated` 角色（`auth.uid()` 返回 text，与表列直接匹配）：

- `profiles` / `saves` / `friends`：仅本人 ALL；`matches`：仅本人 SELECT/INSERT；`rooms`：所有人可读、房主可 UPDATE/DELETE；`room_messages`：所有人可读、仅本人可发（无 DELETE 策略）。
- 实测本人读写 ✓、越权读他人行返回 0 条 ✓。**禁止用 anon 匿名登录写用户数据**（anon 无任何策略，会被拒绝）。
- 用户名密码登录已开通实测通过；邮箱验证码登录/注册已开启并实测发信成功（SMTP `2803900257@qq.com`，授权码仅存平台侧）。Web 注册流程为 `signUp` 发码 → `data.verifyOtp({ token })`，勿独立调用 `auth.verifyOtp`。
- 联调测试号 `geweisha_test`（uid `2138926701387784193`，昵称「联机测试号」），密码见上传文档，**仅经运行时环境变量注入，不写入仓库**；勿当正式号。
- 云函数侧 PG 读写须用 `app.rdb().from(table)`，不要用 `app.database()`；执行端已直接走官方 HTTP API。

## 四、与早期草案的差异（已收敛）

- 数据库：早期 `db.collection()` 文档集合草案 → 真实 PostgreSQL 6 表 + RLS；`schema/m32_schema.sql` 为**已部署表契约（只读核对）**，`schema/collections.json` 为 PG 表访问映射；`functions/` 下旧文档库云函数为**未部署草案**，执行端不依赖。
- 联机：Render `wss://geweisha-noname-server.onrender.com` → CloudBase 云托管 WSS；`deploy_cloudbase.sh` 改为**对接校验脚本**，不再重复部署线上容器。
- 域名：早期 `*.service.tcloudbase.com` → 官方原生 HTTP API 域名 `*.api.tcloudbasegateway.com`。

## 五、实测结果（2027-01-01）

- WSS 真连：`CloudBaseAdapter.probe()` 123ms 握手成功，收到 `roomlist` 并分配 wsid；双客户端握手、2s 内 key 命令均通过。
- 登录与数据闭环：`tools/m32_cloudbase_e2e.mjs`（凭据走环境变量）**10/10 PASS**——真实登录、profiles 本人资料、saves JSONB 整包写入/读回/完全复原、房间只读查询、RLS 越权返回 0 条。报告见 `内测产物/M32/m32_cloudbase_E2E报告.json`。
- HTTP 网关未鉴权时返回 `401 MISSING_CREDENTIALS`（域名/TLS/路由正常）；带登录 token 后 6 表均 200。
- `deploy/backend-adapter` 8/8 PASS；`core` 单测与 Android 模块 `compileDebugJavaWithJavac` 均 BUILD SUCCESSFUL；合规门禁 **PASS 0**；`tools/m32_cloudbase_live.py` 与 `tools/m32_acceptance.py` 均 PASS。

## 六、待办与未实测项（如实标注）

- [ ] 清理 E2E 写测残留：早期两次聊天写入留下 `room_messages` 中 `id=1,2`（`room_id=R_LIVE_PROBE`，内容「M32 E2E 探针」）；RLS 未给测试账号 DELETE 权限（DELETE 返回 204 但行仍在），需控制台/管理员清理。脚本现已默认只读，不再产生残留。
- [ ] 试用额度资源点监控（控制台首页）。
- [ ] 未实测：双设备 Android 10–15 / HarmonyOS 4/5/7 真机 CloudBase WSS 联机全链路、登录 ≤2s 与换设备云存档恢复、Supabase 备用源云端回落。
- 安全：`SecretId/SecretKey` 仅用于云端管理，不写客户端、不入库；客户端只使用登录获得的 AccessToken 或公开 Publishable Key。
