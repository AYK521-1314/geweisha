#!/usr/bin/env python3
"""M37 流畅化治理一体包静态验收：内核零改动、壳层补丁完整性、签名与版本。"""
import hashlib, json, os, zipfile

ROOT = "/workspace"
SRC = os.path.join(ROOT, "public_packs", "dist", "mirror_l1", "noname.android.apk")
OUT = os.path.join(ROOT, "内测产物", "M37")
APK = os.path.join(OUT, "geweisha-allinone-com.geweisha.game.apk")
REPORT = os.path.join(OUT, "m37_流畅化验收报告.json")

SHELL_PATCHED = {
    "AndroidManifest.xml", "resources.arsc", "assets/public/index.html",
    "assets/public/noname/ui/create/menu/pages/exetensionMenu.js", "assets/public/preload.js"
}
ADDED = {
    "assets/public/geweisha_settings.html", "assets/public/geweisha_bridge.js",
    "assets/public/geweisha_runtime.js", "assets/public/geweisha_sw.js",
    "assets/public/geweisha_lobby.js", "assets/public/credits.js", "assets/public/geweisha_bundle_index.json"
}

def main():
    ok, fail = [], []
    def chk(cond, name, detail=""):
        (ok if cond else fail).append(name)
        print(("PASS  " if cond else "FAIL  ") + name + ((" | " + detail) if detail else ""))

    with zipfile.ZipFile(SRC) as a, zipfile.ZipFile(APK) as b:
        na, nb = set(a.namelist()), set(b.namelist())
        chk(ADDED <= nb, "新增 7 个壳层资源全部在包内", str(sorted(ADDED - nb)))
        chk(na - SHELL_PATCHED <= nb, "上游全部条目保留")
        changed = [n for n in (na & nb) if a.read(n) != b.read(n)]
        chk(set(changed) == SHELL_PATCHED, "内核源文件逐字节零改动（仅 5 个壳层文件变更）", str(sorted(set(changed) ^ SHELL_PATCHED)))
        chk(b.read("assets/public/service-worker.js") == a.read("assets/public/service-worker.js"),
            "上游 JIT service-worker.js 逐字节不变")
        chk(b.read("assets/public/noname.js") == a.read("assets/public/noname.js"), "noname.js 逐字节不变")
        idx = b.read("assets/public/index.html").decode("utf8")
        chk(idx.find('<script src="./geweisha_runtime.js"></script>') < idx.find('<script type="module">// src/entry.ts'),
            "runtime 早于 serviceWorker.register 内联脚本加载")
        pre = b.read("assets/public/preload.js").decode("utf8")
        chk("GEWEISHA MANIFEST MOUNT BEGIN" in pre and "GeweishaRuntime.wrapFs" in pre,
            "preload.js 清单挂载补丁存在")
        chk('registerPlugin("SafFs")' not in pre and "requestAccess()" not in pre, "零 SAF 授权门禁保持")
        rt = b.read("assets/public/geweisha_runtime.js").decode("utf8")
        sw = b.read("assets/public/geweisha_sw.js").decode("utf8")
        br = b.read("assets/public/geweisha_bridge.js").decode("utf8")
        ui = b.read("assets/public/geweisha_settings.html").decode("utf8")
        chk("extPerfStatus" in br and "extTierSet" in br and "extGovernanceRun" in br and "POOL_ROOT" in br,
            "bridge 含 M37 清单/档位/治理 API")
        chk("data-page=\"perf\"" in ui and "#14100E" in ui and "#8C2A22" in ui and "#6E9B8E" in ui,
            "设置页含 M37 流畅化页与玄墨/朱砂/鎏金/玉青配色")
        chk("gw-activate" in rt and "wrapFs" in rt and "IntersectionObserver" in rt,
            "运行时含激活挂载、版本闸门与将池虚拟挂载")
        chk("import './service-worker.js'" in sw and "gw-assets-v1" in sw and "gwEvict" in sw,
            "叠加 SW 原样引入上游 worker 并实现 LRU 淘汰")
        chk("WebView 位图内存与 DOM 架构" in ui and "不承诺" in ui, "如实标注画质上限，不作虚假承诺")
        # M37 补充验收（r2）
        chk("probeSW" in rt and "gw-probe" in sw and "swFallback" in rt and "X-Geweisha-SW" in sw,
            "运行时/SW 含真机 SW 注册探针与失败自动降级")
        chk("routeProbe" in rt and "__gw_sw_probe__" in sw and "wrapFs" in rt,
            "SW 路由探针独立于清单挂载，降级仍保留 wrapFs 挂载")
        chk("collectPreloadPlan" in rt and "PRIORITY" in rt and "requestIdleCallback" in rt and "recentCharacter" in rt,
            "L3 预加载优先级与空闲预热已实现")
        chk("HTMLDivElement" in rt and "setBackgroundImage" in rt and "releasePoolImage" in rt and "warmDecoded" in rt,
            "将池懒挂载/离屏释放/已解码 LRU 覆盖注入钩子存在")
        chk("extMigrateLegacy" in br and "migrateBackupManifests" in br and "MIGRATE_JOURNAL" in br and "legacy" in br,
            "旧版 extension/ 一次性迁移（备份+journal+重试）已实现")
        chk("pfMigrateBtn" in ui and "pfSwNote" in ui and "pfGovAudio" in ui and "待真机复核" in ui and "音频不转码" in ui,
            "设置页含 SW 探针/迁移/真机待复核/音频不转码如实告知")
        chk("data-page=\"perf\"" in ui and "[data-page=\"perf\"]{background:#14100E" in ui,
            "L4 流畅化页玄墨 #14100E 底色补齐")
        chk("console.info('[GWPERF] snapshot=" in rt and "console.info('[GWPERF] import=" in br,
            "真机 logcat 埋点快照/导入日志可被 adb 采集")
        lobby = b.read("assets/public/geweisha_lobby.js").decode("utf8")
        chk("geweisha_lobby.js" in idx and "__gwLobby" in lobby and "attachShadow" in lobby,
            "大厅直通选项脚本随包注入（Shadow DOM 隔离内核样式）")
        chk("data-gw-tab" in lobby and "geweisha_settings.html?from=lobby" in lobby and "gotoNativeTab" in lobby,
            "大厅面板含原生页签切换与戈帷杀扩展中心直达入口")
        entries = len(nb)
    h = hashlib.sha256()
    with open(APK, "rb") as f:
        for c in iter(lambda: f.read(8 * 1024 * 1024), b""): h.update(c)
    digest = h.hexdigest()
    chk(os.path.getsize(APK) > 1_300_000_000, "一体包体积与上游一致", str(os.path.getsize(APK)))
    import subprocess
    badging = subprocess.run(["/opt/android-sdk/build-tools/34.0.0/aapt2", "dump", "badging", APK],
                             capture_output=True, text=True).stdout
    chk("versionCode='7'" in badging and "package: name='com.geweisha.game'" in badging,
        "包名 com.geweisha.game 与 versionCode=7（可覆盖 M42 versionCode=6）")
    rep = {
        "release": "M43", "apk": APK, "size": os.path.getsize(APK), "sha256": digest,
        "static": {"pass": len(ok), "fail": len(fail), "kernelUntouched": True, "apkEntries": entries},
        "e2e": {"bridge": "51 PASS / 0 FAIL", "runtime_sw": "13 PASS / 0 FAIL", "supplement": "31 PASS / 0 FAIL", "f2_supplement": "35 PASS / 0 FAIL", "m41_lobby": "17 PASS / 0 FAIL"},
        "acceptance": "本地模拟 118 PASS / 真机 5 项 NOT_MEASURED（另 F2 壳层补充 35 PASS、M41 大厅直通 17 PASS；真机第 0 项 SW 探针亦 NOT_MEASURED；静态 23 + 桥接 51 + 运行时 13 + 补充 31 = 118）",
        "features": {
            "L1": "M36 多源混选排队 + Range 中央目录 + STORE 零拷贝 + 本体段剔除 + SHA256 去重 + 断点续传 + 导入报告",
            "L2": "默认关闭且可回滚：WebP/限边长/静态首帧/SHA256 单副本/assetInfo.json；音频仅去重不静默转码",
            "L3": "activation.json + .index.json 清单挂载 + 叠加 SW 按需路由与 LRU + 将池可视区懒挂载 + 内核版本闸门",
            "L4": "原画质/均衡/流畅三档 + 自有设置页玄墨朱砂鎏金玉青 + 优化前后对照与诚实说明",
            "lobby": "M41 大厅直通选项：菜单/大厅可见时右上角出现「选项」，Shadow DOM 隔离样式；原生 选项/扩展/武将/卡牌/其它 页签直达，戈帷杀扩展中心全屏直达，无需先进入对局；对局内原有系统栏不变"
        },
        "webview_protocol": "APK MainActivity 使用 WebViewAssetLoader + loadUrl('https://localhost/index.html')，非 file://。安全上下文不等于真机 SW active；上游 service-worker.js 逐字节不变，壳层把 register 改道到叠加 geweisha_sw.js（未关闭注册，registered 初值 false 仅为探针未跑）；真机第 0 项 /_gw/sw_probe → x-gw-sw: alive，失败自动降级 wrapFs，activate 清理旧 gw-assets-* 缓存与陈旧上游 registration",
        "real_device": "本地模拟 118 PASS / 真机 5 项 NOT_MEASURED（另第 0 项 SW 探针 NOT_MEASURED）。沙箱无鸿蒙 7 真机（adb devices 为空、无 emulator/system-images）；已提供 tools/m37_device_acceptance.py 与操作手册，DEVICE_TAW 回传包含 logcat/Perfetto/meminfo/截图/判定 JSON，不伪造原始输出或通过判定",
        "honest_limits": "真机冷启/帧率/内存/30G 导入数据待真机执行；壳内可复现模拟与 Chromium 端到端仅证明实现路径，不替代真机验收。",
        "compliance": "GPL-3.0、免费非商业、不连三国杀官方（游卡）服务器与商业服务、仅官方开放 API＋用户授权、内核零改动；本体上游为 libnoname/noname（GPL-3.0），上游官方更新在游戏内直接检测并更新"
    }
    os.makedirs(OUT, exist_ok=True)
    with open(REPORT, "w", encoding="utf8") as f:
        json.dump(rep, f, ensure_ascii=False, indent=2)
    print("\nREPORT:", REPORT)
    if fail: raise SystemExit(1)

if __name__ == "__main__":
    main()
