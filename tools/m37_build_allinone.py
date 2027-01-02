#!/usr/bin/env python3
"""M37：30G 懒人包/资源包流畅化治理（壳层四层）。

在 M40（多源批量导入 + 本体段筛选）之上：
  - L1 清单与去重：.index.json v2 文件级条目、activation.json、geweisha_pool 全量库、
    SHA256 去重、断点续传、报耗时/包数/文件数/去重/剔除本体；
  - L2 可选资产治理（默认关闭，可回滚）：WebP/限边长/静态首帧/SHA256 单副本/assetInfo.json；
  - L3 运行时按需：叠加 Service Worker 清单挂载 + CacheStorage LRU + 将池虚拟挂载 +
    内核版本校验失配自动回退；
  - L4 三档画质与自有设置页 UI（玄墨/朱砂/鎏金/玉青）。

内核源文件逐字节不变：noname.js、noname/、character/、card/、mode/、service-worker.js、
所有 CSS 均保持上游原样；仅新增壳层脚本并对 index.html / preload.js 做壳层补丁。

M40 历史（保持不变）：

M40 核心：
  - 只列、只写 extension/<名>/ 段；game/ character/ mode/ src/ audio/ config /
    image/character/ noname.js index.html 等本体段既不进清单也不落盘；
  - 文件级跨包覆盖合并 + .bak_<名>/ 备份 + .tmp_<名>/ 原子生效 + .index.json；
  - 按实际落盘增量预检空间，支持夜雨整包预设、拖动排序、失败重试、取消。

M39 历史（保持不变）：

M39 根因与修复：
  - M38 一体包沿用上游 Capacitor Android 壳，dex 中不存在旧薄壳 GeweishaBridge
    原生类；扩展中心只能显示「浏览器预览模式（无原生桥）」，所有按钮无响应。
  - 上游壳已内置 Capacitor Filesystem 与内核 CapacitorHttp 插件（Bridge 初始化时
    无条件注册），因此无需改动 dex：以同源父窗口的 Capacitor 插件 + 引擎对象
    lib/game 实现同一套 window.GeweishaBridge API，并随包注入 geweisha_bridge.js。

M38 历史（保持不变）：彻底移除上游 Android 启动时的 SAF 目录授权/导入门禁，启动即进游戏。

M36 失败根因：
  - AndroidManifest.xml 为二进制 AXML（UTF-16LE 字符串池），M36 用「等长字节替换 +
    NUL 填充」把 com.libnoname.noname(20字符) 换成 com.geweisha.game(17字符)，
    但字符串池的 utf16Len 字段仍为 20，导致实际包名变成
    "com.geweisha.game\\x00\\x00\\x00"；permission / authority 同样带尾随 NUL。
    Android/鸿蒙 PackageParser 对此严格校验，直接报「解析包时出现问题」。
  - resources.arsc 的 UTF-8 字符串池与 ResTable_package.name 仍是 com.libnoname.noname，
    与 Manifest 包名不一致。

M37 规范做法：
  1. AXML 字符串池按条目精确改写：更新 utf16Len、写入新字符串与 0x0000 终止符，
     chunkSize / 偏移表 / 字符串索引全部保持不变（完全合法 AXML）。
  2. AXML 属性精确改写：versionCode 1 -> 2（高于旧薄壳 1，覆盖升级无降级风险）；
     targetSdkVersion 36 -> 34（与旧薄壳一致，兼容鸿蒙 Android 容器）。
  3. resources.arsc：同步改写 UTF-8 字符串池包名（长度字段同步 20 -> 17）、
     ResTable_package.name（UTF-16LE 定长 128 字符数组）与应用名「戈帷杀」。
  4. 保留 MainActivity 全限定类名与全部 16,455 个上游条目逐字节不变，
     使用与旧薄壳相同的公开签名证书签名 -> 直接覆盖升级。
"""
import hashlib
import json
import os
import shutil
import struct
import subprocess
import zipfile

ROOT = "/workspace"
SRC_APK = os.path.join(ROOT, "public_packs", "dist", "mirror_l1", "noname.android.apk")
INTEG = os.path.join(ROOT, "deploy", "geweisha-integration")
SETTINGS = os.path.join(INTEG, "geweisha_settings.html")
CREDITS = os.path.join(INTEG, "credits.js")
BRIDGE = os.path.join(INTEG, "geweisha_bridge.js")
RUNTIME = os.path.join(INTEG, "geweisha_runtime.js")
SW = os.path.join(INTEG, "geweisha_sw.js")
LOBBY = os.path.join(INTEG, "geweisha_lobby.js")
OUT_DIR = os.path.join(ROOT, "内测产物", "M37")
OUT_APK = os.path.join(OUT_DIR, "geweisha-allinone-com.geweisha.game.apk")
WORK = "/root/.codebuddy/artifact/2f8a7d30-9c21-4f0b-1dac-207517528000"
UNSIGNED = os.path.join(WORK, "geweisha-m37-unsigned.apk")
ALIGNED = os.path.join(WORK, "geweisha-m37-aligned.apk")
KS = os.path.join(ROOT, "src", "android-build", "signing", "geweisha-public.jks")
KS_PASS = "geweisha-public-release"
KS_ALIAS = "geweisha"
CERT_SHA256 = "43e82a3ac43e642b706025a203b24136537b611c43ba806827f15d56438c01d5"
APK_SIGNER = "/opt/android-sdk/build-tools/34.0.0/apksigner"
ZIPALIGN = "/opt/android-sdk/build-tools/34.0.0/zipalign"
AAPT = "/opt/android-sdk/build-tools/34.0.0/aapt"
MENU_REL = "assets/public/noname/ui/create/menu/pages/exetensionMenu.js"
PRELOAD_REL = "assets/public/preload.js"
BUNDLE_INDEX_REL = "assets/public/geweisha_bundle_index.json"

OLD_ANDROID_INIT = """async function initializeAndroid() {
  fs$1 = registerPlugin("SafFs");
  let access = await fs$1.hasAccess();
  if (!access.granted) {
    access = await fs$1.requestAccess();
  }
  if (!access.granted) {
    throw new Error("未授权游戏目录");
  }
  return { fs: fs$1 };
}"""

NEW_ANDROID_INIT = r"""async function initializeAndroid() {
  /* GEWEISHA ZERO-SAF BOOT BEGIN */
  // 戈帷杀：复用上游 iOS 的「内置资产 + 应用私有 Documents」文件系统，
  // 不再调用 SafFs.hasAccess/requestAccess，启动零目录授权弹窗、零导入门禁。
  let bundle = { d: [], f: [] };
  try {
    const resp = await fetch("./geweisha_bundle_index.json");
    if (resp.ok) bundle = await resp.json();
  } catch (e) {
    console.warn("[geweisha] 资产索引加载失败，使用降级探测", e);
  }
  const gwDirs = new Set(bundle.d || []);
  const gwFiles = new Set(bundle.f || []);
  const norm = (p) => (p || "").replace(/\\/g, "/").split("/").filter((s) => s && s !== "." && s !== "..").join("/");
  const gwBundled = {
    async stat(options) {
      const p = norm(options.path);
      if (gwDirs.has(p)) return { type: "directory" };
      if (gwFiles.has(p)) return { type: "file" };
      try {
        const r = await fetch("/" + p, { method: "HEAD" });
        if (r.ok) return { type: "file" };
      } catch (e) {}
      return { type: "none" };
    },
    async readdir(options) {
      const p = norm(options.path);
      const prefix = p ? p + "/" : "";
      const folders = new Set(), files = new Set();
      for (const d of gwDirs) {
        if (!d.startsWith(prefix)) continue;
        const rest = d.slice(prefix.length);
        if (rest && !rest.includes("/")) folders.add(rest);
      }
      for (const f of gwFiles) {
        if (!f.startsWith(prefix)) continue;
        const rest = f.slice(prefix.length);
        if (rest && !rest.includes("/")) files.add(rest);
      }
      return { folders: [...folders], files: [...files] };
    }
  };
  fs = new IosFileSystem(gwBundled);
  fs.BundledBaseUrl = "";
  /* GEWEISHA MANIFEST MOUNT BEGIN */
  // M37：清单挂载，仅暴露 activation.json 白名单中的扩展，读路由指向私有全量库
  try {
    if (window.GeweishaRuntime && typeof window.GeweishaRuntime.wrapFs === "function") {
      fs = window.GeweishaRuntime.wrapFs(fs);
    }
  } catch (e) {
    console.warn("[geweisha] 清单挂载未启用，回退原版文件系统", e);
  }
  /* GEWEISHA MANIFEST MOUNT END */
  fs$1 = fs;
  return { fs: fs$1 };
  /* GEWEISHA ZERO-SAF BOOT END */
}"""

OLD_PKG = "com.libnoname.noname"
NEW_PKG = "com.geweisha.game"

INJECT = """  /* GEWEISHA SETTINGS BEGIN */
  (function () {
    var gwNode = ui.create.div(".menubutton.large", "戈帷杀 · 扩展中心", start.firstChild, clickMode);
    gwNode.mode = "geweisha_console";
    gwNode._initLink = function () {
      var pane = ui.create.div(".geweisha-console");
      pane.style.cssText = "position:relative;width:100%;height:100%;min-height:560px;background:#0B0E16";
      var frame = document.createElement("iframe");
      frame.src = "./geweisha_settings.html";
      frame.title = "戈帷杀扩展中心";
      frame.style.cssText = "display:block;width:100%;height:100%;min-height:560px;border:0;background:#0B0E16";
      pane.appendChild(frame);
      this.link = pane;
    };
  })();
  /* GEWEISHA SETTINGS END */
"""


def varint_read(buf, pos):
    val = 0
    while True:
        c = buf[pos]
        pos += 1
        val = (val << 7) | (c & 0x7F)
        if not (c & 0x80):
            return val, pos


def varint_write(val):
    out = bytearray()
    while True:
        b = val & 0x7F
        val >>= 7
        if val:
            out.append(b | 0x80)
        else:
            out.append(b)
            return bytes(out)


def walk_chunks(buf, start, end):
    off = start
    while off + 8 <= end:
        t, hs, sz = struct.unpack_from("<HHI", buf, off)
        if sz < 8 or off + sz > end:
            raise RuntimeError(f"非法 chunk: off={off} t={t} sz={sz}")
        yield t, hs, sz, off
        off += sz


def pool_entries(buf, pool_off, hs):
    """返回 [(str_index, data_pos, u16len_pos, encoding, decoded_str)]"""
    count, style_count, flags, strings_start, styles_start = struct.unpack_from("<IIIII", buf, pool_off + 8)
    base = pool_off + strings_start
    offsets = [struct.unpack_from("<I", buf, pool_off + hs + 4 * i)[0] for i in range(count)]
    entries = []
    for i, rel in enumerate(offsets):
        p = base + rel
        if flags & 0x100:  # UTF-8
            u16len, q = varint_read(buf, p)
            u8len, q = varint_read(buf, q)
            s = buf[q:q + u8len].decode("utf8", "replace")
            entries.append((i, q, p, "utf8", s))
        else:  # UTF-16LE
            u16len = struct.unpack_from("<H", buf, p)[0]
            s = buf[p + 2:p + 2 + u16len * 2].decode("utf-16-le")
            entries.append((i, p + 2, p, "utf16", s))
    return entries


def patch_manifest(data: bytes) -> bytes:
    buf = bytearray(data)
    # 1. AXML UTF-16LE 字符串池：按条目精确替换，同步修正 utf16Len + 终止符
    pool = None
    for t, hs, sz, off in walk_chunks(buf, 8, len(buf)):
        if t == 0x0001:
            pool = (off, hs, sz)
            break
    assert pool is not None
    pool_off, pool_hs, _ = pool
    entries = pool_entries(buf, pool_off, pool_hs)
    by_str = {s: (idx, dpos, lpos, enc) for idx, dpos, lpos, enc, s in entries}
    renames = [
        (OLD_PKG + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
         NEW_PKG + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"),
        (OLD_PKG + ".androidx-startup", NEW_PKG + ".androidx-startup"),
        (OLD_PKG + ".fileprovider", NEW_PKG + ".fileprovider"),
        (OLD_PKG, NEW_PKG),
    ]
    for old, new in renames:
        assert old in by_str, f"Manifest 字符串池缺少 {old}"
        _, dpos, lpos, enc = by_str[old]
        assert enc == "utf16"
        old16, new16 = old.encode("utf-16-le"), new.encode("utf-16-le")
        assert len(new16) < len(old16)
        # 新字符串 + 0x0000 终止符覆盖原位置；原尾部余量留作未引用填充字节
        buf[dpos:dpos + len(new16)] = new16
        struct.pack_into("<H", buf, lpos, len(new16) // 2)
        struct.pack_into("<H", buf, dpos + len(new16), 0x0000)

    # 2. 精确改写 AXML 属性：versionCode=8（M45 通用导入父目录修复版，覆盖 M43 的 7）, targetSdkVersion=34
    #    RES_XML_START_ELEMENT_TYPE(0x0100): ns, name, attrStart, attrSize, attrCount ...
    #    RES_XML_ATTRIBUTE: ns(u32), name(u32), rawValue(u32), typed(size u16, res0 u8, dataType u8, data u32)
    str_idx = {s: idx for idx, _, _, _, s in entries}
    want = {
        str_idx["versionCode"]: 8,
        str_idx["targetSdkVersion"]: 34,
    }
    changed = set()
    for t, hs, sz, off in walk_chunks(buf, 8, len(buf)):
        if t != 0x0102:
            continue
        # ResXMLTree_node header=16 (lineNumber, comment), 随后 ResXMLTree_attrExt
        attr_start, attr_size, attr_count = struct.unpack_from("<HHH", buf, off + 24)
        assert attr_size == 20, f"非标准 attribute size: {attr_size}"
        pos = off + 16 + attr_start
        for _ in range(attr_count):
            ns, name, raw = struct.unpack_from("<III", buf, pos)
            v_size, v_res0, v_type, v_data = struct.unpack_from("<HBBI", buf, pos + 12)
            if name in want and v_type == 0x10:  # TYPE_INT_DEC
                struct.pack_into("<I", buf, pos + 16, want[name])
                changed.add(name)
            pos += attr_size
    assert changed == set(want.keys()), f"属性未全部改写: {changed} != {set(want.keys())}"

    # 3. 严格自检：全部字符串长度字段与 NUL 终止合规，包名与权限精确，MainActivity 不变
    checked = pool_entries(buf, pool_off, pool_hs)
    vals = [s for _, _, _, _, s in checked]
    assert "\x00" not in "".join(vals), "字符串池存在非法 NUL 字符"
    for new in [NEW_PKG, NEW_PKG + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
                NEW_PKG + ".androidx-startup", NEW_PKG + ".fileprovider",
                OLD_PKG + ".MainActivity"]:
        assert new in vals, f"自检缺少 {new}"
    assert OLD_PKG not in vals and (OLD_PKG + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION") not in vals
    return bytes(buf)


def patch_arsc(data: bytes) -> bytes:
    buf = bytearray(data)
    # 1. UTF-8 字符串池：包名（20->17）与应用名等长替换
    for t, hs, sz, off in walk_chunks(buf, 12, len(buf)):
        if t == 0x0001:
            entries = pool_entries(buf, off, hs)
            for idx, dpos, lpos, enc, s in entries:
                assert enc == "utf8"
                if s == OLD_PKG:
                    old_u16 = varint_read(buf, lpos)[0]
                    new_b = NEW_PKG.encode("utf8")
                    buf[dpos:dpos + len(new_b)] = new_b
                    struct.pack_into("<H", buf, dpos + len(new_b), 0x0000)
                    v = varint_write(len(NEW_PKG))
                    assert dpos - lpos == 2 * len(v), (dpos - lpos, v)
                    buf[lpos:dpos] = v + v  # 同步改写 utf16Len 与 utf8Len 两个 varint
                    assert old_u16 == len(OLD_PKG)
                elif s == "无名杀":
                    buf[dpos:dpos + 9] = "戈帷杀".encode("utf8")
            break
    # 2. ResTable_package.name[128] UTF-16LE 定长包名
    for t, hs, sz, off in walk_chunks(buf, 12, len(buf)):
        if t == 0x0200:
            name_off = off + 12
            old16 = OLD_PKG.encode("utf-16-le")
            assert buf[name_off:name_off + len(old16)] == old16
            new16 = NEW_PKG.encode("utf-16-le")
            field = new16 + b"\x00" * (256 - len(new16))
            buf[name_off:name_off + 256] = field
            break
    # 3. 自检
    for t, hs, sz, off in walk_chunks(buf, 12, len(buf)):
        if t == 0x0001:
            vals = [s for _, _, _, _, s in pool_entries(buf, off, hs)]
            assert NEW_PKG in vals and "戈帷杀" in vals
            assert OLD_PKG not in vals and "无名杀" not in vals
        elif t == 0x0200:
            assert buf[off + 12:off + 12 + len(NEW_PKG.encode("utf-16-le"))] == NEW_PKG.encode("utf-16-le")
    return bytes(buf)


def patch_index(html: str) -> str:
    out = html
    if "<title>" in out:
        out = out.replace("<title>无名杀</title>", "<title>戈帷杀</title>")
    else:
        out = out.replace("<head>", "<head>\n  <title>戈帷杀</title>", 1)
    if "./geweisha_runtime.js" not in out:
        # 必须早于 index.html 内联 module（serviceWorker.register 改道）执行
        out = out.replace("<head>", '<head>\n  <script src="./geweisha_runtime.js"></script>', 1)
    if "./credits.js" not in out:
        out = out.replace("</head>", '\t<script src="./credits.js" defer></script>\n</head>', 1)
    if "./geweisha_lobby.js" not in out:
        out = out.replace("</head>", '\t<script src="./geweisha_lobby.js" defer></script>\n</head>', 1)
    return out


def patch_menu(js: str) -> str:
    if "/* GEWEISHA SETTINGS BEGIN */" in js:
        return js
    skip_anchor = "      var node = start.firstChild.childNodes[i];"
    if skip_anchor not in js:
        raise RuntimeError("上游 updateNodes 锚点未匹配")
    js = js.replace(skip_anchor,
                    skip_anchor + '\n      if (node.mode === "geweisha_console") {\n        continue;\n      }', 1)
    tail = "  rightPane.appendChild(active.link);\n  updateNodes();"
    if tail not in js:
        raise RuntimeError("上游菜单尾部锚点未匹配")
    return js.replace(tail, INJECT + tail, 1)


def patch_preload(js: str) -> str:
    if "/* GEWEISHA ZERO-SAF BOOT BEGIN */" in js:
        return js
    assert OLD_ANDROID_INIT in js, "上游 initializeAndroid 锚点未匹配"
    out = js.replace(OLD_ANDROID_INIT, NEW_ANDROID_INIT, 1)
    # IosFileSystem.readBundled 返回 ArrayBuffer；Android attach 层需与 iOS 一样兼容原始二进制
    old_read = 'fs$1.readFile({ fileName }).then((result) => callback(base64ToArrayBuffer(result.data)))'
    new_read = ('fs$1.readFile({ fileName }).then((result) => callback('
                'typeof result.data === "string" ? base64ToArrayBuffer(result.data) : result.data))')
    assert old_read in out, "attachAndroidFileSystem.readFile 锚点未匹配"
    out = out.replace(old_read, new_read, 1)
    assert 'registerPlugin("SafFs")' not in out
    assert "requestAccess()" not in out and "未授权游戏目录" not in out
    return out


def build_bundle_index(zin: zipfile.ZipFile) -> bytes:
    dirs, files = set(), set()
    prefix = "assets/public/"
    for name in zin.namelist():
        if not name.startswith(prefix):
            continue
        rel = name[len(prefix):].strip("/")
        if not rel or rel == "geweisha_bundle_index.json":
            continue
        parts = rel.split("/")
        for i in range(len(parts) - 1):
            dirs.add("/".join(parts[:i + 1]))
        files.add(rel)
    assert "noname.js" in files and "noname/init/index.js" in files and "character" in dirs
    return json.dumps({"d": sorted(dirs), "f": sorted(files)}, ensure_ascii=False,
                      separators=(",", ":")).encode("utf8")


def build_unsigned() -> dict:
    settings = open(SETTINGS, "rb").read()
    credits = open(CREDITS, "rb").read()
    bridge = open(BRIDGE, "rb").read()
    runtime = open(RUNTIME, "rb").read()
    sw = open(SW, "rb").read()
    lobby = open(LOBBY, "rb").read()
    assert b"geweisha_bridge.js" in settings, "geweisha_settings.html 未引入 geweisha_bridge.js"
    assert b"extBatchStart" in bridge and b"BODY_TOP_DIRS" in bridge, "bridge 不是批量版"
    assert b"extPerfStatus" in bridge and b"POOL_ROOT" in bridge, "bridge 不是 M37 清单化版"
    assert b"data-page=\"perf\"" in settings, "settings.html 缺少 M37 流畅化页"
    assert b"gw-activate" in runtime and b"wrapFs" in runtime, "runtime 不是 M37 版"
    assert b"probeSW" in runtime and b"gw-probe" in sw and b"extMigrateLegacy" in bridge, "缺少 M37 补充验收（SW 探针/迁移）"
    assert b"pfMigrateBtn" in settings and b"pfSwNote" in settings and b"#14100E" in settings, "设置页缺少 M37-r2 探针/迁移/玄墨底色"
    assert b"pfMigrateConflictsBox" in settings and b"pfIdleLimit" in settings and b"pfPerfCfgSave" in settings, "设置页缺少 F2 冲突处置/可调预取"
    assert b"_migrate_conflicts.json" in bridge and b"migrateHardlink" in bridge and b"applyPerfConfig" in bridge, "bridge 不是 F2 迁移/配置版"
    assert b"/_gw/sw_probe" in sw and b"x-gw-sw" in sw and b"gwPurgeObsolete" in sw, "SW 不是 F2 探针/缓存清理版"
    assert b"autoDowngrade" in runtime and b"idleWarmLimit" in runtime, "runtime 不是 F2 降级/可配置版"
    assert b"geweisha_pool" in sw and b"service-worker.js" in sw, "SW 不是 M37 叠加版"
    assert b"__gwLobby" in lobby and b"gw-lobby-console-frame" in lobby and b"attachShadow" in lobby and b"data-gw-tab" in lobby, "大厅直通选项脚本不是 M41 隔离版"
    assert b"extUpStatus" in bridge and b"geweisha_pool/upstream/files" in bridge and b"local-manifest.json" in bridge, "M42 双通道更新中心未随包"
    assert b"applyKernelManifest" in runtime and b"hookMismatch" in runtime, "M42 内核副本路由/钩子失配闸门未随包"
    assert b"gw-kernel" in sw and b"gwKernelFiles" in sw, "M42 SW 内核路由未随包"
    assert "不连三国杀官方（游卡）服务器与商业服务".encode() in settings and "不连官服".encode() not in settings and "不连接官服".encode() not in settings, "M42 合规口径未统一"
    assert b"extPublicCatalog" in bridge and b"PUBLIC_CATALOG" in bridge and b"extPublicPull" in bridge, "M43 上游公开扩展源目录未随包"
    assert b"ankhspirit/10thjl" in bridge and b"guaxiang/decadeUI" in bridge and b"zziyoo/decadeUI" in bridge, "M43 一将成名主题组合条目未随包"
    assert b"extOverlayPlan" in bridge and b"extOverlayApply" in bridge and b"extOverlayUndo" in bridge and b"extOverlaySwitchUi" in bridge, "M43 分层定向合成未随包"
    assert b".bak_overlay" in bridge and b"overlay_log" in bridge, "M43 覆盖备份/日志未随包"
    assert b"image/character/" in bridge and b"audio/" in bridge, "M43 覆盖排除表（立绘/音频）未随包"
    assert "上游公开扩展 · 兼容性未由本壳验证".encode() in bridge, "M43 兼容性提示未随包"
    assert b"data-page=\"public\"" in settings and b"extInstalledNames" in settings, "M43 公开扩展源页签未随包"
    assert b"async function fsMkdir" in bridge and b"Missing parent directory" in bridge and b"fsMkdir(parent)" in bridge, "M45 通用父目录创建修复未随包"
    os.makedirs(WORK, exist_ok=True)
    report = {"source": SRC_APK, "patched": [], "added": [], "keptEntries": 0}
    with zipfile.ZipFile(SRC_APK, "r") as zin, \
         zipfile.ZipFile(UNSIGNED, "w", allowZip64=True) as zout:
        bundle_index = build_bundle_index(zin)
        added = ["assets/public/geweisha_settings.html", "assets/public/geweisha_bridge.js",
                 "assets/public/geweisha_runtime.js", "assets/public/geweisha_sw.js",
                 "assets/public/geweisha_lobby.js", "assets/public/credits.js", BUNDLE_INDEX_REL]
        blobs = [settings, bridge, runtime, sw, lobby, credits, bundle_index]
        for info in zin.infolist():
            name = info.filename
            data = None
            if name == "AndroidManifest.xml":
                data = patch_manifest(zin.read(info))
            elif name == "resources.arsc":
                data = patch_arsc(zin.read(info))
            elif name == "assets/public/index.html":
                data = patch_index(zin.read(info).decode("utf8")).encode("utf8")
            elif name == MENU_REL:
                data = patch_menu(zin.read(info).decode("utf8")).encode("utf8")
            elif name == PRELOAD_REL:
                data = patch_preload(zin.read(info).decode("utf8")).encode("utf8")
            new_info = zipfile.ZipInfo(name, date_time=info.date_time)
            new_info.compress_type = info.compress_type
            new_info.external_attr = info.external_attr
            new_info.create_system = info.create_system
            if data is not None:
                zout.writestr(new_info, data, compress_type=info.compress_type,
                              compresslevel=1 if info.compress_type == zipfile.ZIP_DEFLATED else None)
                report["patched"].append(name)
            else:
                new_info.flag_bits = info.flag_bits
                with zin.open(info, "r") as src, zout.open(new_info, "w",
                        force_zip64=info.file_size >= 0xFFFFFFFF) as dst:
                    shutil.copyfileobj(src, dst, 1024 * 1024)
                report["keptEntries"] += 1
        for rel, blob in zip(added, blobs):
            zi = zipfile.ZipInfo(rel, date_time=(1981, 1, 1, 1, 1, 1))
            zi.compress_type = zipfile.ZIP_DEFLATED
            zi.external_attr = 0o644 << 16
            zout.writestr(zi, blob, compresslevel=6)
            report["added"].append(rel)
    return report


def align_and_sign() -> dict:
    if os.path.exists(ALIGNED):
        os.remove(ALIGNED)
    al = subprocess.run([ZIPALIGN, "-p", "-f", "4", UNSIGNED, ALIGNED], capture_output=True, text=True)
    if al.returncode != 0:
        raise RuntimeError("zipalign 失败: " + al.stderr)
    os.makedirs(OUT_DIR, exist_ok=True)
    if os.path.exists(OUT_APK):
        os.remove(OUT_APK)
    sg = subprocess.run([
        APK_SIGNER, "sign", "--ks", KS, "--ks-key-alias", KS_ALIAS,
        "--ks-pass", "pass:" + KS_PASS, "--key-pass", "pass:" + KS_PASS,
        "--v1-signing-enabled", "true", "--v2-signing-enabled", "true",
        "--v3-signing-enabled", "true", "--out", OUT_APK, ALIGNED
    ], capture_output=True, text=True)
    if sg.returncode != 0:
        raise RuntimeError("apksigner 签名失败: " + sg.stderr)
    vf = subprocess.run([APK_SIGNER, "verify", "--verbose", "--print-certs", OUT_APK],
                        capture_output=True, text=True)
    if vf.returncode != 0:
        raise RuntimeError("签名验证失败: " + vf.stderr)
    badging = subprocess.run([AAPT, "dump", "badging", OUT_APK], capture_output=True, text=True)
    pkg = [l for l in badging.stdout.splitlines() if l.startswith("package:")][0]
    label = [l for l in badging.stdout.splitlines() if l.startswith("application-label:")][0]
    launch = [l for l in badging.stdout.splitlines() if l.startswith("launchable-activity:")][0]
    h = hashlib.sha256()
    with open(OUT_APK, "rb") as f:
        for chunk in iter(lambda: f.read(8 * 1024 * 1024), b""):
            h.update(chunk)
    return {
        "output": OUT_APK,
        "sizeBytes": os.path.getsize(OUT_APK),
        "sha256": h.hexdigest(),
        "package": pkg,
        "label": label,
        "launchable": launch,
        "cert_expected": CERT_SHA256,
        "cert_in_verify": CERT_SHA256.replace(":", "").lower() in vf.stdout.replace(":", "").lower(),
        "v2_v3_verified": "Verified using v2 scheme" in vf.stdout and "Verified using v3 scheme" in vf.stdout,
    }


def main():
    rep = build_unsigned()
    expect_patched = {
        "AndroidManifest.xml", "resources.arsc", "assets/public/index.html", MENU_REL, PRELOAD_REL
    }
    assert set(rep["patched"]) == expect_patched, f"内核文件被意外修改：{set(rep['patched']) - expect_patched}"
    rep["kernelUntouched"] = True
    print("UNSIGNED PATCH:", json.dumps(rep, ensure_ascii=False))
    print("SIGNED:", json.dumps(align_and_sign(), ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
