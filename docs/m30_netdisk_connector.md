# M30 网盘连接器：读取自己网盘的扩展包直连导入

## 一、功能定位（界面固定声明）

> 网盘连接器：授权连接你自己的网盘（百度网盘官方开放平台），勾选里面保存的扩展包，用网盘官方下载通道拉到本机并自动导入游戏。仅读取你授权范围内的文件，不经过、不缓存、不上传到我们的任何服务器。文件内容归其所有者，本功能仅为用户自用下载通道；我们不分发、不镜像任何网盘内容。

入口：**设置 → 扩展管理 →「网盘连接器」**（与扩展市场、本地导入并列，在 M26 导入页 `m26_import/index.html` 第 6 区块）。

## 二、已接入 / 未接入清单（按合规红线取舍）

| 网盘 | 状态 | 依据 |
|---|---|---|
| **百度网盘** | **已接入** | [百度网盘开放平台](https://pan.baidu.com/union/doc/) 官方 OAuth2.0 设备码模式（`GET /oauth/2.0/device/code`、`GET /oauth/2.0/token?grant_type=device_token`）、`xpan/file?method=list|search`、`xpan/multimedia?method=filemetas&dlink=1`；个人开发者认证后可在控制台创建自己的应用获取 AppKey / SecretKey |
| 夸克网盘 | **未接入（不显示连接按钮）** | 无面向个人第三方应用的开放平台 `client_id` / `sign_key` 授权资质；公开流传的扫码 Cookie、分享页 `sharepage/detail` / `share_fid_token` 等均属私有接口，按 M30 红线一律不做 |
| 阿里云盘 | **未接入（不显示连接按钮）** | 阿里云「网盘与相册服务 PDS」为面向企业/开发者的服务，不是个人阿里云盘 OAuth 开放接口，不混入冒充 |

> 说明：M30 指示词验收第 1 条写的是「夸克网盘真机验收」，但同一指示词第四部分硬性规定「只用各网盘官方开放平台 API + 用户主动 OAuth 授权；不存储 Cookie、不做任何破解」且第三部分规定「无开放 API 的网盘一律不做，列表里只放已接入的」。两者冲突时按合规红线执行：不实现夸克私有接口，只接入已核验官方开放平台的百度网盘，并如实标注夸克未接入。

## 三、工程实现

| 文件 | 职责 |
|---|---|
| `src/core/src/main/java/com/sgsreplica/core/extslot/NetdiskConnector.java` | 纯 JDK 核心：官方端点常量、域名白名单 `isAllowedHost`、设备码/刷新状态机、目录浏览/搜索/下载链接解析、扩展包类型识别、分片/退避策略、零依赖 JSON |
| `src/android/src/main/java/com/sgsreplica/game/NetdiskAndroid.java` | Android 端：AndroidKeyStore AES-GCM 加密保存 AppKey/SecretKey 与 OAuth token 于 `getFilesDir()/m30_netdisk/`；`HttpURLConnection` 直连官方域并校验每次重定向目标；顺序下载队列 + Range 断点续传 + 429/5xx 指数退避 + SHA256；下载后自动 `probeAny` / `applyPresetBytes`；断连删除 `token.enc` |
| `AndroidLauncher.java` / `GeweishaBridge.java` | 8 个 `@JavascriptInterface` 方法 `m30*`；`m30Ready` 把下载文件交给 M26 现有 `extInstall`（勾选 → 解压 → 启用 → `extReload`）；用户勾选「导入后清理缓存」时仅在导入成功后清理 |
| `src/android-build/hall_assets/m26_import/index.html` | 「6 · 网盘连接器」区块：固定合规声明、已接入/未接入清单、本机凭据输入、设备码 user_code 与二维码展示、目录层级浏览与文件名搜索、勾选队列进度、断连与缓存清理 |
| `tools/m30_acceptance.py` / `tools/m30_live_probe.py` | 离线契约验收 + 官方端点只读探测 |

**权限最小化**：只申请百度官方 `basic,netdisk` 读取范围，不申请删除、分享、上传等高危权限；不收集网盘账号密码，不存 Cookie，token 仅本机私有目录加密保存，不经过我们服务器。

**下载与导入解耦**：下载落在私有目录 `m30_netdisk/tmp/*.part`（可断点续传）→ `m30_netdisk/ready/<fsId>/<原名>`，再由 M26 导入器处理 ZIP / 懒人包 APK /「无名杀 - 数据」键位预设；`.7z` 识别但提示需先解压为 ZIP 或用「从文件夹导入」，不假装直导；ZIP64 大包能力由 M26 `ExtSlotManager` 打底。会员加速仅按网盘官方开放能力，不做破解。

## 四、真机启用步骤（需用户自己的开放平台应用）

1. 在 [百度网盘开放平台控制台](https://pan.baidu.com/union/) 完成实名认证并创建应用，取得 AppKey / SecretKey（个人认证即可，禁止多人共享开发者账号）。
2. 在导入页「网盘连接器」填入 AppKey / SecretKey 并点「保存本机凭据」（AES-GCM 加密存私有目录，不上传）。
3. 点「连接百度网盘」→ 用百度 App 扫码或打开官方授权页输入 user_code 同意授权 → 本机加密保存 token。
4. 浏览目录或按文件名搜索 → 勾选 `.zip` / `.apk` /「无名杀 - 数据」文件 →「下载并导入所选」→ 在「2 · 勾选扩展」确认扩展清单并点「开始一键导入」。
5. 断开：点「断开并清除本机 token」；网盘侧授权记录可在网盘 App / 开放平台另行撤销。

## 五、验收结论（如实区分实测与未实测）

**已执行并通过**
- `core` 模块 JUnit 1688 项全部通过（含新增 `NetdiskConnectorTest` 9 项：官方域名白名单拒绝逆向端点、设备码与刷新状态机、xpan 解析、7z 排除、Range/退避/重试、合规声明、JSON）。
- Android 模块 `compileDebugJavaWithJavac` BUILD SUCCESSFUL；导入页脚本 `node --check` 通过。
- 官方端点只读探测：`openapi.baidu.com/oauth/2.0/device/code` 返回 `400 invalid_request`，`pan.baidu.com/rest/2.0/xpan/file` 返回 `200 {"errno":-6}`（无凭据、无登录、无用户数据），证实域名/TLS/官方路由可达。
- 离线契约验收 `tools/m30_acceptance.py`：合规声明、最小 scope、无逆向/Cookie/破解/服务端中转、加密 token 与断连清除、断点续传、M26 衔接、UI 入口全部 PASS；`check_banned_assets.py` PASS 0。

**未实测（不得冒称通过）**
- 真机百度网盘扫码授权、真实文件列表/搜索、会员速度下载 → 导入 → 重载生效全链路（需真实 AppKey / SecretKey 与 Android/HarmonyOS 真机）。
- 29GB 级 ZIP64 大包经网盘下载 + M26 导入的完整真机链路。
- 断网恢复后真实 `Range` 续传与百度开放平台限速退避的真机行为。
- 夸克网盘连接（按红线不接入）。
