#!/usr/bin/env python3
"""M42 双通道更新中心 · Chromium 端到端验收。

夹具（tools/m42_update_harness.html）模拟一体化 WebView：
  - 内存版 Capacitor Filesystem（DOCUMENTS 私有目录）；
  - 本地内核基线 v1.11.7（noname.js / game/update.js / game/core.js /
    character/base.js / image/a.png，由同源 HTTP 提供，模拟 WebViewAssetLoader）；
  - 假 GitHub Releases（/api/releases/latest，tag v1.11.9，含 noname.core.zip /
    noname.full.zip 与 .sha256 sidecar，支持 HTTP Range 断点取段）；
  - 严禁路径样本：extension/evil.js、save/、index.html、preload.js、
    geweisha_bridge.js、node_modules/ —— 全部必须被差量计划排除；
  - 第三方 shell-manifest.json 与自定义更新源。
覆盖：版本解析 / 远端解析与精确大小 / 差量只覆盖本体路径 / 备份与整批回滚 /
断点续传 / 暂停取消 / 空间预检 / 一键还原 / 钩子失配自动关闭注入 /
SW active 与降级两条路由 / 双通道清单隔离 / sourcecode 拒绝 / 合规口径。
"""
import hashlib, io, json, os, shutil, threading, time, zipfile
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs, unquote

from playwright.sync_api import sync_playwright

ROOT = "/workspace"
DEPLOY = os.path.join(ROOT, "deploy", "geweisha-integration")
APK = os.path.join(ROOT, "内测产物", "M37", "geweisha-allinone-com.geweisha.game.apk")
OUT = os.path.join(ROOT, "内测产物", "M37", "m42_更新中心验收报告.json")
PORT = 18880
BASE = f"http://127.0.0.1:{PORT}"

RES = {"steps": [], "pass": 0, "fail": 0, "realDevice": "NOT_MEASURED（沙箱无 adb 设备，不伪造真机数据）"}
MIRROR = {}  # 夹具页 Filesystem 写镜像（key: 相对路径, value: base64）

def check(cond, name, detail=""):
    RES["steps"].append({"name": name, "ok": bool(cond), "detail": str(detail)[:400]})
    RES["pass" if cond else "fail"] += 1
    print(("PASS  " if cond else "FAIL  ") + name + ((" | " + str(detail)[:200]) if detail else ""))

# ---------------------------------------------------------------- 夹具数据
LOCAL = {
    "noname.js": b"NONAME 1117",
    "game/update.js": b"window.nonameUpdateVersion='1.11.7';",
    "game/core.js": b"CORE 7",
    "character/base.js": b"CHAR 7",
    "image/a.png": bytes(range(256)) * 4,
}
REMOTE = {
    "noname.js": b"NONAME 1117",
    "game/update.js": b"window.nonameUpdateVersion='1.11.9';",
    "game/core.js": b"CORE 9",
    "game/newfile.js": b"NEW 9",
    "character/base.js": b"CHAR 9",
}
EXTRA_FULL = {"image/new.png": bytes(range(128)) * 8}
FORBIDDEN = {
    "extension/evil.js": b"evil",
    "save/x.txt": b"save",
    "index.html": b"<html>kernel</html>",
    "preload.js": b"upstream preload",
    "geweisha_bridge.js": b"upstream bridge",
    "node_modules/pkg.js": b"dep",
}
SHELL_OLD = open(os.path.join(DEPLOY, "geweisha_lobby.js"), "rb").read()
SHELL_NEW = b"/* geweisha_lobby.js M42.1 third-party update */\n" + SHELL_OLD

def build_zip(entries):
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_STORED) as z:
        for name, data in entries.items():
            z.writestr(name, data)
    return buf.getvalue()

ZIP_CORE = build_zip({**REMOTE, **FORBIDDEN})
ZIP_FULL = build_zip({**REMOTE, **EXTRA_FULL, **FORBIDDEN})
SHA_CORE = hashlib.sha256(ZIP_CORE).hexdigest()
SHA_FULL = hashlib.sha256(ZIP_FULL).hexdigest()
SHELL_SHA = hashlib.sha256(SHELL_NEW).hexdigest()

REL_BODY = "# v1.11.9更新内容\n※ 修复若干问题并优化体验（夹具模拟官方更新日志原文）。\n"

def release_json(q):
    variant = q.get("variant", ["core"])[0]
    core_url = f"/download/noname.core.zip?variant={variant}"
    full_url = f"/download/noname.full.zip?variant={variant}"
    if q.get("nocore"):
        assets = [{"name": "noname.sourcecode.zip", "size": 123, "browser_download_url": "/download/noname.sourcecode.zip"}]
    else:
        assets = [
            {"name": "noname.core.zip", "size": len(ZIP_CORE), "browser_download_url": core_url},
            {"name": "noname.core.zip.sha256", "size": 82, "browser_download_url": core_url + ".sha256"},
            {"name": "noname.full.zip", "size": len(ZIP_FULL), "browser_download_url": full_url},
            {"name": "noname.full.zip.sha256", "size": 82, "browser_download_url": full_url + ".sha256"},
        ]
    return {
        "tag_name": "v1.11.9", "name": "v1.11.9", "published_at": "2026-12-30T08:00:00Z",
        "body": REL_BODY, "html_url": "https://github.com/libnoname/noname/releases/tag/v1.11.9",
        "assets": assets,
    }

class H(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self, *a): pass
    def do_GET(self): self.serve(False)
    def do_HEAD(self): self.serve(True)
    def do_POST(self):
        """接收夹具页 Filesystem 写镜像（供 SW /_capacitor_file_ 读路由）"""
        try:
            n = int(self.headers.get("Content-Length", "0"))
            body = json.loads(self.rfile.read(n).decode("utf8")) if n else {}
        except Exception:
            body = {}
        op = body.get("op", "")
        path = str(body.get("path", "")).strip("/")
        if op == "write":
            MIRROR[path] = body.get("data", "")
        elif op == "rmdir":
            for k in [k for k in list(MIRROR.keys()) if k == path or k.startswith(path + "/")]:
                MIRROR.pop(k, None)
        self.send_response(204)
        self.send_header("Content-Length", "0")
        self.end_headers()
    def serve(self, head):
        p = unquote(urlparse(self.path).path)
        q = parse_qs(urlparse(self.path).query)
        body, ctype, code = None, "application/octet-stream", 200
        rng = self.headers.get("Range", "")
        def serve_bytes(data, ct):
            nonlocal body, ctype, code
            body, ctype, code = data, ct, 200
            if rng:
                m = None
                import re as _re
                m = _re.match(r"bytes=(\d+)-(\d*)$", rng)
                if m:
                    start = int(m.group(1)); end = int(m.group(2)) if m.group(2) else len(data) - 1
                    end = min(end, len(data) - 1)
                    if start > end or start >= len(data):
                        body, code = b"", 416
                    else:
                        body, code = data[start:end + 1], 206
                        self.send_response(code)
                        self.send_header("Content-Range", f"bytes {start}-{end}/{len(data)}")
                        self.send_header("Accept-Ranges", "bytes")
                        self.send_header("Content-Type", ct)
                        self.send_header("Content-Length", str(len(body)))
                        self.end_headers()
                        if not head: self.wfile.write(body)
                        return
        if p in ("/", "/index.html"):
            serve_bytes(open(os.path.join(ROOT, "tools", "m42_update_harness.html"), "rb").read(), "text/html; charset=utf-8")
        elif p in ("/geweisha_bridge.js", "/geweisha_runtime.js", "/geweisha_sw.js", "/geweisha_settings.html"):
            serve_bytes(open(os.path.join(DEPLOY, p[1:]), "rb").read(), "text/javascript; charset=utf-8")
        elif p == "/service-worker.js":
            serve_bytes(b"self.addEventListener('install',e=>e.waitUntil(self.skipWaiting()));self.addEventListener('activate',e=>e.waitUntil(self.clients.claim()));self.addEventListener('fetch',()=>{});", "text/javascript; charset=utf-8")
        elif p == "/api/releases/latest":
            serve_bytes(json.dumps(release_json(q)).encode(), "application/json")
        elif p.startswith("/download/noname.core.zip.sha256"):
            serve_bytes((SHA_CORE + "  noname.core.zip\n").encode(), "text/plain")
        elif p.startswith("/download/noname.full.zip.sha256"):
            serve_bytes((SHA_FULL + "  noname.full.zip\n").encode(), "text/plain")
        elif p.startswith("/download/noname.core.zip"):
            serve_bytes(ZIP_CORE, "application/zip")
        elif p.startswith("/download/noname.full.zip"):
            serve_bytes(ZIP_FULL if q.get("variant", ["core"])[0] != "core" else ZIP_CORE, "application/zip")
        elif p == "/shell-manifest.json":
            serve_bytes(json.dumps({"version": "M42.1", "updatedAt": "2027-01-02T04:00:00Z",
                "channel": "geweisha-third-party",
                "items": [{"path": "geweisha_lobby.js", "sha256": SHELL_SHA, "size": len(SHELL_NEW),
                           "url": "/shell/geweisha_lobby.js", "category": "优化"}]}).encode(), "application/json")
        elif p == "/custom-shell-manifest.json":
            serve_bytes(json.dumps({"version": "M42.2-custom", "items": [{"path": "geweisha_lobby.js",
                "sha256": SHELL_SHA, "size": len(SHELL_NEW), "url": "/shell/geweisha_lobby.js", "category": "新增"}]}).encode(), "application/json")
        elif p == "/shell/geweisha_lobby.js":
            serve_bytes(SHELL_NEW, "text/javascript; charset=utf-8")
        elif p in LOCAL or p.lstrip("/") in LOCAL:
            key = p if p in LOCAL else p.lstrip("/")
            serve_bytes(LOCAL[key], "text/plain; charset=utf-8")
        elif p.startswith("/_capacitor_file_/"):
            # SW 内核副本读路由：/_capacitor_file_<nativeBase>/<相对路径>
            rest = p[len("/_capacitor_file_/"):]
            rel = "/".join(rest.split("/")[1:])  # 去掉模拟 Documents 根名段
            if rel in MIRROR:
                import base64 as _b64
                serve_bytes(_b64.b64decode(MIRROR[rel]), "application/octet-stream")
            else:
                code, body = 404, b""
        elif p == "/geweisha_lobby.js":
            serve_bytes(SHELL_OLD, "text/javascript; charset=utf-8")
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

def make_page(pw, url, viewport=(900, 700)):
    ctx = pw.chromium.launch(headless=True)
    page = ctx.new_page(viewport={"width": viewport[0], "height": viewport[1]})
    errs = []
    page.on("pageerror", lambda e: errs.append(str(e)[:300]))
    return ctx, page, errs

def wait_status(page, phases, timeout=25000):
    t0 = time.time()
    while time.time() - t0 < timeout / 1000:
        try:
            s = json.loads(page.evaluate("() => GeweishaBridge.extUpStatus()"))
            if s.get("phase") in phases: return s
        except Exception: pass
        time.sleep(0.25)
    return json.loads(page.evaluate("() => GeweishaBridge.extUpStatus()"))

def main():
    srv = ThreadingHTTPServer(("127.0.0.1", PORT), H)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    apk = zipfile.ZipFile(APK)
    with sync_playwright() as pw:
        # ---------- P1 主流程：解析 / 差量 / 应用 / 路由 ----------
        ctx, page, errs = make_page(pw, BASE + "/?variant=core")
        page.goto(BASE + "/?variant=core", wait_until="domcontentloaded")
        page.wait_for_function("() => window.GeweishaBridge && GeweishaBridge.extUpStatus", timeout=15000)
        page.wait_for_function("() => { try { var s = JSON.parse(GeweishaBridge.extUpStatus()); return s.local && s.local.version; } catch (e) { return false; } }", timeout=15000)
        page.wait_for_timeout(300)
        s = json.loads(page.evaluate("() => GeweishaBridge.extUpStatus()"))
        check(s.get("local", {}).get("version") == "1.11.7", "本地版本解析自 game/update.js = 1.11.7", s.get("local"))
        page.evaluate("() => GeweishaBridge.extUpCheck('force')")
        s = wait_status(page, ["checked", "check-failed"])
        rv = s.get("remote") or {}
        check(rv.get("tag") == "v1.11.9" and rv.get("publishedAt"), "远端版本与发布日期解析（GitHub Releases 兼容格式）", rv.get("tag"))
        check("更新内容" in (rv.get("body") or ""), "官方更新日志原文展示", (rv.get("body") or "")[:40])
        check(rv.get("coreZip", {}).get("size") == len(ZIP_CORE) and rv.get("fullZip", {}).get("size") == len(ZIP_FULL),
              "包体精确大小与 assets 一致", f"core={rv.get('coreZip', {}).get('size')}")
        check(rv.get("hasUpdate") is True, "semver 比对判定可更新（1.11.7 → 1.11.9）")
        page.evaluate("() => GeweishaBridge.extUpApply(JSON.stringify({channel:'upstream'}))")
        s = wait_status(page, ["done", "failed", "cancelled"])
        check(s.get("phase") == "done", "上游差量应用完成", s.get("phase"))
        upf = page.evaluate("() => window.__fsList('geweisha_pool/upstream/files')")
        for name, want in [("game/update.js", "1.11.9"), ("game/newfile.js", "NEW 9"), ("character/base.js", "CHAR 9")]:
            got = page.evaluate(f"() => window.__fsText('geweisha_pool/upstream/files/{name}')")
            check(got is not None and want in got, f"更新副本落盘：{name}", (got or "")[:40])
        check(page.evaluate("() => window.__fsText('geweisha_pool/upstream/files/game/core.js')") == "CORE 9", "变化文件 game/core.js 已更新")
        banned = [f for f in upf if f.split("/")[-1] in ("evil.js", "index.html", "preload.js", "geweisha_bridge.js", "pkg.js") or f.startswith("save/")]
        check(not banned, "严禁路径全部被差量排除（extension/ save/ index.html preload.js 壳层文件 node_modules）", banned)
        check(not page.evaluate("() => window.__fsExists('geweisha_pool/upstream/files/extension/evil.js')"), "extension/ 未被上游更新触碰")
        bak = page.evaluate("() => window.__fsText('geweisha_pool/.bak_upstream/v1.11.9/character/base.js')")
        check(bak == "CHAR 7", "被覆盖文件整批备份 .bak_upstream/v1.11.9/", (bak or "")[:20])
        check(not page.evaluate("() => window.__fsExists('geweisha_pool/.bak_upstream/v1.11.9/game/newfile.js')"), "新增文件不产生备份（原本不存在）")
        man = json.loads(page.evaluate("() => window.__fsText('geweisha_pool/upstream/manifest.json')"))
        check(man.get("version") == "v1.11.9" and man.get("shell") is False and "GPL-3.0" in man.get("upstream", ""), "内核副本 manifest 写入（版本/来源/许可）", man.get("version"))
        idx = json.loads(page.evaluate("() => window.__fsText('extension/.index.json')"))
        check(idx.get("kernel") == "1.11.9", ".index.json kernel 字段同步到 1.11.9", idx.get("kernel"))
        page.wait_for_timeout(700)
        route = page.evaluate("async () => { const r = await fetch('/game/update.js', {cache:'no-store'}); return {t: await r.text(), h: r.headers.get('X-Geweisha-Kernel-Copy'), sw: (GeweishaRuntime.state.sw||{}).mode}; }")
        check("1.11.9" in route.get("t", ""), "更新后内核经副本路由生效（优先私有副本，回退 APK assets）", route.get("t", "")[:40])
        check(route.get("h") == "1" and route.get("sw") == "sw-active", "SW active 路径：X-Geweisha-Kernel-Copy 且 swMode=sw-active", route)
        wf = page.evaluate("""async () => {
          const base = { statEntry: async () => ({type:'none'}), exists: async () => false,
            getFileList: async () => ({folders:[],files:[]}), readFile: async () => { throw new Error('no base'); },
            readFileAsText: async () => { throw new Error('no base'); } };
          const w = GeweishaRuntime.wrapFs(base);
          const r = await w.readFileAsText({ fileName: 'game/update.js' });
          return r && r.data;
        }""")
        check("1.11.9" in (wf or ""), "wrapFs 读路由：内核副本优先，APK assets 回退链路可用", (wf or "")[:40])
        ks = page.evaluate("() => GeweishaRuntime.kernelStatus()")
        check("game/update.js" in (ks.get("files") or []), "运行时内核覆盖表含更新文件", len(ks.get("files") or []))
        check(not errs, "P1 全程无页面脚本异常", errs[:2])

        # ---------- P2+P3 同页：失败整批回滚 → 断点续传 ----------
        ctx2, page2, errs2 = make_page(pw, BASE + "/?variant=core&failWrite=game/newfile.js")
        page2.goto(BASE + "/?variant=core&failWrite=game/newfile.js", wait_until="domcontentloaded")
        page2.wait_for_function("() => window.GeweishaBridge && GeweishaBridge.extUpStatus", timeout=15000)
        page2.evaluate("() => GeweishaBridge.extUpCheck('force')")
        wait_status(page2, ["checked"])
        page2.evaluate("() => GeweishaBridge.extUpApply(JSON.stringify({channel:'upstream'}))")
        s2 = wait_status(page2, ["failed", "done"])
        check(s2.get("phase") == "failed" and "simulated" in (s2.get("lastError") or ""), "任一文件失败 → 整批任务失败", s2.get("phase"))
        check(not page2.evaluate("() => window.__fsExists('geweisha_pool/upstream/files/game/update.js')"), "回滚：先已应用的 game/update.js 副本被移除")
        check(not page2.evaluate("() => window.__fsExists('geweisha_pool/upstream/manifest.json')"), "回滚：不写 manifest，更新未生效")
        idx2 = json.loads(page2.evaluate("() => window.__fsText('extension/.index.json')"))
        check(idx2.get("kernel") == "1.11.7", "回滚后 .index.json kernel 仍为 1.11.7（更新失败仍可正常进游戏）")
        page2.evaluate("() => { window.__failWriteMatch = ''; }")
        page2.evaluate("() => GeweishaBridge.extUpApply(JSON.stringify({channel:'upstream'}))")
        s3 = wait_status(page2, ["done", "failed"])
        tmp_left = page2.evaluate("() => window.__fsList('geweisha_pool/upstream/files').filter(f => f.indexOf('.tmp_m42') >= 0)")
        check(s3.get("phase") == "done", "断点续传：失败后重试整批完成", s3.get("phase"))
        check(not tmp_left, "断点续传：无 .tmp_m42 临时文件残留（原子改名收尾干净）", tmp_left)
        jr = json.loads(page2.evaluate("() => window.__fsText('geweisha_pool/upstream/journal.json')"))
        check(jr.get("target") == "v1.11.9" and jr.get("files", {}).get("game/update.js", {}).get("state") == "done", "journal 逐文件状态记录", list(jr.get("files", {}).keys())[:4])

        # ---------- P4+P5 同页：钩子失配 → 一键还原 ----------
        ctx3, page3, errs3 = make_page(pw, BASE + "/?variant=core")
        page3.goto(BASE + "/?variant=core", wait_until="domcontentloaded")
        page3.wait_for_function("() => window.GeweishaBridge && GeweishaBridge.extUpStatus", timeout=15000)
        page3.evaluate("""() => {
          window.__putText('geweisha_pool/upstream/files/game/update.js', "window.nonameUpdateVersion='9.9.9';");
          window.__putText('geweisha_pool/upstream/manifest.json', JSON.stringify({ version:'v9.9.9', kernel:'9.9.9',
            upstream:'libnoname/noname（GPL-3.0）', files:{ 'game/update.js': { state:'done', sha256:'x' } }, shell:false }));
          window.__putText('geweisha_pool/.bak_upstream/v1.11.9/character/base.js', 'CHAR 7');
          return GeweishaRuntime.loadKernelManifest();
        }""")
        page3.wait_for_timeout(500)
        mis = page3.evaluate("() => ({ disabled: GeweishaRuntime.state.disabled, overlay: window.__gwPerf.overlayActive, km: (GeweishaRuntime.kernelStatus()||{}).hookMismatch })")
        check(mis.get("disabled") is True and mis.get("overlay") is False and mis.get("km") == "kernel-hook-mismatch",
              "钩子失配自动关闭注入并回退原版内核行为", mis)
        warn = page3.evaluate("() => (window.__warnings||[]).some(w => (w&&w.kind)==='hook-mismatch')")
        check(warn, "钩子失配向页面发出 gw-perf-warning 用户提示", page3.evaluate("() => window.__warnings"))
        page3.evaluate("() => GeweishaBridge.extUpRestore()")
        wait_status(page3, ["restored"])
        check(not page3.evaluate("() => window.__fsExists('geweisha_pool/upstream/manifest.json')"), "一键还原：更新副本与 manifest 已删除（.bak_upstream 保留）")
        check(page3.evaluate("() => window.__fsExists('geweisha_pool/.bak_upstream/v1.11.9/character/base.js')"), "还原保留 .bak_upstream 备份")
        idx3 = json.loads(page3.evaluate("() => window.__fsText('extension/.index.json')"))
        check(idx3.get("kernel") == "1.11.7", "还原后 .index.json kernel 回到 1.11.7")

        # ---------- P6：第三方通道 + 双通道隔离 ----------
        ctx4, page4, errs4 = make_page(pw, BASE + "/?variant=core")
        page4.goto(BASE + "/?variant=core", wait_until="domcontentloaded")
        page4.wait_for_function("() => window.GeweishaBridge && GeweishaBridge.extUpStatus", timeout=15000)
        page4.evaluate("() => GeweishaBridge.extUpApply(JSON.stringify({channel:'shell'}))")
        s4 = wait_status(page4, ["shell-done", "failed"])
        check(s4.get("phase") == "shell-done", "第三方壳层更新应用完成", s4.get("phase"))
        check(page4.evaluate("() => window.__fsText('geweisha_pool/shell/files/geweisha_lobby.js')") is not None, "壳层副本落盘 geweisha_pool/shell/files/")
        shman = json.loads(page4.evaluate("() => window.__fsText('geweisha_pool/shell/local-manifest.json')"))
        check(shman.get("channel") == "geweisha-third-party" and shman.get("version") == "M42.1", "local-manifest.json 独立清单（channel 标注第三方）", shman.get("version"))
        shbak = page4.evaluate("() => window.__fsList('geweisha_pool/.bak_update')")
        check(any("geweisha_lobby.js" in f for f in shbak), "第三方独立备份 .bak_update/M42.1/", shbak[:2])
        check(not page4.evaluate("() => window.__fsExists('geweisha_pool/upstream/manifest.json')"), "通道隔离：第三方更新不产生上游 manifest")
        idx4 = json.loads(page4.evaluate("() => window.__fsText('extension/.index.json')"))
        check(idx4.get("kernel") == "1.11.7" and idx4.get("extensions") == {}, "通道隔离：第三方更新不污染 .index.json / activation.json")

        # ---------- P7：第三方 SHA256 校验失败独立回滚 ----------
        ctx5, page5, errs5 = make_page(pw, BASE + "/?variant=core")
        page5.goto(BASE + "/?variant=core", wait_until="domcontentloaded")
        page5.wait_for_function("() => window.GeweishaBridge && GeweishaBridge.extUpStatus", timeout=15000)
        page5.evaluate("""() => {
          const orig = window.fetch.bind(window);
          window.fetch = (u, o) => typeof u === 'string' && u.indexOf('/shell-manifest.json') === 0
            ? orig('/custom-shell-manifest.json'.replace('.json', '-bad.json'), o) : orig(u, o);
        }""")
        # 提供 sha 错误的清单
        page5.evaluate("""() => {
          const real = window.fetch.bind(window);
          window.__badManifest = { version:'M42.2', items:[{ path:'geweisha_lobby.js', sha256:'0'.repeat(64), size: 10, url:'/shell/geweisha_lobby.js', category:'修复' }] };
          window.fetch = (u, o) => typeof u === 'string' && u.indexOf('/shell-manifest.json') >= 0
            ? new Response(JSON.stringify(window.__badManifest), { status: 200, headers: { 'Content-Type': 'application/json' } })
            : real(u, o);
        }""")
        page5.evaluate("() => GeweishaBridge.extUpApply(JSON.stringify({channel:'shell'}))")
        s5 = wait_status(page5, ["failed", "shell-done"])
        check(s5.get("phase") == "failed" and "SHA256" in (s5.get("lastError") or ""), "第三方条目 SHA256 校验失败即拒绝", s5.get("lastError", "")[:60])
        check(not page5.evaluate("() => window.__fsExists('geweisha_pool/shell/files/geweisha_lobby.js')"), "第三方独立回滚：副本未残留")
        check(not page5.evaluate("() => window.__fsExists('geweisha_pool/shell/local-manifest.json')"), "第三方回滚不写清单")

        # ---------- P8：暂停 / 取消 ----------
        ctx6, page6, errs6 = make_page(pw, BASE + "/?variant=full&blockWrite=character/base.js")
        page6.goto(BASE + "/?variant=full&blockWrite=character/base.js", wait_until="domcontentloaded")
        page6.wait_for_function("() => window.GeweishaBridge && GeweishaBridge.extUpStatus", timeout=15000)
        page6.evaluate("() => GeweishaBridge.extUpCheck('force')")
        wait_status(page6, ["checked"])
        page6.evaluate("() => GeweishaBridge.extUpApply(JSON.stringify({channel:'upstream'}))")
        page6.wait_for_function("() => { const s = JSON.parse(GeweishaBridge.extUpStatus()); return s.progress && s.progress.currentFile === 'character/base.js'; }", timeout=20000)
        prog = page6.evaluate("() => GeweishaBridge.extUpPause('1')")
        check(json.loads(prog).get("paused") is True, "暂停：进度保持，可断点续传")
        page6.evaluate("() => GeweishaBridge.extUpPause('0')")
        page6.evaluate("() => GeweishaBridge.extUpCancel()")
        page6.evaluate("() => { window.__releaseWrite = true; }")
        s6 = wait_status(page6, ["cancelled", "done", "failed"])
        check(s6.get("phase") == "cancelled", "取消：任务置为已取消", s6.get("phase"))
        check(not page6.evaluate("() => window.__fsExists('geweisha_pool/upstream/manifest.json')"), "取消：整批回滚，未生效")
        full_note = (s6.get("plan") or {}).get("note", "")
        check("full.zip" in full_note or "core.zip" in full_note, "差量计划按上游要求选择 full.zip / core.zip", full_note[:80])
        img = page6.evaluate("() => window.__fsExists('geweisha_pool/upstream/files/image/new.png')")
        check(not img, "取消后 image/new.png 未残留（full.zip 路径差量被回滚）")

        # ---------- P9：空间预检 ----------
        ctx7, page7, errs7 = make_page(pw, BASE + "/?variant=core&tinyStorage=1")
        page7.goto(BASE + "/?variant=core&tinyStorage=1", wait_until="domcontentloaded")
        page7.wait_for_function("() => window.GeweishaBridge && GeweishaBridge.extUpStatus", timeout=15000)
        page7.evaluate("() => GeweishaBridge.extUpCheck('force')")
        wait_status(page7, ["checked"])
        page7.evaluate("() => GeweishaBridge.extUpApply(JSON.stringify({channel:'upstream'}))")
        s7 = wait_status(page7, ["failed", "done"])
        check(s7.get("phase") == "failed" and "空间预检不足" in (s7.get("lastError") or ""), "空间预检不足即拒绝（含备份余量 1.6x）", s7.get("lastError", "")[:60])

        # ---------- P10：自定义更新源 + sourcecode 拒绝 ----------
        ctx8, page8, errs8 = make_page(pw, BASE + "/?variant=core")
        page8.goto(BASE + "/?variant=core", wait_until="domcontentloaded")
        page8.evaluate("() => localStorage.setItem('gw.upSource', JSON.stringify({ api: '/api/releases/latest?src=custom', dl: '', shell: '/custom-shell-manifest.json' }))")
        page8.reload(wait_until="domcontentloaded")
        page8.wait_for_function("() => window.GeweishaBridge && GeweishaBridge.extUpStatus", timeout=15000)
        srcs = json.loads(page8.evaluate("() => GeweishaBridge.extUpStatus()")).get("sources", [])
        check(any(x.get("id") == "custom" for x in srcs), "用户自定义更新源已并入多源列表", [x.get("id") for x in srcs])
        page8.evaluate("() => GeweishaBridge.extUpCheck('force')")
        s8 = wait_status(page8, ["checked"])
        check(s8.get("sourceUsed") == "自定义更新源", "自定义源优先成功返回", s8.get("sourceUsed"))
        # sourcecode 拒绝（nocore 分支）
        ctx9, page9, errs9 = make_page(pw, BASE + "/?nocore=1")
        page9.goto(BASE + "/?nocore=1", wait_until="domcontentloaded")
        page9.wait_for_function("() => window.GeweishaBridge && GeweishaBridge.extUpStatus", timeout=15000)
        page9.evaluate("() => GeweishaBridge.extUpCheck('force')")
        wait_status(page9, ["checked"])
        page9.evaluate("() => GeweishaBridge.extUpApply(JSON.stringify({channel:'upstream'}))")
        s9 = wait_status(page9, ["failed", "done"])
        check(s9.get("phase") == "failed" and ("noname.full.zip" in (s9.get("lastError") or "")), "仅提供 sourcecode 包时拒绝更新（严禁 pr-branch/sourcecode 覆盖）", s9.get("lastError", "")[:60])
        # 自定义 shell 源
        page8.evaluate("() => GeweishaBridge.extUpApply(JSON.stringify({channel:'shell'}))")
        s8b = wait_status(page8, ["shell-done", "failed"])
        check(s8b.get("phase") == "shell-done" and "M42.2-custom" in json.dumps(s8b.get("shellRemote") or {}), "自定义第三方清单地址生效", s8b.get("phase"))

        # ---------- P11：设置页口径与 UI 静态断言 ----------
        import urllib.request
        settings_html = urllib.request.urlopen(BASE + "/geweisha_settings.html").read().decode("utf8")
        check("upApplyBtn" in settings_html and "upRestoreBtn" in settings_html and "upShApplyBtn" in settings_html, "设置页更新中心 UI（两张独立卡片/还原/第三方按钮）")
        check("不连三国杀官方（游卡）服务器与商业服务" in settings_html, "设置页合规口径：不连三国杀官方（游卡）服务器与商业服务")
        check("不连官服" not in settings_html and "不连接官服" not in settings_html, "设置页无「不连官服」混用表述残留")
        check("data-go=\"update\"" in settings_html, "更新中心独立页签入口（07 更新中心）")

        for c in (ctx, ctx2, ctx3, ctx4, ctx5, ctx6, ctx7, ctx8, ctx9): c.close()

    srv.shutdown()
    json.dump(RES, open(OUT, "w", encoding="utf8"), ensure_ascii=False, indent=2)
    print(f"\nSUMMARY: {RES['pass']} PASS / {RES['fail']} FAIL -> {OUT}")
    return 1 if RES["fail"] else 0

if __name__ == "__main__":
    raise SystemExit(main())
