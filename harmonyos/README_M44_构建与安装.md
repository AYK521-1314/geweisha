# 戈帷杀 M44 · 纯鸿蒙版（ArkWeb 壳）构建与安装指南

## 一、这是什么

**真·纯鸿蒙 HAP**，包名 `com.geweisha.game.hos`，基于 HarmonyOS ArkWeb + ArkTS 原生桥。

- **游戏本体零改动**：现有 `geweisha_bridge.js` / `geweisha_runtime.js` / `geweisha_sw.js` / `geweisha_lobby.js` / `geweisha_settings.html` 逐字节随包内置，M36–M43 全部 JS 层功能原样复用。
- **原生桥等价替换**：ArkTS 侧 `GeweishaNative.ets` 用 `@ohos.file.fs` / `@ohos.net.http` / `@ohos.util` 实现 Capacitor `Filesystem`（10 个方法）+ `CapacitorHttp` + `getFreeSpace`；`gw_shell.js` 构造 `window.Capacitor` 垫片，桥接层无需一行修改。
- **HAP 纯壳 568 KB**：不内置 1.3G 本体与 30G 资源池；首次启动通过引导页选择已解压的本体目录（或夜雨 30G 整合包目录），流式复制到应用私有沙箱 `filesDir/noname/`，仅此一次。
- **合规口径**：不连三国杀官方（游卡）服务器与商业服务；本体上游 libnoname/noname（GPL-3.0）；社区公开扩展仅登记来源、由玩家自行获取，素材版权归原作者。

交付产物（`内测产物/M44/`）：
- `geweisha-hos-M44-unsigned.hap`：无签名基线 HAP，568433 B，SHA256 `2efd9fd0ac5b6164abbca4f1b8c2248761be29d4cb993f81560569323664eba8`。**无签名不能直接安装**，需按下面步骤签名。
- `geweisha-hos-M44-独立调试包.zip`：独立可调试工程归档（约 520 KB，含完整 DevEco 工程 + `.sign/sign-config.json5.example` 签名模板 + `tools/build-and-install.sh/.bat` 一键脚本 + 裸 HAP + 快速开始）。解压到任意目录即可独立打开/构建，**不依赖本仓库其它文件**；隔离构建验收 33 PASS / 0 FAIL。
- `快速开始.md`、`m44_独立调试包验收报告.json`：最短上手路径与验收记录。

## 二、为什么必须你本地签名

HarmonyOS 纯血版要求 HAP 使用 **AppGallery Connect（AGC）下发的调试证书 + 调试 Profile**，且 Profile 必须绑定你手机的 **UDID**。沙箱内没有你的华为账号、AGC 权限与真机，因此无法替你生成可安装签名包。内测安装**不需要上架应用市场**。

## 三、你侧三步完成安装

### 1. 准备工具链（二选一）

- **推荐**：安装 DevEco Studio 6.x（内置 SDK API 26 / hvigor 6.26+，一键签名最省心）。
- **命令行**：下载 HarmonyOS Command Line Tools Linux/Windows 版（华为开发者下载中心需登录；也可用镜像 `https://github.com/ErBWs/ohos-sdk/releases` 的 `ohos-sdk-linux-amd64.tar.gz.aa/.ab`，SHA256 核对后合并解压）。本沙箱已验证工具链：`hvigor 6.26.22`、`ohpm 26.0.1.220`、`HarmonyOS SDK API 26`。

### 2. AGC 注册调试签名（不上架）

1. 登录 [AppGallery Connect](https://developer.huawei.com/consumer/cn/service/josp/agc/index.html)，完成开发者实名认证。
2. 创建应用，包名必须填 **`com.geweisha.game.hos`**（与 `AppScope/app.json5` 一致）。
3. 手机开启「开发者模式」（设置 → 关于本机 → 连点版本号 7 次 → 系统和更新 → 开发人员选项 → USB 调试），USB 连电脑，获取设备 UDID：
   ```bash
   hdc list targets
   hdc shell bm get --udid
   ```
4. 在 AGC「HarmonyOS 应用调试证书」生成 `.cer`，在「调试 Profile」里绑定该 UDID + 上面创建的应用，下载 `.p12` / `.cer` / `.happrofile`。
5. 在 DevEco Studio：`File → Project Structure → Signing Configs` 勾选 Automatically generate signature（登录华为账号自动完成全部步骤），或手工填入上述三个文件。

### 3. 构建并安装

```bash
cd harmonyos/geweisha-hos
export PATH="<命令工具链>/bin:$PATH"
hvigorw assembleHap --mode module -p product=default -p buildMode=debug --no-daemon
# 产物：entry/build/default/outputs/default/entry-default-unsigned.hap
# DevEco 签名后执行：
hdc install entry-default-signed.hap
```

DevEco Studio 里直接点 `Run` 会自动签名 + 安装 + 启动，最省事。

## 四、首次进入怎么用

1. 启动显示「戈帷杀 · 纯鸿蒙版」引导页 → 点「选择本体目录并导入」。
2. 选择**已解压**的无名杀本体目录（含 `noname.js` / `noname.html` / `game/` / `character/` 等；或夜雨 30G 整合包解压目录）。
3. 等待分片流式复制完成（30G 首次导入耗时待真机测量），自动进入游戏本体，并注入大厅直通与完整扩展中心。
4. 后续启动直接进游戏，**无需重复导入**。

## 五、工程结构与桥接映射

| Android 版（M43） | 纯鸿蒙版（M44） |
|---|---|
| Capacitor `WebViewAssetLoader` + `https://localhost` | ArkWeb `onInterceptRequest` + `https://localhost` |
| `Capacitor.Plugins.Filesystem`（DOCUMENTS） | `GeweishaNative.ets` → `filesDir`，`gw_shell.js` 垫片 |
| `CapacitorHttp` 插件 | `@ohos.net.http` + 回调式 `__gwNativeCallback` |
| `geweisha_bridge.js` 等壳层 JS | rawfile 原样内置，逐字节一致 |
| 大厅直通 / 更新中心 / 扩展中心 / 定向合成 | 全部保留，零改动 |

关键文件：
- `entry/src/main/ets/bridge/GeweishaNative.ets`：原生桥（Filesystem / Http / bootStatus / importDir / pickDir）
- `entry/src/main/ets/pages/Index.ets`：ArkWeb 页面、资源路由、本体 HTML 注入、目录选择器
- `entry/src/main/resources/rawfile/gw_shell.js`：Capacitor 垫片
- `entry/src/main/resources/rawfile/gw_boot.html`：首启引导页

## 六、验收口径（诚实声明）

**已通过（42 PASS / 0 FAIL）**：`tools/m44_hos_acceptance.py` —— HAP 构建与内容、壳层与 Android 版字节一致、原生桥方法覆盖全集、路径穿越防护、JS 层无死循环，M42 更新中心 / M43 公开扩展源与定向合成 API 在鸿蒙桥上全部可用。

**独立调试包已通过（33 PASS / 0 FAIL）**：`tools/m44_standalone_package_e2e.py` —— 隔离目录解压 + 不依赖工作区的 `hvigorw assembleHap` 独立构建成功 + 构建产物与交付 HAP 内容逐项一致 + 一键脚本语法与签名模板完整。

**NOT_MEASURED（沙箱无 HarmonyOS 真机）**：ArkWeb 实际渲染、`onInterceptRequest` 主文档拦截、Service Worker 支持与 SW 探针、30G 目录导入耗时与稳定性、`hdc install` 签名安装、M36–M43 全链路真机交互、内存与性能表现。以上一律待真机复核，不以模拟冒充通过。

**磁盘使用**：报告与 HAP 位于 `内测产物/M44/`；工具链位于 `/tmp/hos-clt/`（临时目录，必要时可删除以释放约 8G）。
