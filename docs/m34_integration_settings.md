# M34 一体包挂接方案：游戏「设置 → 戈帷杀扩展中心」

## 定位

- **戈帷杀**是独立开源项目，以 `libnoname/noname` v1.11.7（GPL-3.0）为上游内核。
- 游戏本体装好后，点「戈帷杀」图标**直接进入游戏**；首次进入前弹出一次「致谢与开源义务」，确认即进，不再拦截。
- **一键导入、扩展市场、网盘连接器在同一个「设置 → 戈帷杀扩展中心」面板内**，共用一套自有 UI（玄墨 / 朱砂 / 鎏金 / 玉青），不再做成外部独立 App 的五页后台。
- 对局界面、武将技能、判定与结算、联机协议全部沿用上游原生实现，一像素不动。

## 已落地

| 文件 | 作用 |
|---|---|
| `src/android-build/hall_assets/m26_import/index.html` | 三合一设置面板：顶部紧凑设置栏「设置 › 戈帷杀扩展中心」，同一行分段标签（一键导入 / 扩展市场 / 网盘连接器 / 联机房间 / 账号云存），复用全部既有原生桥接与事件回传 |
| `src/android/src/main/java/com/sgsreplica/game/AndroidLauncher.java` | 主入口检测到上游 `com.libnoname.noname` 即弹首启致谢并直接拉起本体；未安装时给出下载引导与「进入扩展中心」可选入口；SAF 直达 Download、记住授权直接进、多选文件兜底 |
| `src/android/src/main/java/com/sgsreplica/game/ExtConsoleLauncher.java` | 双 APK 过渡期的「戈帷杀 · 扩展中心」可选桌面入口 |
| `deploy/geweisha-integration/patch_upstream.mjs` | 上游 v1.11.7 源码幂等补丁：扩展管理菜单加「戈帷杀 · 扩展中心」标签加载三合一面板；`index.html` 加首启致谢脚本；`capacitor.config.ts` 改独立包名 `com.geweisha.game` / 应用名「戈帷杀」；静态文件进 `apps/core/public/` |
| `deploy/geweisha-integration/credits.js` | 首启致谢与 GPL-3.0 开源义务弹窗（保留上游版权/许可/署名、非官方、不连官服、免费非商业、88 仓署名入口） |
| `deploy/geweisha-integration/geweisha_settings.html` | 注入一体包使用的同一套三合一设置面板 |

## 一体包构建步骤（私有产区执行）

```bash
# 1. 取上游 GPL-3.0 源码（1.2 GB 含上游素材，只在私有目录，严禁进入公开库）
curl -sSL -o noname-v1.11.7.tar.gz \
  https://codeload.github.com/libnoname/noname/tar.gz/refs/tags/v1.11.7
tar -xzf noname-v1.11.7.tar.gz

# 2. 打挂接补丁（幂等）
node deploy/geweisha-integration/patch_upstream.mjs --upstream ./noname-1.11.7

# 3. 在此副本内完成 Android 原生桥接移植，再按上游文档构建 Capacitor Android 包
#    需把 GeweishaBridge / ExtSlotManager / PresetConfig / NetdiskAndroid / CloudBaseAccount
#    作为 Capacitor 插件或 @JavascriptInterface 注入上游 WebView，供三合一面板调用。
```

**合规边界**：上游 1.2 GB 源码与由此构建的一体包仅存私有产区，不提交公开仓库、不进 CI 门禁白名单；公开库仍保持官方 B 类素材 0 残留，GPL-3.0 上游版权、许可证与作者署名完整保留，派生部分同协议公开。

## 已验证 / 未执行

- **已验证**：补丁在真实上游 `v1.11.7` 源码副本上两次运行，4 处源码改动幂等；`exetensionMenu.js` 与 `credits.js` 语法检查通过；设置面板 UI 契约 21/21；全套离线验收与合规门禁 PASS 0。
- **未执行（如实标注）**：Android 原生桥接向 Capacitor 上游工程的移植、1.25 GB 一体包完整构建与签名、HarmonyOS / Android 真机首启致谢弹窗与设置内三合一全链路实测。
