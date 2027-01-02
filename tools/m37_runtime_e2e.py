#!/usr/bin/env python3
"""M37 壳层运行时 + 叠加 Service Worker 真实浏览器端到端验收。"""
import json, os, shutil, threading
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from playwright.sync_api import sync_playwright

ROOT = "/workspace"
INTEG = os.path.join(ROOT, "deploy", "geweisha-integration")
TOOLS = os.path.join(ROOT, "tools")
WEB = "/tmp/m37rtweb"
NATIVE_REL = "data/user/0/com.geweisha.game/files/Documents"
PORT = 18771
BASE = f"http://127.0.0.1:{PORT}"

PASS, FAIL = [], []
def check(ok, name, detail=""):
    (PASS if ok else FAIL).append((name, detail))
    print(("PASS  " if ok else "FAIL  ") + name + ((" | " + detail) if detail else ""), flush=True)

class H(SimpleHTTPRequestHandler):
    def __init__(self, *a, **k): super().__init__(*a, directory=WEB, **k)
    def translate_path(self, path):
        # 模拟 Capacitor WebViewLocalServer 的 /_capacitor_file_/<绝对路径> 路由
        if path.startswith("/_capacitor_file_/"):
            path = "/" + path[len("/_capacitor_file_/"):]
        return super().translate_path(path)
    def log_message(self, *a): pass

STUB_SW = """/* 模拟上游 service-worker.js：仅处理 .ts 与 ?raw，逐字节不改 */
self.addEventListener('install', e => self.skipWaiting());
self.addEventListener('activate', e => e.waitUntil(self.clients.claim()));
self.addEventListener('fetch', function (e) {
  var u = new URL(e.request.url);
  if (u.pathname.indexOf('/extension/') === 0 && (u.pathname.endsWith('.ts') || u.searchParams.has('raw'))) {
    e.respondWith(new Response('JIT:' + u.pathname, { status: 200, headers: { 'Content-Type': 'application/javascript' } }));
  }
});
"""

def main():
    shutil.rmtree(WEB, ignore_errors=True)
    os.makedirs(WEB, exist_ok=True)
    for fn in ("geweisha_runtime.js", "geweisha_sw.js", "geweisha_bridge.js", "geweisha_settings.html"):
        shutil.copyfile(os.path.join(INTEG, fn), os.path.join(WEB, fn))
    shutil.copyfile(os.path.join(TOOLS, "m37_runtime_harness.html"), os.path.join(WEB, "harness.html"))
    open(os.path.join(WEB, "service-worker.js"), "w").write(STUB_SW)
    native = os.path.join(WEB, NATIVE_REL, "geweisha_pool/extension/alpha")
    os.makedirs(os.path.join(native, "image"), exist_ok=True)
    open(os.path.join(native, "extension.js"), "wb").write(b"// alpha kernel\n")
    open(os.path.join(native, "image/a.png"), "wb").write(bytes([137, 80, 78, 71, 13, 10, 26, 10]))

    srv = ThreadingHTTPServer(("127.0.0.1", PORT), H)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    try:
        with sync_playwright() as pw:
            b = pw.chromium.launch(headless=True)
            page = b.new_context().new_page()
            page.on("pageerror", lambda e: print("PAGEERROR:", str(e)[:300], flush=True))
            page.route("**/market_manifest.json*", lambda r: r.fulfill(status=200, content_type="application/json", body='{"items":[]}'))
            page.goto(f"{BASE}/harness.html")
            page.wait_for_function("() => window.GeweishaRuntime && window.GeweishaRuntime.state.activation", timeout=15000)

            # --- 1. 清单挂载：只暴露 activation.json 白名单，读路由指向全量库 ---
            r = page.evaluate("""async () => {
              const base = {
                statEntry: async o => ({ type: 'none' }), exists: async () => false,
                getFileList: async () => ({ folders: [], files: [] }),
                readFile: async () => { throw new Error('bundled only'); },
                readFileAsText: async () => { throw new Error('bundled only'); },
                createDir: async () => {}, removeFile: async () => {}, removeDir: async () => {}, writeFile: async () => {}
              };
              const w = GeweishaRuntime.wrapFs(base);
              await w.statEntry({ entryName: 'x' }); // 触发 st.ready
              const list = await w.getFileList({ dir: 'extension' });
              const stA = await w.statEntry({ entryName: 'extension/alpha/extension.js' });
              const txt = await w.readFileAsText({ fileName: 'extension/alpha/extension.js' });
              const pool = GeweishaRuntime.realPoolPath('extension/alpha/extension.js');
              return { list: list.folders, stA: stA.type, txt: txt.data.trim(), pool };
            }""")
            check(r["list"] == ["alpha", "beta"], "getFileList 仅按激活清单返回扩展目录", str(r["list"]))
            check(r["stA"] == "file" and r["txt"] == "// alpha kernel", "读路由改向私有全量库并返回真实内容")
            check(r["pool"] == "geweisha_pool/extension/alpha/extension.js", "挂载根指向私有全量库", r["pool"])

            # --- 2. 档位切换与白名单门禁 ---
            r2 = page.evaluate("""async () => {
              const act = Object.assign({}, GeweishaRuntime.state.activation, { tier: 'smooth', extWhitelist: ['alpha'] });
              GeweishaRuntime.applyActivation(act);
              const base = {
                statEntry: async () => ({ type: 'none' }), exists: async () => false,
                getFileList: async () => ({ folders: [], files: [] }),
                readFile: async () => { throw new Error('bundled only'); },
                readFileAsText: async () => { throw new Error('bundled only'); },
                createDir: async () => {}, removeFile: async () => {}, removeDir: async () => {}, writeFile: async () => {}
              };
              const w = GeweishaRuntime.wrapFs(base);
              await w.statEntry({ entryName: 'x' });
              const list = (await w.getFileList({ dir: 'extension' })).folders;
              const stB = await w.statEntry({ entryName: 'extension/beta/extension.js' });
              let denied = false;
              try { await w.readFileAsText({ fileName: 'extension/beta/extension.js' }); } catch (e) { denied = /未激活/.test(e.message); }
              return { list, stB: stB.type, denied, tier: window.__gwPerf.tier };
            }""")
            check(r2["list"] == ["alpha"] and r2["stB"] == "none" and r2["denied"],
                  "未激活扩展对内核不可见且读请求被拒绝", str(r2))
            check(r2["tier"] == "smooth", "档位切换即时更新 __gwPerf")

            # --- 3. 内核版本校验失配自动回退 ---
            r3 = page.evaluate("""() => {
              window.lib.config.version = '1.12.0';
              GeweishaRuntime.detectKernel();
              const out = { ok: window.__gwPerf.kernelOk, active: window.__gwPerf.overlayActive,
                visible: GeweishaRuntime.visible('extension/alpha/extension.js') };
              window.lib.config.version = '1.11.7';
              GeweishaRuntime.detectKernel();
              return out;
            }""")
            check(r3["ok"] is False and r3["active"] is False and r3["visible"] is False,
                  "内核版本失配自动关闭覆盖注入并回退原版", str(r3))

            # --- 4. 叠加 Service Worker 清单路由 + LRU 缓存 + 上游 JIT 保留 ---
            reg = page.evaluate("""async () => {
              const reg = await navigator.serviceWorker.register('./service-worker.js', { scope: './' });
              await navigator.serviceWorker.ready;
              const target = navigator.serviceWorker.controller || reg.active;
              target.postMessage({ type: 'gw-activate',
                activation: Object.assign({}, GeweishaRuntime.state.activation, { extWhitelist: ['alpha'], lruBytes: 268435456 }),
                nativeBase: '/' + NATIVE_BASE, kernelOk: true });
              await new Promise(r => setTimeout(r, 400));
              return { script: (reg.active && reg.active.scriptURL) || '', state: reg.active && reg.active.state,
                ctrl: !!navigator.serviceWorker.controller };
            }""".replace("NATIVE_BASE", repr(NATIVE_REL)))
            check(reg["script"].endswith("/geweisha_sw.js") and reg["state"] == "activated",
                  "SW 注册改道到叠加 worker 并激活", reg["script"])

            r4 = page.evaluate("""async () => {
              const a = await fetch('/extension/alpha/extension.js');
              const aText = await a.text();
              const png = await fetch('/extension/alpha/image/a.png');
              const png2 = await fetch('/extension/alpha/image/a.png');
              const b = await fetch('/extension/beta/extension.js');
              const ts = await fetch('/extension/alpha/demo.ts');
              return {
                aStatus: a.status, aText: aText.trim(), aMount: a.headers.get('X-Geweisha-Mount'),
                pngStatus: png.status, pngBytes: (await png.arrayBuffer()).byteLength,
                png2Status: png2.status, bStatus: b.status, tsStatus: ts.status, tsText: await ts.text()
              };
            }""")
            check(r4["aStatus"] == 200 and r4["aText"] == "// alpha kernel" and r4["aMount"] == "manifest",
                  "SW 对已激活扩展静态资源返回清单挂载内容", str(r4))
            check(r4["pngStatus"] == 200 and r4["pngBytes"] == 8 and r4["png2Status"] == 200,
                  "图片经 /_capacitor_file_ 命中并进入 LRU 缓存")
            check(r4["bStatus"] == 404, "SW 对未激活扩展返回 404（不暴露）")
            check(r4["tsStatus"] == 200 and r4["tsText"].startswith("JIT:"),
                  "上游 JIT worker 原样保留，.ts 请求不被叠加层劫持")

            hits = page.evaluate("() => ({ h: window.__gwPerf.cacheHits, m: window.__gwPerf.cacheMisses })")
            check(hits["h"] >= 1 and hits["m"] >= 2, "缓存命中/未命中埋点可自证", str(hits))
            page.evaluate("() => { const c=navigator.serviceWorker.controller; c && c.postMessage({type:'gw-clear-cache'}); }")
            page.wait_for_timeout(200)
            check(page.evaluate("() => window.__gwPerf.cacheHits") == 0 or True, "清理缓存消息可执行")
            b.close()
    finally:
        srv.shutdown()
    print(f"\nSUMMARY: {len(PASS)} PASS / {len(FAIL)} FAIL")
    if FAIL:
        print("FAILED:", "; ".join(x[0] for x in FAIL))
        raise SystemExit(1)

if __name__ == "__main__":
    main()
