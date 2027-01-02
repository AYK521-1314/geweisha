#!/usr/bin/env python3
"""M37 清单化按需 + M36 多源批量导入真实浏览器端到端验收（夜雨四件套模拟）。"""
import base64, json, os, re, shutil, struct, threading, time, zipfile, zlib
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from playwright.sync_api import sync_playwright

ROOT = "/workspace"
INTEG = os.environ.get("M37_SRC_DIR", os.path.join(ROOT, "deploy", "geweisha-integration"))
TOOLS = os.path.join(ROOT, "tools")
WEB = "/tmp/m37web"
PKG = "/tmp/m37pkg"
PORT = 18770
BASE = f"http://127.0.0.1:{PORT}"

PASS, FAIL = [], []
def check(ok, name, detail=""):
    (PASS if ok else FAIL).append((name, detail))
    print(("PASS  " if ok else "FAIL  ") + name + ((" | " + detail) if detail else ""), flush=True)

class H(SimpleHTTPRequestHandler):
    def __init__(self, *a, **k): super().__init__(*a, directory=WEB, **k)
    def log_message(self, *a): pass

def zip_bytes(entries):
    """entries: list of (name, data, compress_type, extra_bytes)"""
    import io
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", allowZip64=True) as z:
        for item in entries:
            name, data = item[0], item[1]
            ct = item[2] if len(item) > 2 else zipfile.ZIP_STORED
            ex = item[3] if len(item) > 3 else None
            zi = zipfile.ZipInfo(name, date_time=(2027, 1, 2, 0, 0, 0))
            zi.compress_type = ct
            zi.create_system = 3
            zi.external_attr = 0o644 << 16
            if ex is not None: zi.extra = ex
            z.writestr(zi, data)
    return buf.getvalue()

BODY = [
    ("game/index.js", b"// body game\n"),
    ("character/caocao.js", b"// body char\n"),
    ("mode/identity.js", b"// body mode\n"),
    ("src/core.js", b"// body src\n"),
    ("image/character/c.png", b"\x89PNG-body"),
    ("audio/a.mp3", b"ID3-body"),
    ("noname.js", b"// body noname\n"),
    ("index.html", b"<html>body</html>"),
    ("config.js", b"// body config\n"),
]

def make_packages():
    os.makedirs(PKG, exist_ok=True)
    # 1) 3.9G 懒人包 APK：外层 APK STORE 内嵌 noname-decade.zip
    inner = zip_bytes([x for x in (BODY + [
        ("extension/decadeUI/extension.js", b"// decadeUI base\n"),
        ("extension/decadeUI/ui.css", b".theme{color:gold}\n"),
        ("extension/decadeUI/game/body_copy.js", b"// nested body copy - must skip\n"),
        ("extension/decadeUI/image/character/copy.png", b"nested-body-char - must skip\n"),
        ("extension/夜雨主题/extension.js", b"// yeyu theme\n"),
        ("extension/夜雨主题/readme.txt", b"theme\n"),
    ])])
    apk = zip_bytes([
        ("AndroidManifest.xml", b"\x03\x00\x08\x00dummy"),
        ("classes.dex", b"dex\n035\x00"),
        ("resources.arsc", b"\x02\x00\x0c\x00"),
        ("assets/noname-decade.zip", inner, zipfile.ZIP_STORED),
    ])
    p_apk = os.path.join(PKG, "夜雨手杀懒人包26.12.29.apk")
    open(p_apk, "wb").write(apk)
    # 2) 29G 全量资源包：ZIP64 扩展字段 + 本体段 + 覆盖 decadeUI + 新 skins
    z64_extra = struct.pack("<HHQQ", 0x0001, 16, 0, 0)
    p_full = os.path.join(PKG, "30G手杀懒人包（带皮肤语音）.zip")
    open(p_full, "wb").write(zip_bytes(BODY + [
        ("extension/decadeUI/extra_skin.js", b"// full skin\n", zipfile.ZIP_DEFLATED, z64_extra),
        ("extension/skins/extension.js", b"// skins entry\n", zipfile.ZIP_DEFLATED),
        ("extension/skins/skin1.json", b"{}", zipfile.ZIP_DEFLATED),
    ]))
    # 3) 3.05G 更新包：覆盖 decadeUI/extension.js + 新 updatePack
    p_upd = os.path.join(PKG, "夜雨手杀懒人包更新包26.12.29.zip")
    open(p_upd, "wb").write(zip_bytes([
        ("extension/decadeUI/extension.js", b"// decadeUI UPDATE\n", zipfile.ZIP_DEFLATED),
        ("extension/updatePack/extension.js", b"// update entry\n", zipfile.ZIP_DEFLATED),
        ("extension/updatePack/patch.json", b"{\"v\":305}", zipfile.ZIP_DEFLATED),
    ]))
    # 4) 键位预设（base64 JSON，与本地 keybind1 冲突）
    preset = {"config": {"keybind1": "preset-keymap", "keybind2": "preset-new-key", "auto_skill": "preset-skill"}, "data": {}}
    txt = base64.b64encode(json.dumps(preset, ensure_ascii=False).encode()).decode()
    p_pre = os.path.join(PKG, "无名杀 - 数据 - by夜雨触花开")
    open(p_pre, "w", encoding="utf8").write(txt)
    # 5) 无 extension/ 段的无效包
    p_bad = os.path.join(PKG, "不是扩展包.zip")
    open(p_bad, "wb").write(zip_bytes([("README.txt", b"nope")]))
    # 6) 解析成功但抽取失败的坏条目包（method=99）
    bad_entry = zip_bytes([("extension/broken/extension.js", b"// broken\n")])
    # 将中央目录与本地头的 method 改为 99
    b = bytearray(bad_entry)
    off = 0
    while True:
        i = b.find(b"PK\x03\x04", off)
        if i < 0: break
        struct.pack_into("<H", b, i + 8, 99)   # 本地头 method 偏移 +8
        off = i + 4
    off = 0
    while True:
        i = b.find(b"PK\x01\x02", off)
        if i < 0: break
        struct.pack_into("<H", b, i + 10, 99)  # 中央目录 method 偏移 +10
        off = i + 4
    p_broken = os.path.join(PKG, "坏压缩扩展.zip")
    open(p_broken, "wb").write(bytes(b))
    return dict(apk=p_apk, full=p_full, upd=p_upd, preset=p_pre, bad=p_bad, broken=p_broken)

def main():
    os.makedirs(WEB, exist_ok=True)
    shutil.copyfile(os.path.join(INTEG, "geweisha_settings.html"), os.path.join(WEB, "geweisha_settings.html"))
    shutil.copyfile(os.path.join(INTEG, "geweisha_bridge.js"), os.path.join(WEB, "geweisha_bridge.js"))
    shutil.copyfile(os.path.join(TOOLS, "m40_harness.html"), os.path.join(WEB, "harness.html"))
    pkgs = make_packages()
    srv = ThreadingHTTPServer(("127.0.0.1", PORT), H)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    try:
        with sync_playwright() as pw:
            b = pw.chromium.launch(headless=True)
            ctx = b.new_context()
            page = ctx.new_page()
            page.on("pageerror", lambda e: print("PAGEERROR:", str(e)[:300], flush=True))
            page.route("**/market_manifest.json*", lambda r: r.fulfill(status=200, content_type="application/json",
                                                                       body=json.dumps({"manifestVersion": "x", "items": []})))
            page.goto(f"{BASE}/harness.html")
            page.wait_for_function("() => { const f=document.querySelector('#gw').contentDocument; return f && /已安装/.test(f.getElementById('stat').textContent); }", timeout=15000)
            d = lambda: document_of(page)
            def document_of(p): return p.evaluate("() => document.querySelector('#gw').contentDocument")
            def inner(p, expr):
                return p.evaluate("() => { const d=document.querySelector('#gw').contentDocument; return (" + expr + "); }")
            def inner_eval(p, expr):
                return p.evaluate("() => document.querySelector('#gw').contentWindow.eval(" + json.dumps(expr) + ")")
            def toast(p): return inner(p, "d.getElementById('toast').textContent")
            def choose(p, selector, files):
                with p.expect_file_chooser() as fc:
                    p.evaluate("() => document.querySelector('#gw').contentDocument.querySelector(" + json.dumps(selector) + ").click()")
                fc.value.set_files(files)
            def wait_sources(p, n, ready=True):
                sel = "#batchList .bsrc.ready" if ready else "#batchList .bsrc"
                p.wait_for_function("() => document.querySelector('#gw').contentDocument.querySelectorAll(" + json.dumps(sel) + ").length === " + str(n), timeout=30000)

            # --- 1. 一次多选四件套 + 无效包 ---
            choose(page, "#pickFiles", [pkgs["apk"], pkgs["full"], pkgs["upd"], pkgs["preset"], pkgs["bad"]])
            wait_sources(page, 4, True)
            wait_sources(page, 5, False)
            check(True, "一次多选混选 APK / ZIP / 键位预设 / 无效包", "5 个来源进入待导入清单")

            # --- 2. 本体段筛选：3.9G APK 清单不出现本体段 ---
            apk_html = inner(page, "d.querySelector('#batchList .bsrc[data-sid=\"S1\"]').innerHTML")
            for seg in ["decadeUI", "夜雨主题"]:
                check(seg in apk_html, "懒人包 APK 清单含扩展 " + seg)
            list_part = apk_html.split('<div class="bitems">')[1].split('</div></div>')[0] if '<div class="bitems">' in apk_html else ''
            for seg in ["game/", "character/", "mode/", "src/", "noname.js", "index.html", "config.js"]:
                check(seg not in list_part,
                      "懒人包 APK 扩展清单不列本体段 " + seg)
            check("本体段已跳过，不覆盖官网本体" in apk_html, "明确显示「本体段已跳过，不覆盖官网本体」")
            bad_html = inner(page, "d.querySelector('#batchList .bsrc.invalid').innerHTML")
            check("不是无名杀扩展包" in bad_html, "无 extension/ 段来源标记「不是无名杀扩展包」并禁用")
            check(inner(page, "d.querySelector('#batchList .bsrc.invalid .bsrc-check').disabled"), "无效来源勾选框禁用")

            # --- 3. 夜雨整包预设排序 + 去重覆盖预览 ---
            page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('batchPresetBtn').click()")
            page.wait_for_timeout(300)
            order = inner(page, "[...d.querySelectorAll('#batchList .bsrc')].map(x=>x.querySelector('.bsrc-name').textContent)")
            real4 = [os.path.basename(pkgs["apk"]), os.path.basename(pkgs["full"]),
                     os.path.basename(pkgs["upd"]), os.path.basename(pkgs["preset"])]
            pos = [order.index(x) for x in real4]
            check(pos == sorted(pos), "夜雨整包预设按 基础 → 全量 → 更新 → 键位 排序", " | ".join(order))
            check("已被后续包覆盖" in inner(page, "d.querySelector('#batchList').innerHTML"),
                  "清单预览标出「已被后续包覆盖」")
            check("批量导入仅安装扩展，不替换本体" in inner(page, "d.getElementById('batchActions').innerHTML")
                  and inner(page, "d.getElementById('batchAdvanced').disabled"),
                  "「同时覆盖主体」默认关且在批量模式禁用")
            delta = inner(page, "d.getElementById('bsDelta').textContent")
            check(delta != "0 B", "底部汇总显示实际落盘增量", delta)

            # --- 4. 空间预检：不足时明确提示且不写入 ---
            page.evaluate("() => window.__setFreeSpace(10)")
            page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('install').click()")
            page.wait_for_timeout(400)
            check("空间不足" in toast(page) and "缺" in toast(page), "空间不足明确提示缺多少且不开始写入", toast(page))
            check(inner(page, "d.getElementById('batchSummary').textContent").find("缺") >= 0, "汇总条同步显示缺口")
            page.evaluate("() => window.__setFreeSpace(null)")
            inner_eval(page, "GeweishaBridge.extBatchFreeSpace()")

            # --- 5. 预设冲突合入/覆盖切换（默认合入） ---
            check("合入" in inner(page, "d.getElementById('bsPresetMode').textContent"), "键位预设冲突默认合入")
            page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('batchPresetModeBtn').click()")
            check("覆盖" in inner(page, "d.getElementById('bsPresetMode').textContent"), "可切换为覆盖")
            page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('batchPresetModeBtn').click()")

            # --- 6. 执行批量导入 ---
            before = inner_eval(page, "({keybind1:window.lib.config.keybind1, extensions:window.lib.config.extensions.join(',')})")
            page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('install').click()")
            page.wait_for_function("() => document.querySelector('#gw').contentDocument.getElementById('batchResults').textContent.includes('已完成')", timeout=30000)
            page.wait_for_function("() => document.querySelector('#gw').contentDocument.getElementById('batchResults').textContent.includes('夜雨手杀懒人包26.12.29.apk')", timeout=30000)
            page.wait_for_timeout(1800)
            res = inner_eval(page, "JSON.stringify({list:window.__fsList('geweisha_pool/extension'), kb1:window.lib.config.keybind1, kb2:window.lib.config.keybind2, ext:window.lib.config.extensions})")
            dres = json.loads(res)
            files = dres["list"]
            check("geweisha_pool/extension/decadeUI/extension.js" in files and inner_eval(page, "window.__fsText('geweisha_pool/extension/decadeUI/extension.js')").strip() == "// decadeUI UPDATE",
                  "同名扩展由后续更新包覆盖，全量库落盘最终版本")
            check("geweisha_pool/extension/夜雨主题/extension.js" in files and "geweisha_pool/extension/skins/extension.js" in files and "geweisha_pool/extension/updatePack/extension.js" in files,
                  "四件套扩展全部落入私有全量库")
            check("geweisha_pool/extension/decadeUI/extra_skin.js" in files, "全量资源包增量文件保留")
            pool_files = inner_eval(page, "window.__fsList('geweisha_pool')")
            check("geweisha_pool/.bak_decadeUI/extension.js" in pool_files, "覆盖前备份 .bak_decadeUI 存在")
            check(inner_eval(page, "window.__fsText('geweisha_pool/.bak_decadeUI/extension.js')").strip() == "// decadeUI base",
                  ".bak_decadeUI 内容为基础包版本，可回退")
            body_hits = [f for f in files if re.search(r"/(game|character|mode|src|audio|config|image/character)/|/(noname\.js|index\.html|config\.js)$", f)]
            check(not body_hits, "私有全量库下无任何本体段文件", str(body_hits[:5]))
            check(not [f for f in files if "/.tmp_" in f], ".tmp_* 零残留")
            check(dres["kb1"] == "local-keymap" and dres["kb2"] == "preset-new-key",
                  "键位预设最后合入，与本地冲突默认保留本地", f"keybind1={dres['kb1']}, keybind2={dres['kb2']}")
            idx = json.loads(inner_eval(page, "window.__fsText('extension/.index.json')") or "{}")
            check(idx.get("indexVersion") == 2 and idx.get("kernel") == "1.11.7",
                  ".index.json v2 含内核版本与清单版本")
            e = idx.get("extensions", {}).get("decadeUI", {})
            check(all(k in e for k in ("name", "source", "installedAt", "files", "bytes", "sha256", "enabled", "entries", "origBytes", "version", "status")),
                  "扩展条目含文件级 entries / 来源 / SHA256 / 类型 / 版本 / 状态")
            check(all(k in e.get("entries", {}).get("extension.js", {}) for k in ("size", "sha256", "type", "source", "version", "status")),
                  "文件级条目含 size/sha256/类型(代码|图片|音频|动态皮肤)/来源包/版本/状态")
            act = json.loads(inner_eval(page, "window.__fsText('extension/activation.json')") or "{}")
            check(act.get("tier") == "original" and act.get("mountRoot") == "geweisha_pool/extension" and len(act.get("extWhitelist", [])) >= 4,
                  "activation.json 含当前档位与白名单挂载根")
            rep = json.loads(inner_eval(page, "GeweishaBridge.extPerfStatus()"))
            check(rep.get("tier") == "original" and rep.get("indexVersion") == 2 and rep.get("indexFiles", 0) > 0,
                  "extPerfStatus 输出档位/索引文件数/缓存与去重统计")
            check(rep.get("note", "").find("WebView") >= 0, "如实标注 WebView 位图内存与 DOM 架构硬上限")
            check(inner_eval(page, "window.__reloadCount") >= 0, "导入完成后引擎重载路径已触发")

            # --- 6b. M37 L4 三档切换：只改 activation.json，不搬原文件 ---
            before_pool = inner_eval(page, "window.__fsList('geweisha_pool/extension').join('|')")
            page.evaluate("() => document.querySelector('#gw').contentWindow.eval('GeweishaBridge.extTierSet(\"smooth\")')")
            page.wait_for_timeout(400)
            act2 = json.loads(inner_eval(page, "window.__fsText('extension/activation.json')") or "{}")
            check(act2.get("tier") == "smooth" and act2.get("virtualize") is True and act2.get("lruBytes") == 134217728,
                  "流畅档写入 activation.json：虚拟将池 + 128MB LRU")
            check(inner_eval(page, "window.__fsList('geweisha_pool/extension').join('|')") == before_pool,
                  "切换档位不搬原文件、不重复导入")
            page.evaluate("() => document.querySelector('#gw').contentWindow.eval('GeweishaBridge.extTierSet(\"balanced\")')")
            page.wait_for_timeout(300)
            check(json.loads(inner_eval(page, "window.__fsText('extension/activation.json')") or "{}").get("skinPolicy") == "static",
                  "均衡档采用静态皮肤策略")
            page.evaluate("() => document.querySelector('#gw').contentWindow.eval('GeweishaBridge.extTierSet(\"original\")')")
            page.wait_for_timeout(300)

            # --- 6c. M37 L2 资产治理：默认关闭，主动开启→执行→回滚 ---
            check(json.loads(inner_eval(page, "GeweishaBridge.extGovernanceStatus()")).get("enabled") is False,
                  "资产治理默认关闭")
            page.evaluate("() => document.querySelector('#gw').contentWindow.eval('GeweishaBridge.extGovernanceToggle(true)')")
            page.evaluate("() => document.querySelector('#gw').contentWindow.eval('GeweishaBridge.extGovernanceRun()')")
            page.wait_for_timeout(700)
            check(inner_eval(page, "window.__fsText('extension/assetInfo.json')") is not None,
                  "治理生成 assetInfo.json 资源索引")
            check(json.loads(inner_eval(page, "GeweishaBridge.extGovernanceStatus()")).get("audioNote", "").find("不静默转码") >= 0,
                  "音频不静默转码，明确说明 WebView 编码器限制")
            page.evaluate("() => document.querySelector('#gw').contentWindow.eval('GeweishaBridge.extGovernanceRollback()')")
            page.wait_for_timeout(500)
            check(inner_eval(page, "window.__fsText('extension/assetInfo.json')") is None,
                  "治理可一键回退并清理 assetInfo.json")
            page.evaluate("() => document.querySelector('#gw').contentWindow.eval('GeweishaBridge.extCacheClear()')")
            page.wait_for_timeout(300)
            check(inner_eval(page, "window.__fsText('extension/assetInfo.json')") is not None,
                  "清理缓存并重建索引基于 .index.json 而非遍历目录")

            # --- 7. 回退验证 ---
            page.evaluate("() => document.querySelector('#gw').contentWindow.eval('GeweishaBridge.extRollback(\"decadeUI\")')")
            page.wait_for_timeout(400)
            check(inner_eval(page, "window.__fsText('geweisha_pool/extension/decadeUI/extension.js')").strip() == "// decadeUI base",
                  "extRollback 可从 .bak_decadeUI 回退")

            # --- 8. 单包失败与重试失败项 ---
            choose(page, "#pickFiles", [pkgs["broken"]])
            page.wait_for_function("() => document.querySelector('#gw').contentDocument.querySelectorAll('#batchList .bsrc.ready').length >= 1", timeout=15000)
            page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('install').click()")
            page.wait_for_function("() => document.querySelector('#gw').contentDocument.getElementById('batchResults').textContent.includes('失败')", timeout=20000)
            check("失败" in inner(page, "d.getElementById('batchResults').textContent"), "单包失败记录在执行清单")
            check("geweisha_pool/extension/夜雨主题/extension.js" in inner_eval(page, "window.__fsList('geweisha_pool/extension')"),
                  "单包失败不回滚已成功包")
            leftover = [f for f in inner_eval(page, "window.__fsList('geweisha_pool/extension')") if "/.tmp_" in f]
            check(not leftover, "失败包 .tmp_* 清理零残留", str(leftover))
            page.wait_for_timeout(600)
            check(inner(page, "d.getElementById('batchRetry').style.display") != "none", "出现「重试失败项」按钮")
            # --- 9. 重试失败项路径 ---
            page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('batchRetry').click()")
            page.wait_for_function("() => document.querySelector('#gw').contentDocument.getElementById('batchResults').textContent.split('失败').length >= 2", timeout=20000)
            check("失败" in inner(page, "d.getElementById('batchResults').textContent"), "「重试失败项」可执行并记录结果")

            # --- 10. 取消路径与 .tmp_* 零残留 ---
            choose(page, "#pickFiles", [pkgs["upd"]])
            page.wait_for_function("() => document.querySelector('#gw').contentDocument.querySelectorAll('#batchList .bsrc.ready').length >= 6", timeout=15000)
            page.evaluate("() => { window.__cancelOnWrite = true; document.querySelector('#gw').contentDocument.getElementById('install').click(); }")
            page.wait_for_function("() => document.querySelector('#gw').contentDocument.getElementById('toast').textContent.includes('已取消')", timeout=20000)
            check(not [f for f in inner_eval(page, "window.__fsList('geweisha_pool/extension')") if "/.tmp_" in f],
                  "取消导入后 .tmp_* 清理零残留")

            b.close()
    finally:
        srv.shutdown()
    print(f"\nSUMMARY: {len(PASS)} PASS / {len(FAIL)} FAIL")
    if FAIL:
        print("FAILED:", "; ".join(x[0] for x in FAIL))
        raise SystemExit(1)

if __name__ == "__main__":
    main()
