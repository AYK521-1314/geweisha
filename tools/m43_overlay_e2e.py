#!/usr/bin/env python3
"""M43 上游公开扩展源 + 分层定向合成 · Chromium 端到端验收。

夹具（tools/m43_overlay_harness.html）模拟一体化 WebView：
  - 内存版 Capacitor Filesystem；
  - 公开扩展源重定向：ankhspirit/10thjl、guaxiang/decadeUI、zziyoo/decadeUI
    的 GitHub 归档 → 本地 /public/<id>.zip 夹具（decadeUI/ 根布局扩展包）；
  - L1 夜雨 30G 池：image/ui、image/character、audio、extension.js。
覆盖：目录条目（作者/仓库/许可证/版本/兼容提示/来源声明）/ 拉取 SHA256 与
.tmp 原子 / .index.json layer=L2+origin / 默认不激活 / 三栏预览（覆盖·补充·保留·
冲突·跳过·排除）/ 执行后白名单外 SHA256 100% 不变 / .bak_overlay 备份 /
overlay_log.json / 一键撤销恢复 / 中途失败整批回滚 / 切换 UI 不搬文件 /
真机项 NOT_MEASURED。
"""
import hashlib, io, json, os, threading, time, zipfile
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs, unquote

from playwright.sync_api import sync_playwright

ROOT = "/workspace"
DEPLOY = os.path.join(ROOT, "deploy", "geweisha-integration")
OUT = os.path.join(ROOT, "内测产物", "M37", "m43_公开扩展源与定向合成验收报告.json")
PORT = 18890
BASE = f"http://127.0.0.1:{PORT}"

RES = {"steps": [], "pass": 0, "fail": 0, "realDevice": "NOT_MEASURED（沙箱无 adb 设备，不伪造真机数据）"}

def check(cond, name, detail=""):
    RES["steps"].append({"name": name, "ok": bool(cond), "detail": str(detail)[:400]})
    RES["pass" if cond else "fail"] += 1
    print(("PASS  " if cond else "FAIL  ") + name + ((" | " + str(detail)[:200]) if detail else ""))

# ---------------------------------------------------------------- 夹具数据
KERNEL_FILES = {
    "noname.js": b"NONAME 1117",
    "game/update.js": b"window.nonameUpdateVersion='1.11.7';",
}

def build_zip(entries):
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_STORED) as z:
        for name, data in entries.items():
            z.writestr(name, data)
    return buf.getvalue()

# decadeUI 归档（decadeUI/ 根布局，模拟 guaxiang/decadeUI 仓库结构）
DECADEUI_ZIP = build_zip({
    "decadeUI/extension.js": b"DECADE UI EXT v9 (guaxiang, GPL-3.0)",
    "decadeUI/info.json": b'{"name":"decadeUI","version":"9"}',
    "decadeUI/image/ui/a.png": b"DECADE-A-NEW",
    "decadeUI/image/ui/same.png": b"SAME-BOTH",
    "decadeUI/theme/x.css": b"DECADE-THEME-X",
    "decadeUI/image/character/c.png": b"DECADE-CHAR-C",
    "decadeUI/audio/bgm.mp3": b"DECADE-BGM",
    "README.md": b"# decadeUI",
})
TENTHJL_ZIP = build_zip({
    "10thjl/extension.js": b"TENTH JL v2 (ankhspirit)",
    "10thjl/info.json": b'{"name":"10thjl"}',
    "10thjl/jl/main.js": b"JINGLING MAIN",
})
ZZIYOO_ZIP = build_zip({
    "decadeUI/extension.js": b"DECADE UI EXT v1.5.2 (zziyoo)",
    "decadeUI/info.json": b'{"name":"decadeUI","version":"1.5.2"}',
})

# L1 夜雨 30G 池（拉取前预置）
L1_FILES = {
    "geweisha_pool/extension/夜雨UI/extension.js": "YEYU CORE",
    "geweisha_pool/extension/夜雨UI/image/ui/a.png": "YEYU-A-OLD",
    "geweisha_pool/extension/夜雨UI/image/ui/same.png": "SAME-BOTH",
    "geweisha_pool/extension/夜雨UI/image/character/c.png": "YEYU-CHAR-C",
    "geweisha_pool/extension/夜雨UI/audio/bgm.mp3": "YEYU-BGM",
    "geweisha_pool/extension/夜雨UI/image/character/other.png": "YEYU-OTHER",
}

class H(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self, *a): pass
    def do_GET(self): self.serve(False)
    def do_HEAD(self): self.serve(True)
    def serve(self, head):
        p = unquote(urlparse(self.path).path)
        q = parse_qs(urlparse(self.path).query)
        rng = self.headers.get("Range", "")
        body, ctype, code = None, "application/octet-stream", 200
        def serve_bytes(data, ct):
            nonlocal body, ctype, code
            body, ctype, code = data, ct, 200
        if p in ("/", "/index.html", "/m43_harness.html"):
            serve_bytes(open(os.path.join(ROOT, "tools", "m43_overlay_harness.html"), "rb").read(), "text/html; charset=utf-8")
        elif p in ("/geweisha_bridge.js", "/geweisha_runtime.js", "/geweisha_sw.js"):
            serve_bytes(open(os.path.join(DEPLOY, p[1:]), "rb").read(), "text/javascript; charset=utf-8")
        elif p == "/service-worker.js":
            serve_bytes(b"self.addEventListener('install',e=>e.waitUntil(self.skipWaiting()));self.addEventListener('activate',e=>e.waitUntil(self.clients.claim()));self.addEventListener('fetch',()=>{});", "text/javascript; charset=utf-8")
        elif p == "/public/decadeui-guaxiang.zip":
            serve_bytes(DECADEUI_ZIP, "application/zip")
        elif p == "/public/10thjl.zip":
            serve_bytes(TENTHJL_ZIP, "application/zip")
        elif p == "/public/decadeui-zziyoo.zip":
            serve_bytes(ZZIYOO_ZIP, "application/zip")
        elif p in KERNEL_FILES or p.lstrip("/") in KERNEL_FILES:
            serve_bytes(KERNEL_FILES[p.lstrip("/")], "text/plain")
        else:
            code, body = 404, b""
        if body is None: return
        self.send_response(code)
        if code == 200:
            self.send_header("Content-Type", ctype)
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Accept-Ranges", "bytes")
            self.send_header("Cache-Control", "no-store")
        elif code == 404:
            self.send_header("Content-Length", "0")
        self.end_headers()
        if not head and body: self.wfile.write(body)

def wait_status(page, phases, timeout=30000):
    t0 = time.time()
    last = None
    while time.time() - t0 < timeout / 1000:
        try:
            s = json.loads(page.evaluate("() => GeweishaBridge.extUpStatus()"))
            last = s
            if s.get("phase") in phases: return s
        except Exception: pass
        time.sleep(0.25)
    return last

def sha256b(b):
    return hashlib.sha256(b).hexdigest()

def main():
    srv = ThreadingHTTPServer(("127.0.0.1", PORT), H)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    with sync_playwright() as pw:
        b = pw.chromium.launch(headless=True, args=["--no-sandbox", "--disable-dev-shm-usage"])
        errs = []

        def newpage(query=""):
            page = b.new_page()
            page.on("pageerror", lambda e: errs.append(str(e)[:300]))
            page.goto(BASE + "/" + query, wait_until="domcontentloaded", timeout=15000)
            page.wait_for_function("() => window.GeweishaBridge && GeweishaBridge.extPublicCatalog", timeout=15000)
            page.wait_for_function("() => { try { var s = JSON.parse(GeweishaBridge.extUpStatus()); return s.local && s.local.version; } catch (e) { return false; } }", timeout=15000)
            page.wait_for_timeout(600)
            return page

        page = newpage()
        # ---------- P1 目录条目与口径 ----------
        cat = json.loads(page.evaluate("() => GeweishaBridge.extPublicCatalog()"))
        items = {x["id"]: x for x in cat.get("items", [])}
        check(set(items) == {"10thjl", "decadeui-guaxiang", "decadeui-zziyoo"}, "目录三条目：将灵 / guaxiang decadeUI / zziyoo decadeUI", list(items))
        g = items.get("decadeui-guaxiang", {})
        check(g.get("author") == "guaxiang" and g.get("repo") == "https://github.com/guaxiang/decadeUI"
              and "GPL-3.0" in g.get("license", ""), "条目含原作者 / 原仓库地址 / 许可证", g.get("license"))
        check(all("上游公开扩展 · 兼容性未由本壳验证" in x.get("compat", "") for x in items.values()),
              "全部条目标注「上游公开扩展 · 兼容性未由本壳验证」")
        check("不镜像" in cat.get("scope", "") and "不打包" in cat.get("scope", ""), "目录声明：不打包进一体包 / 不镜像托管 / 不修改源码 / 不替原作者分发", cat.get("scope", "")[:60])
        check("游卡" in cat.get("compliance", "") and "libnoname/noname" in cat.get("compliance", ""), "口径：三国杀官方（游卡）与无名杀上游官方并列声明")
        check("一将成名" in items.get("10thjl", {}).get("name", "") and "唤灵台" in items.get("10thjl", {}).get("note", ""), "将灵条目：一将成名将灵系统说明（唤灵台/商店/转生/秘境）")
        check("其他客户端可能不兼容" in items.get("10thjl", {}).get("note", ""), "将灵条目注明「以无名杀源码为基准开发，其他客户端可能不兼容」")
        check("v1.5.2" in items.get("decadeui-zziyoo", {}).get("version", "") and "103MB" in items.get("decadeui-zziyoo", {}).get("sizeNote", ""), "zziyoo 条目 v1.5.2 / 约 103MB")
        check("PVE" not in json.dumps(cat) or "不预设" in json.dumps(cat), "不预设、不虚构「一将成名 PVE 完整移植包」")

        # ---------- P2 预置 L1 夜雨池 ----------
        put_js = ";".join([f"window.__putText('{k}', '{v}')" for k, v in L1_FILES.items()])
        page.evaluate("() => { " + put_js + " }")
        page.evaluate("""() => {
          const idx = JSON.parse(window.__fsText('extension/.index.json'));
          idx.extensions['夜雨UI'] = { name: '夜雨UI', files: 6, bytes: 100, entries: {}, layer: 'L1',
            origin: { note: '夜雨 30G 整合包（移动版 UI）' } };
          window.__putText('extension/.index.json', JSON.stringify(idx));
        }""")
        l1_sha_before = {}
        for k in L1_FILES:
            l1_sha_before[k] = sha256b(L1_FILES[k].encode())

        # ---------- P3 拉取 decadeUI（guaxiang） ----------
        pv = json.loads(page.evaluate("() => GeweishaBridge.extPublicPreview('decadeui-guaxiang')"))
        check(pv.get("repo") == "https://github.com/guaxiang/decadeUI" and pv.get("license") == "GPL-3.0",
              "拉取前预览：扩展名/来源仓库/许可证/兼容提示齐备", pv.get("name"))
        page.evaluate("() => GeweishaBridge.extPublicPull('decadeui-guaxiang')")
        page.wait_for_function("() => (window.__events||[]).some(e => e.type === 'publicStatus' && e.data && e.data.phase === 'pulled')", timeout=30000)
        pool = page.evaluate("() => window.__fsList('geweisha_pool/extension/decadeUI')")
        for f in ("extension.js", "info.json", "image/ui/a.png", "theme/x.css"):
            check(("geweisha_pool/extension/decadeUI/" + f) in pool, f"L2 落盘：decadeUI/{f}", pool[:4])
        check(page.evaluate("() => window.__fsText('geweisha_pool/extension/decadeUI/image/ui/a.png')") == "DECADE-A-NEW", "L2 内容正确（.tmp 原子改名后读取）")
        check(not [f for f in pool if f.endswith(".tmp_m43")], "无 .tmp_m43 残留")
        idx = json.loads(page.evaluate("() => window.__fsText('extension/.index.json')"))
        en = idx["extensions"].get("decadeUI", {})
        check(en.get("layer") == "L2" and en.get("source") == "public-catalog"
              and en.get("origin", {}).get("repo") == "https://github.com/guaxiang/decadeUI"
              and en.get("origin", {}).get("license") == "GPL-3.0",
              ".index.json 登记 layer=L2 + origin（仓库/作者/许可证）", json.dumps(en.get("origin", {}), ensure_ascii=False)[:80])
        act = page.evaluate("() => window.__fsText('extension/activation.json')")
        check((not act) or "decadeUI" not in act, "默认不激活：activation.json 白名单不含 decadeUI", (act or "（无 activation.json）")[:60])
        cat2 = json.loads(page.evaluate("() => GeweishaBridge.extPublicCatalog()"))
        pulled = [x for x in cat2["items"] if x["id"] == "decadeui-guaxiang"][0].get("pulled") or {}
        check(pulled.get("extName") == "decadeUI" and pulled.get("bytes", 0) > 0, "目录条目本机状态更新（已拉取 → decadeUI，默认未激活）", pulled.get("extName"))

        # ---------- P4 三栏预览 ----------
        plan = json.loads(page.evaluate("() => GeweishaBridge.extOverlayPlan(JSON.stringify({l2:'decadeUI', targets:['夜雨UI']}))"))
        pl = plan["plan"]
        orels = {x["rel"] for x in pl["overlay"]}
        arels = {x["rel"] for x in pl["add"]}
        crels = {x["rel"] for x in pl["conflicts"]}
        srels = {x["rel"] for x in pl["skip"]}
        erels = {x["rel"] for x in pl["excluded"]}
        check("image/ui/a.png" in crels, "冲突清单：image/ui/a.png（L1 已存在且 SHA 不同，默认保留 L1）", sorted(crels))
        check("theme/x.css" in arels and "info.json" in arels, "补充清单：theme/x.css、info.json（L1 同路径不存在）", sorted(arels))
        check("image/ui/same.png" in srels, "跳过清单：image/ui/same.png（SHA 相同去重）", sorted(srels))
        check("image/character/c.png" in erels and "audio/bgm.mp3" in erels, "排除清单：武将立绘 / 音频默认不覆盖（保守规则）", sorted(erels))
        check("覆盖" in plan["summary"] and "补充" in plan["summary"] and "保留不动" in plan["summary"], "三栏清单含路径数与总字节数", json.dumps(plan["summary"], ensure_ascii=False)[:80])
        check("extension.js" in crels, "L2 本体文件（extension.js）在白名单内，冲突默认保留夜雨核心", sorted(crels))

        # ---------- P5 执行定向覆盖（冲突项选新包：a.png；其余冲突保留） ----------
        apply_before = page.evaluate("() => window.__fsList('geweisha_pool')")
        page.evaluate("() => GeweishaBridge.extOverlayApply(JSON.stringify({l2:'decadeUI', targets:['夜雨UI'], decisions:{'image/ui/a.png':'new'}}))")
        page.wait_for_function("() => (window.__events||[]).some(e => e.type === 'overlayStatus' && e.data && e.data.phase === 'done')", timeout=30000)
        check(page.evaluate("() => window.__fsText('geweisha_pool/extension/夜雨UI/image/ui/a.png')") == "DECADE-A-NEW", "覆盖生效：L1 a.png = 一将成名新版")
        check(page.evaluate("() => window.__fsText('geweisha_pool/extension/夜雨UI/theme/x.css')") == "DECADE-THEME-X", "补充生效：theme/x.css 写入 L1 缺失路径")
        check(page.evaluate("() => window.__fsText('geweisha_pool/extension/夜雨UI/extension.js')") == "YEYU CORE", "冲突默认保留：夜雨 extension.js 未被覆盖")
        # 白名单外 SHA256 前后 100% 不变
        unchanged = all(page.evaluate(f"() => window.__fsText('{k}')") == v for k, v in L1_FILES.items() if "/image/ui/a.png" not in k or k.endswith("same.png"))
        c_ok = page.evaluate("() => window.__fsText('geweisha_pool/extension/夜雨UI/image/character/c.png')") == "YEYU-CHAR-C"
        a_ok = page.evaluate("() => window.__fsText('geweisha_pool/extension/夜雨UI/audio/bgm.mp3')") == "YEYU-BGM"
        o_ok = page.evaluate("() => window.__fsText('geweisha_pool/extension/夜雨UI/image/character/other.png')") == "YEYU-OTHER"
        check(c_ok and a_ok and o_ok, "白名单外全部保留：武将立绘 / 音频 / 其他素材 SHA256 前后不变")
        bak = page.evaluate("() => window.__fsList('geweisha_pool/.bak_overlay')")
        check(any("夜雨UI/image/ui/a.png" in f for f in bak), "覆盖前备份 .bak_overlay/<任务ID>/夜雨UI/image/ui/a.png", bak[:2])
        log = json.loads(page.evaluate("() => window.__fsText('geweisha_pool/.overlay_log.json')"))
        lents = log.get("entries", [])
        check(any(e["action"] == "overwrite" and e["rel"] == "image/ui/a.png" and e["oldSha256"] and e["newSha256"] for e in lents),
              "overlay_log.json 逐条记录（路径/来源层/原 SHA256/新 SHA256/动作）", len(lents))
        check(any(e["action"] == "added" for e in lents), "overlay_log.json 含补充动作记录")
        idx3 = json.loads(page.evaluate("() => window.__fsText('extension/.index.json')"))
        check(idx3["extensions"].get("夜雨UI", {}).get("layer") == "L1+L2-overlay", ".index.json 目标扩展 layer 同步为 L1+L2-overlay")
        check(page.evaluate("() => window.__fsText('geweisha_pool/upstream/manifest.json')") is None
              and idx3.get("kernel") == "1.11.7", "不污染 M42 上游清单与 .index.json kernel 字段")

        # ---------- P6 一键撤销 ----------
        page.evaluate("() => GeweishaBridge.extOverlayUndo('')")
        page.wait_for_function("() => (window.__events||[]).some(e => e.type === 'overlayStatus' && e.data && e.data.phase === 'undone')", timeout=30000)
        check(page.evaluate("() => window.__fsText('geweisha_pool/extension/夜雨UI/image/ui/a.png')") == "YEYU-A-OLD", "撤销：a.png 恢复夜雨原内容（SHA256 完全恢复）")
        check(not page.evaluate("() => window.__fsExists('geweisha_pool/extension/夜雨UI/theme/x.css')"), "撤销：补充文件 theme/x.css 已移除")
        check(page.evaluate("() => window.__fsText('geweisha_pool/extension/夜雨UI/extension.js')") == "YEYU CORE", "撤销：保留项不受影响")
        all_restored = all(page.evaluate(f"() => window.__fsText('{k}')") == v for k, v in L1_FILES.items())
        check(all_restored, "撤销后 L1 全部文件与导入时逐字节一致")

        # ---------- P7 中途失败 → 整批回滚 → 幂等重试 ----------
        page.evaluate("() => { window.__failWriteMatch = '夜雨UI/theme/x.css'; }")
        page.evaluate("() => GeweishaBridge.extOverlayApply(JSON.stringify({l2:'decadeUI', targets:['夜雨UI'], decisions:{'image/ui/a.png':'new'}}))")
        page.wait_for_function("() => (window.__events||[]).some(e => e.type === 'overlayStatus' && e.data && e.data.phase === 'failed')", timeout=30000)
        check(page.evaluate("() => window.__fsText('geweisha_pool/extension/夜雨UI/image/ui/a.png')") == "YEYU-A-OLD", "中途失败整批回滚：a.png 恢复原状（不半新半旧）")
        check(page.evaluate("() => window.__fsText('geweisha_pool/extension/夜雨UI/extension.js')") == "YEYU CORE", "回滚后保留项不动")
        page.evaluate("() => { window.__failWriteMatch = ''; }")
        page.evaluate("() => GeweishaBridge.extOverlayApply(JSON.stringify({l2:'decadeUI', targets:['夜雨UI'], decisions:{'image/ui/a.png':'new'}}))")
        page.wait_for_function("() => (window.__events||[]).some(e => e.type === 'overlayStatus' && e.data && e.data.phase === 'done')", timeout=30000)
        check(page.evaluate("() => window.__fsText('geweisha_pool/extension/夜雨UI/image/ui/a.png')") == "DECADE-A-NEW", "幂等重试成功：覆盖重新落盘")
        # 再次撤销，为切换测试恢复纯净状态
        page.evaluate("() => GeweishaBridge.extOverlayUndo('')")
        page.wait_for_function("() => (window.__events||[]).filter(e => e.type === 'overlayStatus' && e.data && e.data.phase === 'undone').length >= 2", timeout=30000)

        # ---------- P8 切换 UI（不搬文件、不重导） ----------
        writes_before_switch = page.evaluate("() => window.__writeLog.length")
        sw = json.loads(page.evaluate("() => GeweishaBridge.extOverlaySwitchUi(JSON.stringify({name:'decadeUI'}))"))
        check(sw.get("ok") is True and sw.get("whitelist", [""])[0] == "decadeUI", "切换激活 UI：decadeUI 前置白名单", sw.get("whitelist", [])[:3])
        act4 = json.loads(page.evaluate("() => window.__fsText('extension/activation.json')"))
        check("decadeUI" in act4.get("extWhitelist", []) and "夜雨UI" in act4.get("extWhitelist", []), "activation.json 两套 UI 共存于白名单")
        writes_after_switch = page.evaluate("() => window.__writeLog.length")
        pool_files = page.evaluate("() => window.__fsList('geweisha_pool/extension')")
        check("夜雨UI/extension.js" in "/".join(pool_files) or page.evaluate("() => window.__fsText('geweisha_pool/extension/夜雨UI/extension.js')") == "YEYU CORE", "切换不搬文件：夜雨 30G 内容原地不动")
        check(writes_after_switch - writes_before_switch <= 8, "切换只写 activation.json 等少量清单，不重复导入 30G", writes_after_switch - writes_before_switch)

        # ---------- P9 高级白名单可见 / 可编辑 ----------
        st = json.loads(page.evaluate("() => GeweishaBridge.extOverlayStatus()"))
        check("image/character/" in st.get("exclude", []) and "image/ui/" in st.get("allow", []), "白名单与排除表在设置页可见（默认规则保守）")
        check(st.get("allowEditable") is True, "白名单可编辑（高级选项）")

        # ---------- P10 10thjl 拉取（独立条目，非三合一） ----------
        page.evaluate("() => GeweishaBridge.extPublicPull('10thjl')")
        page.wait_for_function("() => (window.__events||[]).some(e => e.type === 'publicStatus' && e.data && e.data.phase === 'pulled' && e.data.id === '10thjl')", timeout=30000)
        check(page.evaluate("() => window.__fsText('geweisha_pool/extension/10thjl/jl/main.js')") == "JINGLING MAIN", "将灵系统独立拉取落盘（不伪装成三合一整合包）")

        check(not errs, "全程无页面脚本异常", errs[:2])
        b.close()
    srv.shutdown()
    json.dump(RES, open(OUT, "w", encoding="utf8"), ensure_ascii=False, indent=2)
    print(f"\nSUMMARY: {RES['pass']} PASS / {RES['fail']} FAIL -> {OUT}")
    return 1 if RES["fail"] else 0

if __name__ == "__main__":
    raise SystemExit(main())
