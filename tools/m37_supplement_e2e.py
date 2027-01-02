#!/usr/bin/env python3
"""M37 补充验收：SW 探针/降级、将池视觉回归、预加载优先级、旧扩展迁移、设置页如实标注与玄墨底色。"""
import io, json, os, shutil, threading
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from PIL import Image
from playwright.sync_api import sync_playwright

ROOT = "/workspace"
INTEG = os.path.join(ROOT, "deploy", "geweisha-integration")
TOOLS = os.path.join(ROOT, "tools")
WEB = "/tmp/m37sup"
PORT = 18781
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

def pixel_of_bytes(png_bytes):
    im = Image.open(io.BytesIO(png_bytes)).convert("RGB")
    w, h = im.size
    return im.getpixel((w // 2, h // 2))

def main():
    shutil.rmtree(WEB, ignore_errors=True)
    os.makedirs(WEB, exist_ok=True)
    for fn in ("geweisha_runtime.js", "geweisha_sw.js", "geweisha_bridge.js", "geweisha_settings.html"):
        shutil.copyfile(os.path.join(INTEG, fn), os.path.join(WEB, fn))
    for fn in ("m37_supplement_harness.html", "m37_migrate_harness.html"):
        shutil.copyfile(os.path.join(TOOLS, fn), os.path.join(WEB, fn))
    open(os.path.join(WEB, "service-worker.js"), "w").write(STUB_SW)

    # 60 张纯色图片（每张 72x72，便于像素级视觉回归）
    os.makedirs(os.path.join(WEB, "img"), exist_ok=True)
    colors = []
    for i in range(60):
        c = (30 + (i * 3) % 180, 60 + (i * 5) % 150, 90 + (i * 7) % 120)
        colors.append(c)
        Image.new("RGB", (72, 72), c).save(os.path.join(WEB, "img", f"{i}.png"))
    # SW 挂载路径所需资源（用于预加载 P0/P1/P2 真正命中）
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

            # ============ A. 正常环境：SW 注册探针 + 预加载优先级 + 将池视觉回归 ============
            ctx = b.new_context(viewport={"width": 640, "height": 380})
            page = ctx.new_page()
            page.on("pageerror", lambda e: print("PAGEERROR:", str(e)[:300], flush=True))
            page.goto(f"{BASE}/m37_supplement_harness.html")
            page.wait_for_function("() => window.GeweishaRuntime && window.GeweishaRuntime.state.activation", timeout=15000)
            page.wait_for_function("() => window.GeweishaRuntime.state.sw.mode !== 'probing'", timeout=12000)
            st = page.evaluate("() => window.GeweishaRuntime.state.sw")
            if st["mode"] == "sw-pending":
                page.reload()
                page.wait_for_function("() => window.GeweishaRuntime && window.GeweishaRuntime.state.activation", timeout=15000)
                page.wait_for_function("() => ['sw-active','fallback'].includes(window.GeweishaRuntime.state.sw.mode)", timeout=12000)
                st = page.evaluate("() => window.GeweishaRuntime.state.sw")
            check(st["protocol"] == "http:" and st["secure"] is True, "本机 http 回环为安全上下文（真机为 https://localhost）", f"{st['protocol']} secure={st['secure']}")
            check(st["mode"] == "sw-active" and st["registered"] and st["active"] and st["probeAck"] and st["controlled"] and st["routeOk"],
                  "SW 注册探针全链路通过：注册→激活→消息探针→受控→路由探针", json.dumps(st, ensure_ascii=False))
            pr = page.evaluate("""async () => {
              const r = await fetch('/__gw_sw_probe__', {cache:'no-store'});
              return { status: r.status, hdr: r.headers.get('X-Geweisha-SW'), body: await r.text() };
            }""")
            check(pr["status"] == 200 and pr["hdr"] == "active", "SW 路由探针返回 X-Geweisha-SW: active", str(pr))

            # --- 预加载优先级 ---
            page.evaluate("""() => {
              const arena = document.createElement('div'); arena.id = 'arena';
              arena.innerHTML = '<div class="player"><div class="avatar" style="background-image:url(\\'/img/0.png\\')"></div></div>'
                + '<div class="player"><div class="hand"><div class="card" style="background-image:url(\\'/img/1.png\\')"></div></div></div>';
              document.body.appendChild(arena);
            }""")
            plan = page.evaluate("() => GeweishaRuntime.collectPreloadPlan()")
            check(plan["inMatch"] is True and len(plan["match"]) >= 2 and "/img/0.png" in plan["match"] and "/img/1.png" in plan["match"],
                  "P0 当前对局头像/卡牌优先收集", f"match={plan['match'][:4]}")
            check(len(plan["effect"]) >= 1 and any("effect_fire" in u for u in plan["effect"]),
                  "P1 技能特效按索引收集", str(plan["effect"][:3]))
            check(len(plan["bgm"]) >= 1 and any("bgm_main" in u for u in plan["bgm"]),
                  "P2 背景音乐按 audio/索引收集", str(plan["bgm"][:3]))
            page.evaluate("() => { GeweishaRuntime.runPreloadNow(); }")
            page.wait_for_timeout(900)
            pre = page.evaluate("() => window.__gwPerf.preload")
            check(pre["p0"] >= 1 and pre["p1"] >= 1 and pre["p2"] >= 1,
                  "预加载队列按 P0→P1→P2 实际发起并计数", str(pre))
            # 空闲预热（离开对局）
            page.evaluate("""() => {
              const a = document.getElementById('arena'); if (a) a.remove();
              window.lib.config.recentCharacter = ['hero_1'];
            }""")
            idle_plan = page.evaluate("() => GeweishaRuntime.collectPreloadPlan()")
            check(idle_plan["inMatch"] is False and 1 <= len(idle_plan["rest"]) <= 24,
                  "空闲预热仅按 .index.json 取 ≤24 项，不扫全目录", f"rest={len(idle_plan['rest'])}")
            check(any("hero_1" in u for u in idle_plan["rest"]), "空闲预热优先最近对局角色 hero_1", str(idle_plan["rest"][:3]))

            # --- 将池懒挂载 + 离屏释放 + 滚回视觉回归 ---
            page.evaluate("""() => {
              /* 模拟内核 polyfill.js 在运行时之后定义原型方法 */
              HTMLDivElement.prototype.setBackgroundImage = function (img) {
                this.style.backgroundImage = 'url("' + img + '")';
                return this;
              };
              const d = document.createElement('div'); d.className = 'dialog';
              const box = document.createElement('div'); box.className = 'buttons'; d.appendChild(box);
              for (let i = 0; i < 60; i++) {
                const el = document.createElement('div');
                el.className = 'button character'; el.id = 'btn' + i;
                box.appendChild(el);
                el.setBackgroundImage('/img/' + i + '.png');
              }
              document.body.appendChild(d);
            }""")
            page.wait_for_timeout(500)
            s1 = page.evaluate("""() => ({
              virt: window.__gwPerf.virtualizedNodes,
              loaded: document.querySelectorAll('[data-gw-loaded="1"]').length,
              live: window.__gwPerf.liveBackgrounds,
              maxDec: window.__gwPerf.maxConcurrentDecodes,
              dec: window.__gwPerf.decodeCount,
              decImg: window.__gwPerf.decodedImages
            })""")
            check(s1["virt"] == 60 and 0 < s1["loaded"] < 60,
                  "将池 60 个武将仅可视区挂载头像（非一次性全部解码）", str(s1))
            check(s1["live"] == s1["loaded"] and s1["maxDec"] <= s1["loaded"] and s1["loaded"] < 60,
                  "同时解码/挂载图片数受视口限制（远小于全量 60）", f"live={s1['live']} maxDec={s1['maxDec']}")
            shot_before = page.locator("#btn0").screenshot()
            c_before = pixel_of_bytes(shot_before)
            check(c_before == colors[0], "滚动前 btn0 头像像素正确（非白屏）", f"{c_before} vs {colors[0]}")
            page.evaluate("() => window.scrollTo(0, document.body.scrollHeight)")
            page.wait_for_timeout(500)
            s2 = page.evaluate("""() => ({
              loaded: document.querySelectorAll('[data-gw-loaded="1"]').length,
              live: window.__gwPerf.liveBackgrounds,
              btn0: document.getElementById('btn0').style.backgroundImage,
              btn59: document.getElementById('btn59').style.backgroundImage,
              loaded59: document.getElementById('btn59').getAttribute('data-gw-loaded'),
              dec: window.__gwPerf.decodeCount
            })""")
            check(s2["btn0"] == "none" and s2["loaded59"] == "1" and s2["loaded"] < 60,
                  "滚动离屏后释放顶部头像引用，仅底部可视区重新挂载", str(s2))
            dec_after_bottom = s2["dec"]
            page.evaluate("() => window.scrollTo(0, 0)")
            page.wait_for_timeout(60)
            shot_after = page.locator("#btn0").screenshot()
            c_after = pixel_of_bytes(shot_after)
            s3 = page.evaluate("""() => ({
              loaded: document.querySelectorAll('[data-gw-loaded="1"]').length,
              bg: getComputedStyle(document.getElementById('btn0')).backgroundImage,
              dec: window.__gwPerf.decodeCount,
              reuse: window.__gwPerf.decodeReuse,
              style: document.getElementById('btn0').style.backgroundImage
            })""")
            check(s3["loaded"] > 0 and "img/0.png" in s3["bg"] and s3["style"] != "none",
                  "滚回顶部后 btn0 头像恢复挂载", str(s3))
            check(c_after == colors[0] and c_after != (255, 255, 255),
                  "滚回后 60ms 内像素与滚动前一致，无闪白", f"{c_after} vs {colors[0]}")
            check(s3["reuse"] > 0 and s3["dec"] <= dec_after_bottom,
                  "滚回复用已解码位图，不重复解码", f"dec {dec_after_bottom}→{s3['dec']} reuse={s3['reuse']}")
            ctx.close()

            # ============ B. SW 注册失败自动降级：清单挂载仍生效 ============
            ctx2 = b.new_context()
            ctx2.add_init_script("""
              (function () {
                var fake = {
                  controller: null,
                  register: function () { return Promise.reject(new Error('simulated-register-fail')); },
                  getRegistration: function () { return Promise.resolve(null); },
                  addEventListener: function () {}, removeEventListener: function () {},
                  ready: Promise.reject(new Error('simulated-register-fail'))
                };
                try { Object.defineProperty(Navigator.prototype, 'serviceWorker', { get: function () { return fake; }, configurable: true }); }
                catch (e) { try { Object.defineProperty(navigator, 'serviceWorker', { value: fake, configurable: true }); } catch (x) {} }
              })();
            """)
            p2 = ctx2.new_page()
            p2.goto(f"{BASE}/m37_supplement_harness.html")
            p2.wait_for_function("() => window.GeweishaRuntime && window.GeweishaRuntime.state.activation", timeout=15000)
            p2.wait_for_function("() => window.GeweishaRuntime.state.sw.mode === 'fallback'", timeout=12000)
            fb = p2.evaluate("() => window.GeweishaRuntime.state.sw")
            check(fb["mode"] == "fallback" and "simulated-register-fail" in (fb["fallbackReason"] or ""),
                  "SW 注册失败自动降级并记录原因", str(fb))
            r = p2.evaluate("""async () => {
              const base = { statEntry: async () => ({type:'none'}), exists: async () => false, getFileList: async () => ({folders:[],files:[]}),
                readFile: async () => { throw new Error('bundled'); }, readFileAsText: async () => { throw new Error('bundled'); },
                createDir: async () => {}, removeFile: async () => {}, removeDir: async () => {}, writeFile: async () => {} };
              const w = GeweishaRuntime.wrapFs(base);
              await w.statEntry({ entryName: 'x' });
              const txt = await w.readFileAsText({ fileName: 'extension/alpha/extension.js' });
              return { txt: txt.data.trim(), active: window.__gwPerf.overlayActive, kernelOk: window.__gwPerf.kernelOk,
                swMode: window.__gwPerf.swMode };
            }""")
            check(r["txt"] == "// alpha kernel" and r["active"] and r["kernelOk"] and r["swMode"] == "fallback",
                  "降级后 activation.json + wrapFs 清单挂载照常生效、内核仍零改动", str(r))
            ctx2.close()

            # ============ C. 旧版 extension/ 一次性迁移：备份 + 失败重试 ============
            ctx3 = b.new_context()
            p3 = ctx3.new_page()
            p3.goto(f"{BASE}/m37_migrate_harness.html?fail=1")
            p3.wait_for_function("() => document.getElementById('gw').contentWindow.GeweishaBridge && document.getElementById('gw').contentWindow.GeweishaBridge.extMigrateStatus", timeout=10000)
            p3.wait_for_function("() => ['partial','failed','done'].includes(JSON.parse(document.getElementById('gw').contentWindow.GeweishaBridge.extMigrateStatus()).phase)", timeout=15000)
            js = p3.evaluate("() => JSON.parse(document.getElementById('gw').contentWindow.GeweishaBridge.extMigrateStatus())")
            if js["phase"] == "done":
                # 失败注入需在自动迁移前生效，见下方 query 参数注入；若未触发则直接再测试一次失败注入较难，标记失败
                pass
            check(js["phase"] == "partial" and js["done"] == 1 and js["failed"] == 1,
                  "单个扩展写失败时其余继续、失败项保留可重试", str(js))
            check(any(x.endswith("/legacyA/extension.js") for x in p3.evaluate("() => window.__fsList('geweisha_pool/extension')")),
                  "成功项已迁入私有全量库")
            check(any(x.endswith("/legacyFail/extension.js") for x in p3.evaluate("() => window.__fsList('extension')")),
                  "失败项仍留在旧目录，不丢用户文件")
            backup = p3.evaluate("() => window.__fsList('geweisha_pool/.migrate/backup')")
            check(any(x.endswith("/backup/index.json") for x in backup) and "legacyA" in (p3.evaluate("() => window.__fsText('geweisha_pool/.migrate/backup/index.json')") or ""),
                  "迁移前已备份清单快照 .migrate/backup/index.json", str(backup))
            journal = json.loads(p3.evaluate("() => window.__fsText('geweisha_pool/.migrate/journal.json')") or "{}")
            check(journal.get("exts", {}).get("legacyFail", {}).get("state") == "failed",
                  "journal 记录失败项与错误，支持续跑", str(journal.get("exts", {}).get("legacyFail")))
            p3.evaluate("() => { window.__failWriteMatch=''; window.__failRenameMatch=''; }")
            p3.evaluate("() => document.getElementById('gw').contentWindow.GeweishaBridge.extMigrateLegacy()")
            p3.wait_for_function("() => JSON.parse(document.getElementById('gw').contentWindow.GeweishaBridge.extMigrateStatus()).phase === 'done'", timeout=15000)
            js2 = p3.evaluate("() => JSON.parse(document.getElementById('gw').contentWindow.GeweishaBridge.extMigrateStatus())")
            check(js2["failed"] == 0 and any(x.endswith("/legacyFail/extension.js") for x in p3.evaluate("() => window.__fsList('geweisha_pool/extension')")),
                  "重试后续跑成功，失败项迁入私有全量库", str(js2))
            left = [f for f in p3.evaluate("() => window.__fsList('extension')")
                    if not f.split('/')[-1].startswith('.') and '/.governance.log' not in f]
            check(not left, "旧版扩展目录已清空（不要求用户重导 30G）", str(left))
            check(p3.evaluate("() => window.__fsText('geweisha_pool/extension/legacyA/extension.js')").strip() == "// legacy A",
                  "迁移后文件内容一致")

            # --- 设置页如实标注 + 玄墨 #14100E 底色 ---
            p3.evaluate("() => document.querySelector('#gw').contentDocument.querySelector('[data-go=perf]').click()")
            p3.wait_for_timeout(300)
            ui = p3.evaluate("""() => {
              const doc = document.querySelector('#gw').contentDocument;
              const txt = doc.body.innerText;
              const page = doc.querySelector('[data-page=perf]');
              const cs = el => { const c = getComputedStyle(el); return { bg: c.backgroundColor, bgImg: c.backgroundImage, color: c.color }; };
              return {
                text: txt,
                page: cs(page),
                panels: Array.from(doc.querySelectorAll('[data-page=perf] .panel')).map(cs),
                cards: Array.from(doc.querySelectorAll('[data-page=perf] .tier-card')).map(cs),
                metrics: Array.from(doc.querySelectorAll('[data-page=perf] .perf-metrics>div')).map(cs),
                sw: doc.getElementById('pfSw').textContent,
                migrate: doc.getElementById('pfMigrateStat').textContent,
                govAudio: doc.getElementById('pfGovAudio').textContent,
                deviceVerdict: doc.getElementById('pfDeviceVerdict').textContent
              };
            }""")
            check("音频不转码" in ui["govAudio"] and ".bak_governance" in ui["govAudio"],
                  "L2 设置页如实告知音频不转码与原图备份路径", ui["govAudio"][:80])
            check("待真机复核" in ui["deviceVerdict"] and "Perfetto" in ui["deviceVerdict"] and "dumpsys" in ui["deviceVerdict"],
                  "真机指标标注待真机复核，不以壳内埋点冒充真机数据")
            check("重导 30G" in ui["text"] and "备份" in ui["text"] and ("旧版目录" in ui["migrate"]),
                  "迁移说明与状态在设置页可见", f"mig={ui['migrate'][:40]}")
            check("#14100E" in "" or ui["page"]["bg"] == "rgb(20, 16, 14)",
                  "流畅化页背景为玄墨 #14100E", str(ui["page"]))
            import re
            def is_dark(c): 
                m = re.match(r"rgba?\((\d+), (\d+), (\d+)", c.get("bg", ""))
                if not m: return True
                r, g, b = map(int, m.groups())
                return (r + g + b) < 160
            check(all(is_dark(x) for x in ui["panels"] + ui["cards"] + ui["metrics"]),
                  "面板/档位卡/指标格均为深色玄墨系，无浅色漏底", str([x["bg"] for x in ui["cards"] + ui["metrics"]][:6]))
            ctx3.close()
            b.close()
    finally:
        srv.shutdown()
    print(f"\nSUMMARY: {len(PASS)} PASS / {len(FAIL)} FAIL")
    if FAIL:
        print("FAILED:", "; ".join(x[0] for x in FAIL))
        raise SystemExit(1)

if __name__ == "__main__":
    main()
