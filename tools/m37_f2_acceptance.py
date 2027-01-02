#!/usr/bin/env python3
"""M37-F2 收尾补充验收（不改动已完成的 118 项本地验收）。

覆盖：
  A. SW 注册改道澄清、/_gw/sw_probe → x-gw-sw: alive、旧缓存与版本升级清理
  B. 迁移冲突 _migrate_conflicts.json 与保留新/保留旧/手动选择入口、
     同分区硬链接优先→rename→复制退化、校验后再删旧目录、中断幂等续迁
  C. 空闲预取可配置、4000 节点将池线性可扩展回归、内存压力自动降档
  D. 真机脚本第 0 项与 DEVICE_TAW 回传包静态核对
"""
import json, os, re, shutil, threading
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from PIL import Image
from playwright.sync_api import sync_playwright

ROOT = "/workspace"
INTEG = os.path.join(ROOT, "deploy", "geweisha-integration")
TOOLS = os.path.join(ROOT, "tools")
WEB = "/tmp/m37f2web"
PORT = 18782
BASE = f"http://127.0.0.1:{PORT}"
NATIVE_REL = "data/user/0/com.geweisha.game/files/Documents"

PASS, FAIL = [], []
def check(ok, name, detail=""):
    (PASS if ok else FAIL).append((name, detail))
    print(("PASS  " if ok else "FAIL  ") + name + ((" | " + detail) if detail else ""), flush=True)

class H(SimpleHTTPRequestHandler):
    def __init__(self, *a, **k): super().__init__(*a, directory=WEB, **k)
    def translate_path(self, path):
        if path.startswith("/_capacitor_file_/"):
            path = "/" + path[len("/_capacitor_file_/"):]
        return super().translate_path(path)
    def log_message(self, *a): pass

STUB_SW = """self.addEventListener('install', e => self.skipWaiting());
self.addEventListener('activate', e => e.waitUntil(self.clients.claim()));
self.addEventListener('fetch', function (e) {
  var u = new URL(e.request.url);
  if (u.pathname.indexOf('/extension/') === 0 && (u.pathname.endsWith('.ts') || u.searchParams.has('raw'))) {
    e.respondWith(new Response('JIT:' + u.pathname, { status: 200, headers: { 'Content-Type': 'application/javascript' } }));
  }
});
"""

def mig_js(p):
    return p.evaluate("() => JSON.parse(document.getElementById('gw').contentWindow.GeweishaBridge.extMigrateStatus())")

def mig_wait(p, phases, timeout=15000):
    p.wait_for_function("""(ph) => {
      const w = document.getElementById('gw').contentWindow;
      if (!w.GeweishaBridge || !w.GeweishaBridge.extMigrateStatus) return false;
      return ph.includes(JSON.parse(w.GeweishaBridge.extMigrateStatus()).phase);
    }""", arg=list(phases), timeout=timeout)

def main():
    shutil.rmtree(WEB, ignore_errors=True)
    os.makedirs(WEB, exist_ok=True)
    for fn in ("geweisha_runtime.js", "geweisha_sw.js", "geweisha_bridge.js", "geweisha_settings.html"):
        shutil.copyfile(os.path.join(INTEG, fn), os.path.join(WEB, fn))
    for fn in ("m37_supplement_harness.html", "m37_migrate_harness.html", "m37_runtime_harness.html"):
        shutil.copyfile(os.path.join(TOOLS, fn), os.path.join(WEB, fn))
    open(os.path.join(WEB, "service-worker.js"), "w").write(STUB_SW)
    os.makedirs(os.path.join(WEB, "img"), exist_ok=True)
    colors = []
    for i in range(60):
        c = (30 + (i * 3) % 180, 60 + (i * 5) % 150, 90 + (i * 7) % 120)
        colors.append(c)
        Image.new("RGB", (48, 48), c).save(os.path.join(WEB, "img", f"{i}.png"))
    nat = os.path.join(WEB, NATIVE_REL, "geweisha_pool/extension/alpha")
    os.makedirs(os.path.join(nat, "image"), exist_ok=True)
    os.makedirs(os.path.join(nat, "audio"), exist_ok=True)
    open(os.path.join(nat, "extension.js"), "wb").write(b"// alpha kernel\n")
    Image.new("RGB", (16, 16), (10, 200, 10)).save(os.path.join(nat, "image", "effect_fire.png"))
    Image.new("RGB", (16, 16), (200, 10, 10)).save(os.path.join(nat, "image", "hero_1.png"))
    open(os.path.join(nat, "audio", "bgm_main.mp3"), "wb").write(b"ID3fakeaudio")

    srv = ThreadingHTTPServer(("127.0.0.1", PORT), H)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    try:
        with sync_playwright() as pw:
            b = pw.chromium.launch(headless=True)

            # ============ A. SW 探针 /_gw/sw_probe + 缓存版本清理 ============
            ctx = b.new_context(viewport={"width": 640, "height": 380})
            page = ctx.new_page()
            page.on("pageerror", lambda e: print("PAGEERROR:", str(e)[:300], flush=True))
            page.goto(f"{BASE}/m37_supplement_harness.html")
            page.wait_for_function("() => window.GeweishaRuntime && window.GeweishaRuntime.state.sw.mode !== 'probing'", timeout=12000)
            if page.evaluate("() => window.GeweishaRuntime.state.sw.mode") == "sw-pending":
                page.reload()
                page.wait_for_function("() => window.GeweishaRuntime.state.sw.mode === 'sw-active'", timeout=12000)
            st = page.evaluate("() => window.GeweishaRuntime.state.sw")
            check(st["mode"] == "sw-active" and st["registered"] and st["active"] and st["routeOk"],
                  "注册改道后 registered/active 探针为实测 true（非关闭注册）", json.dumps(st, ensure_ascii=False))
            pr = page.evaluate("""async () => {
              const r = await fetch('/_gw/sw_probe', {cache:'no-store'});
              return { status: r.status, gw: r.headers.get('x-gw-sw'), legacy: r.headers.get('X-Geweisha-SW'), body: await r.json() };
            }""")
            check(pr["status"] == 200 and pr["gw"] == "alive" and pr["legacy"] == "active" and "M37-F2" in pr["body"]["build"],
                  "真机第 0 项路由 /_gw/sw_probe 返回 x-gw-sw: alive", str(pr))
            rp = st.get("routeProbe") or {}
            check(rp.get("path") == "/_gw/sw_probe" and rp.get("header") == "x-gw-sw"
                  and rp.get("expect") == "alive" and rp.get("ok") is True,
                  "页面探针记录 /_gw/sw_probe 实测结果", str(rp))
            # 预置旧版本缓存残留，再模拟升级激活清理
            cache_clean = page.evaluate("""async () => {
              await caches.open('gw-assets-v0').then(c => c.put('/_capacitor_file_/old.png', new Response('old')));
              await caches.open('gw-assets-v1').then(c => c.put('/_capacitor_file_/cur.png', new Response('cur')));
              await caches.open('upstream-kernel-cache').then(c => c.put('/noname.js', new Response('kernel')));
              const c = navigator.serviceWorker.controller || (await navigator.serviceWorker.ready).active;
              c.postMessage({type:'gw-cache-purge'});
              await new Promise(r => setTimeout(r, 500));
              const names = await caches.keys();
              return { names, oldGone: !names.includes('gw-assets-v0'),
                upstreamKept: names.includes('upstream-kernel-cache') };
            }""")
            check(cache_clean["oldGone"] and cache_clean["upstreamKept"],
                  "版本升级/主动清理删除旧 gw-assets-* 残留，不动上游内核缓存", str(cache_clean))

            # 空闲预取可配置（运行时 API + 桥接持久化）
            page.evaluate("""() => {
              const arena = document.createElement('div'); arena.id = 'arena';
              document.body.appendChild(arena);
              window.lib.config.recentCharacter = ['hero_1'];
            }""")
            check(page.evaluate("() => window.GeweishaRuntime.setPerfConfig({idleWarmLimit:1}).idleWarmLimit") == 1
                  and len(page.evaluate("() => GeweishaRuntime.collectPreloadPlan().rest")) <= 1,
                  "空闲预取上限改为可配置（1 项生效）")
            page.evaluate("() => GeweishaRuntime.setPerfConfig({idleWarmLimit:24})")
            ctx.close()

            # ============ B1. 硬链接优先 + 冲突 _migrate_conflicts.json + 处置 ============
            ctx2 = b.new_context()
            p = ctx2.new_page()
            p.goto(f"{BASE}/m37_migrate_harness.html?link=1&conflict=1")
            mig_wait(p, ["conflicts", "done", "partial", "failed"])
            s = mig_js(p)
            check(s["linkSupported"] is True and s["linkCount"] > 0 and s["copyCount"] == 0,
                  "同分区硬链接优先，零复制、零退化", json.dumps({k: s[k] for k in ["linkSupported", "linkCount", "renameCount", "copyCount"]}))
            cf = json.loads(p.evaluate("""() => document.getElementById('gw').contentWindow.GeweishaBridge.extMigrateConflicts()"""))
            check(cf["pending"] >= 1 and any(c["name"] == "legacyA" and c["rel"] == "extension.js" for c in cf["conflicts"]),
                  "冲突写入 _migrate_conflicts.json", str(cf["conflicts"][:2]))
            check(p.evaluate("() => window.__fsText('geweisha_pool/.migrate/_migrate_conflicts.json')") is not None,
                  "_migrate_conflicts.json 实际落盘")
            p.evaluate("() => document.querySelector('#gw').contentDocument.querySelector('[data-go=perf]').click()")
            p.wait_for_timeout(300)
            ui = p.evaluate("""() => {
              const d = document.querySelector('#gw').contentDocument;
              const box = d.getElementById('pfMigrateConflictsBox');
              return { visible: getComputedStyle(box).display !== 'none',
                hint: d.getElementById('pfMigrateConflictHint').textContent,
                buttons: Array.from(d.querySelectorAll('#pfMigrateConflictList button')).map(b => b.textContent) };
            }""")
            check(ui["visible"] and "保留新" in ui["hint"] and "保留旧" in ui["hint"] and "手动选择" in ui["hint"]
                  and "保留新" in ui["buttons"] and "保留旧" in ui["buttons"] and "手动选择" in ui["buttons"],
                  "设置页可见冲突提示与保留新/保留旧/手动选择入口", str(ui))
            # keep_old 处置
            p.evaluate("""() => document.getElementById('gw').contentWindow.GeweishaBridge.extMigrateConflictResolve('all:keep_old')""")
            mig_wait(p, ["done"])
            s2 = mig_js(p)
            check(s2["conflictPending"] == 0 and s2["phase"] == "done", "冲突处置后续迁完成", str(s2))
            check(p.evaluate("() => window.__fsText('geweisha_pool/extension/legacyA/extension.js')").strip() == "// legacy A",
                  "保留旧：全量库更新为旧目录内容")
            check(p.evaluate("() => window.__fsText('geweisha_pool/.bak_migrate_legacyA/extension.js')").strip() == "// pool new A",
                  "保留旧：原全量库文件已备份可恢复")
            check(not [f for f in p.evaluate("() => window.__fsList('extension')")
                       if f.startswith('extension/') and not f.split('/')[-1].startswith('.')],
                  "校验通过后才清理旧目录")
            ctx2.close()

            # ============ B2. 手动选择 + 硬链接失败退化复制 + 中断幂等续迁 ============
            ctx3 = b.new_context()
            p3 = ctx3.new_page()
            p3.goto(f"{BASE}/m37_migrate_harness.html?failLink=1&forceCopy=1&conflict=1")
            mig_wait(p3, ["conflicts", "done", "failed", "partial"])
            s3 = mig_js(p3)
            check(s3["copyCount"] > 0 and s3["linkCount"] == 0,
                  "硬链接失败后退化为复制并记录 copyCount", str({k: s3[k] for k in ["linkCount", "renameCount", "copyCount"]}))
            spec = json.dumps([{"name": "legacyA", "rel": "extension.js", "decision": "manual", "manualRel": "manual/legacy_extension.js"}])
            p3.evaluate("(spec) => document.getElementById('gw').contentWindow.GeweishaBridge.extMigrateConflictResolve(spec)", spec)
            mig_wait(p3, ["done"])
            check(p3.evaluate("() => window.__fsText('geweisha_pool/extension/legacyA/manual/legacy_extension.js')").strip() == "// legacy A"
                  and p3.evaluate("() => window.__fsText('geweisha_pool/extension/legacyA/extension.js')").strip() == "// pool new A",
                  "手动选择写入自定义相对路径且不覆盖全量库原文件")
            ctx3.close()

            ctx4 = b.new_context()
            p4 = ctx4.new_page()
            p4.goto(f"{BASE}/m37_migrate_harness.html?interrupt=1&failLink=1&forceCopy=1")
            mig_wait(p4, ["partial", "failed", "done"])
            j1 = json.loads(p4.evaluate("() => window.__fsText('geweisha_pool/.migrate/journal.json')") or "{}")
            check(j1.get("exts", {}).get("interruptTarget", {}).get("state") == "failed"
                  and any(k.startswith("interruptTarget/") and v.get("state") == "done" for k, v in (j1.get("files") or {}).items()),
                  "中断时 journal 保留已完成文件与失败状态", str(j1.get("files")))
            p4.evaluate("() => { window.__failWriteMatch=''; window.__failRenameMatch=''; }")
            p4.evaluate("() => document.getElementById('gw').contentWindow.GeweishaBridge.extMigrateLegacy()")
            mig_wait(p4, ["done"])
            check(p4.evaluate("() => window.__fsText('geweisha_pool/extension/interruptTarget/image/x.txt')").strip() == "interrupt-payload"
                  and p4.evaluate("() => window.__fsText('geweisha_pool/extension/interruptTarget/extension.js')").strip() == "// interrupt A",
                  "中断后续迁幂等完成且文件内容一致")
            ctx4.close()

            # ============ C. 4000 节点将池回归（线性可扩展）+ 自动降档 ============
            timings = {}
            for n in (60, 400, 4000):
                c = b.new_context(viewport={"width": 640, "height": 400})
                q = c.new_page()
                q.goto(f"{BASE}/m37_supplement_harness.html")
                q.wait_for_function("() => window.GeweishaRuntime && window.GeweishaRuntime.state.activation", timeout=12000)
                q.wait_for_timeout(200)
                r = q.evaluate("""async (N) => {
                  HTMLDivElement.prototype.setBackgroundImage = function (img) {
                    this.style.backgroundImage = 'url("' + img + '")'; return this;
                  };
                  const d = document.createElement('div'); d.className='dialog';
                  const box = document.createElement('div'); box.className='buttons'; d.appendChild(box);
                  document.body.appendChild(d);
                  const t0 = performance.now();
                  const frag = document.createDocumentFragment();
                  for (let i=0;i<N;i++) {
                    const el = document.createElement('div');
                    el.className='button character'; el.id='c'+i;
                    frag.appendChild(el);
                  }
                  box.appendChild(frag);
                  box.querySelectorAll('.button.character').forEach((el, i) => {
                    el.setBackgroundImage('/img/' + (i % 60) + '.png');
                  });
                  const ms = performance.now() - t0;
                  await new Promise(r => setTimeout(r, 600));
                  return { ms, virt: window.__gwPerf.virtualizedNodes,
                    live: window.__gwPerf.liveBackgrounds,
                    dec: window.__gwPerf.decodeCount,
                    loaded: document.querySelectorAll('[data-gw-loaded="1"]').length };
                }""", n)
                timings[n] = r
                check(r["virt"] == n and 0 < r["live"] <= 120 and r["live"] == r["loaded"] and r["live"] < n,
                      f"将池 {n} 节点仅可视区挂载（live={r['live']}）", str(r))
                if n == 4000:
                    import io
                    def center(blob):
                        im = Image.open(io.BytesIO(blob)).convert("RGB"); return im.getpixel((im.width//2, im.height//2))
                    before = center(q.locator("#c0").screenshot())
                    q.evaluate("() => window.scrollTo(0, document.body.scrollHeight)")
                    q.wait_for_timeout(400)
                    q.evaluate("() => window.scrollTo(0, 0)")
                    q.wait_for_timeout(80)
                    after = center(q.locator("#c0").screenshot())
                    s3 = q.evaluate("() => ({ dec: window.__gwPerf.decodeCount, reuse: window.__gwPerf.decodeReuse })")
                    check(before == colors[0] and after == colors[0], "4000 节点滚回后像素一致无闪白", f"{before} vs {after}")
                    check(s3["reuse"] > 0, "4000 节点滚回复用已解码 LRU", str(s3))
                c.close()
            per60 = timings[60]["ms"] / 60.0
            per4000 = timings[4000]["ms"] / 4000.0
            scale = timings[4000]["ms"] / max(timings[400]["ms"], 0.01)
            check(per4000 < per60 * 4 + 0.05 and 3 < scale < 30,
                  "4000 节点回归呈线性可扩展（非二次爆炸）",
                  f"60={timings[60]['ms']:.2f}ms 400={timings[400]['ms']:.2f}ms 4000={timings[4000]['ms']:.2f}ms 单节点比={per4000/max(per60,1e-6):.2f} 倍数={scale:.1f}")

            c5 = b.new_context()
            q5 = c5.new_page()
            q5.goto(f"{BASE}/m37_supplement_harness.html")
            q5.wait_for_function("() => window.GeweishaRuntime && window.GeweishaRuntime.state.activation", timeout=12000)
            dg = q5.evaluate("""() => {
              const events = [];
              window.addEventListener('gw-perf-warning', e => events.push(e.detail));
              GeweishaRuntime.state.activation.tier = 'original';
              GeweishaRuntime.state.activation.lruBytes = 536870912;
              const a = GeweishaRuntime.autoDowngrade('jsHeapRatio=0.91');
              const b = GeweishaRuntime.autoDowngrade('jsHeapRatio=0.91');
              return { a, b, events, tier: GeweishaRuntime.state.activation.tier,
                lru: GeweishaRuntime.state.activation.lruBytes, metrics: GeweishaRuntime.deviceMetrics() };
            }""")
            check(dg["a"]["to"] == "balanced" and dg["b"]["to"] == "smooth" and dg["tier"] == "smooth"
                  and dg["lru"] <= 96 * 1024 * 1024 and len(dg["events"]) == 2
                  and dg["metrics"]["autoDowngrades"] == 2,
                  "内存压力超内存自动降档 + 收紧 LRU + 用户提示事件", str(dg["a"]))
            c5.close()
            b.close()
    finally:
        srv.shutdown()

    # ============ D. 真机第 0 项与 DEVICE_TAW 回传包静态核对 ============
    dev = open(os.path.join(TOOLS, "m37_device_acceptance.py"), encoding="utf8").read()
    for token in ("0_sw_probe", "/_gw/sw_probe", "x-gw-sw", "0_sw_probe", "DEVICE_TAW",
                  "logcat.txt", "meminfo.txt", "screenshots", "m37_真机验收结果.json", "perfetto"):
        check(token in dev, "真机采集脚本包含 " + token)
    unrun = open(os.path.join(ROOT, "内测产物", "M37", "m37_真机验收结果_未执行.json"), encoding="utf8").read()
    check("0_sw_probe" in unrun and "NOT_MEASURED" in unrun and "安全上下文" in unrun and "DEVICE_TAW" in unrun,
          "真机未执行报告含第 0 项、安全上下文说明与 DEVICE_TAW 回传清单")

    print(f"\nSUMMARY: {len(PASS)} PASS / {len(FAIL)} FAIL")
    if FAIL:
        print("FAILED:", "; ".join(x[0] for x in FAIL))
        raise SystemExit(1)

if __name__ == "__main__":
    main()
