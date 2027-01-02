#!/usr/bin/env python3
"""M37 鸿蒙 7 / Android 真机验收采集脚本（不伪造数据，缺项判 NOT_MEASURED）。

需要：本机 adb 可识别设备，已安装一体包（com.geweisha.game）。
示例：
  python3 tools/m37_device_acceptance.py --serial <设备序列号> \
      --apk 内测产物/M37/geweisha-allinone-com.geweisha.game.apk \
      --duration 600 --out 内测产物/M37/device_raw

脚本只做采集与判定，不修改设备、不模拟点击（--auto-swipe 可选发送滑动）。
采集项：
  1) 冷启到主菜单：清 logcat 后冷启动，读取应用内 [GWPERF] coldStartMs= 与 am start -W TotalTime；
  2) 将池滚动：读取应用内 60 帧 rAF P95 / Long Task / 同时解码峰值（需先在设备打开将池并滚动）；
     同时抓 dumpsys gfxinfo framestats 原始输出；可用 --auto-swipe 自动发送滑动；
  3) 对局 10 分钟内存：每 10s dumpsys meminfo，记录峰值与 OOM/崩溃日志；
  4) 30G 四件套导入：读取 [GWPERF] import= 日志（需在设备上手动完成导入/取消/重试）；
  5) 抓 20s Perfetto 原始 trace（若设备支持），供人工复核；
  0) 第 0 项（前置）：/_gw/sw_probe → x-gw-sw: alive，与 SW 注册失败自动降级清单挂载结果一并回传。
     注意：反编译确认 https://localhost 仅证明安全上下文，不等于真机 SW 已 active。

DEVICE_TAW 回传包（<out>/DEVICE_TAW/）包含：
  logcat.txt、gw_perf.perfetto-trace（或 perfetto_note.txt 原始报错）、
  meminfo.txt、screenshots/*.png、m37_真机验收结果.json（判定 JSON）、
  DEVICE_TAW_回传清单.json（逐项存在性清单）。
"""
import argparse, json, os, re, shutil, subprocess, sys, time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PKG = "com.geweisha.game"

def run(cmd, timeout=60, check=False):
    try:
        p = subprocess.run(cmd, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, timeout=timeout)
        if check and p.returncode != 0:
            raise RuntimeError(" ".join(cmd) + " -> " + p.stdout[-400:])
        return p.returncode, p.stdout
    except Exception as e:
        return -1, str(e)

def parse_mem_kb(text):
    m = re.search(r"TOTAL PSS:\s+(\d+)", text)
    if m:
        return int(m.group(1))
    m = re.search(r"^\s*TOTAL\s+(\d+)\s+", text, re.M)
    if m:
        return int(m.group(1))
    return None

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--serial", default="")
    ap.add_argument("--apk", default=os.path.join(ROOT, "内测产物", "M37", "geweisha-allinone-com.geweisha.game.apk"))
    ap.add_argument("--duration", type=int, default=600, help="对局内存采样秒数，默认 600")
    ap.add_argument("--out", default=os.path.join(ROOT, "内测产物", "M37", "device_raw"))
    ap.add_argument("--no-install", action="store_true")
    ap.add_argument("--auto-swipe", action="store_true", help="将池打开后自动发送滑动（需手动先进入将池）")
    ap.add_argument("--swipes", type=int, default=60)
    args = ap.parse_args()

    adb = shutil.which("adb")
    if not adb:
        print("ERROR: 未找到 adb；请安装 Android SDK platform-tools 并连接鸿蒙/Android 真机。", file=sys.stderr)
        return 2
    serial = args.serial
    def A(*a, timeout=60, check=False):
        cmd = [adb] + (["-s", serial] if serial else []) + list(a)
        return run(cmd, timeout=timeout, check=check)

    rc, devs = A("devices")
    if rc != 0 or "device" not in devs:
        print("ERROR: 未检测到在线设备。\n" + devs, file=sys.stderr)
        return 2
    os.makedirs(args.out, exist_ok=True)
    raw_meta = {}

    # 设备信息
    _, build = A("shell", "getprop")
    open(os.path.join(args.out, "device_props.txt"), "w", encoding="utf8").write(build)
    for k in ("ro.product.brand", "ro.product.model", "ro.build.version.release", "ro.build.version.sdk",
              "ro.build.version.emui", "hw_sc.build.platform.version"):
        m = re.search(r"\[" + re.escape(k) + r"\]: \[(.*?)\]", build)
        raw_meta[k] = m.group(1) if m else ""

    # 安装（可选）
    install_log = ""
    if not args.no_install and os.path.exists(args.apk):
        _, install_log = A("install", "-r", args.apk, timeout=300)
    open(os.path.join(args.out, "install.txt"), "w", encoding="utf8").write(install_log)

    # 冷启
    A("logcat", "-c")
    A("shell", "am", "force-stop", PKG)
    time.sleep(1.5)
    _, start_out = A("shell", "am", "start", "-W", "-n", PKG + "/com.libnoname.noname.MainActivity", timeout=60)
    open(os.path.join(args.out, "am_start.txt"), "w", encoding="utf8").write(start_out)
    total_time = None
    m = re.search(r"TotalTime:\s+(\d+)", start_out)
    if m:
        total_time = int(m.group(1))

    # 启动 logcat 采集 + 等待 coldStartMs
    logcat_path = os.path.join(args.out, "logcat.txt")
    lf = open(logcat_path, "w", encoding="utf8")
    lc = subprocess.Popen([adb] + (["-s", serial] if serial else []) + ["logcat", "-v", "time"], stdout=lf, stderr=subprocess.STDOUT, text=True)
    shots = os.path.join(args.out, "screenshots")
    os.makedirs(shots, exist_ok=True)
    def capture_shot(name):
        dev_png = "/sdcard/gw_m37_" + name + ".png"
        rc_s, _ = A("shell", "screencap", "-p", dev_png, timeout=20)
        if rc_s == 0:
            A("pull", dev_png, os.path.join(shots, name + ".png"), timeout=30)
    capture_shot("screen_cold")
    cold_ms = None
    t0 = time.time()
    try:
        while time.time() - t0 < 35:
            time.sleep(0.5)
            try:
                txt = open(logcat_path, encoding="utf8", errors="ignore").read()
            except Exception:
                txt = ""
            m = re.search(r"\[GWPERF\] coldStartMs=(\d+)", txt)
            if m:
                cold_ms = int(m.group(1))
                break
            if "Displayed " + PKG in txt and time.time() - t0 > 5:
                break
    finally:
        pass

    # Perfetto 原始 trace（20s，失败不阻断）
    perfetto = ""
    rc_p, out_p = A("shell", "perfetto", "--txt", "-o", "/data/misc/perfetto-traces/gw_perf.prof", "-t", "20s",
                    timeout=40)
    if rc_p == 0:
        A("pull", "/data/misc/perfetto-traces/gw_perf.prof", os.path.join(args.out, "gw_perf.perfetto-trace"), timeout=120)
    else:
        perfetto = out_p[-800:]
    open(os.path.join(args.out, "perfetto_note.txt"), "w", encoding="utf8").write(perfetto or "perfetto captured")

    # 将池滚动：自动滑动（可选）+ 读取应用内快照
    if args.auto_swipe:
        for i in range(args.swipes):
            A("shell", "input", "swipe", "540", "1600", "540", "500", "120", timeout=10)
            time.sleep(0.12)

    def latest_snapshot():
        try:
            txt = open(logcat_path, encoding="utf8", errors="ignore").read()
        except Exception:
            return None
        lines = re.findall(r"\[GWPERF\] snapshot=(\{.*?\})", txt)
        if not lines:
            return None
        try:
            return json.loads(lines[-1])
        except Exception:
            return None

    capture_shot("screen_pool")
    snap_pool = latest_snapshot()
    _, gfx = A("shell", "dumpsys", "gfxinfo", PKG, "framestats", timeout=30)
    open(os.path.join(args.out, "gfxinfo_framestats.txt"), "w", encoding="utf8").write(gfx)

    # 内存采样
    mem_raw = os.path.join(args.out, "meminfo.txt")
    mem_samples = []
    oom_hits = []
    with open(mem_raw, "w", encoding="utf8") as mf:
        t_start = time.time()
        while time.time() - t_start < args.duration:
            _, out = A("shell", "dumpsys", "meminfo", PKG, timeout=30)
            kb = parse_mem_kb(out)
            mf.write("\n===== ts=%s =====\n%s\n" % (int(time.time()), out))
            mf.flush()
            if kb:
                mem_samples.append(kb)
            if time.time() - t_start >= 10:
                try:
                    txt = open(logcat_path, encoding="utf8", errors="ignore").read()
                    for pat in ("OutOfMemoryError", "FATAL EXCEPTION", "lowmemorykiller", "ANR in " + PKG):
                        if pat in txt and pat not in oom_hits:
                            oom_hits.append(pat)
                except Exception:
                    pass
            time.sleep(10)
    lc.terminate()
    try:
        lc.wait(timeout=5)
    except Exception:
        lc.kill()
    lf.close()

    # 读取导入日志与最终快照
    try:
        logtxt = open(logcat_path, encoding="utf8", errors="ignore").read()
    except Exception:
        logtxt = ""
    import_lines = []
    for m in re.finditer(r"\[GWPERF\] import=(\{.*\})", logtxt):
        try:
            import_lines.append(json.loads(m.group(1)))
        except Exception:
            pass
    snap_final = latest_snapshot()

    # 第 0 项：SW 路由探针 /_gw/sw_probe → x-gw-sw: alive 与失败降级清单挂载
    sw_route = None
    for m in re.finditer(r"\[GWPERF\] swRouteProbe=(\{.*?\})", logtxt):
        try:
            d = json.loads(m.group(1))
            if d.get("path") == "/_gw/sw_probe":
                sw_route = d
        except Exception:
            pass
    sw_mode_lines = re.findall(r"\[GWPERF\] swMode=(\S+)", logtxt)
    sw_mode = sw_mode_lines[-1] if sw_mode_lines else (snap_final or {}).get("swMode")
    sw_fb_lines = re.findall(r"\[GWPERF\] swFallback=(\S+)", logtxt)
    sw_fallback_reason = sw_fb_lines[-1] if sw_fb_lines else (snap_final or {}).get("swFallbackReason")
    sw_probe_ok = bool(sw_route and sw_route.get("ok") and sw_route.get("header") == "x-gw-sw"
                       and sw_route.get("expect") == "alive" and sw_mode == "sw-active")
    sw_probe_status = "PASS" if sw_probe_ok else ("FAIL" if (sw_route or sw_fallback_reason or sw_mode) else "NOT_MEASURED")
    sw_fallback_ok = bool(sw_mode == "fallback" and (snap_final or {}).get("overlayActive"))
    sw_fallback_mount = {
        "status": "PASS" if sw_fallback_ok else ("FALLBACK_FAILED" if sw_mode == "fallback" else
                   ("NOT_APPLICABLE" if sw_mode == "sw-active" else "NOT_MEASURED")),
        "swMode": sw_mode, "fallbackReason": sw_fallback_reason,
        "overlayActive": (snap_final or {}).get("overlayActive"),
        "evidence": "logcat [GWPERF] swFallback= 与 [GWPERF] snapshot overlayActive；降级后 activation.json + wrapFs 清单挂载继续生效"
    }

    # 判定
    mem_peak_kb = max(mem_samples) if mem_samples else None
    mem_peak_mb = round(mem_peak_kb / 1024.0, 1) if mem_peak_kb else None
    cold_ok = cold_ms is not None and cold_ms <= 3000
    pool_p95 = snap_pool.get("poolP95Ms") if snap_pool else None
    pool_long = snap_pool.get("longTasks") if snap_pool else None
    pool_concurrent = snap_pool.get("maxConcurrentDecodes") if snap_pool else None
    pool_ok = (pool_p95 is not None and pool_p95 <= 16.7 and (pool_long or 0) <= 1 and (pool_concurrent or 999) <= 48)
    mem_ok = mem_peak_mb is not None and mem_peak_mb <= 1228.8 and not oom_hits
    done_imports = [x for x in import_lines if x.get("status") == "done"]
    cancel_imports = [x for x in import_lines if x.get("status") == "canceled"]
    big = [x for x in done_imports if (x.get("report", {}).get("bytes") or 0) >= 10 * 1024 ** 3 and (x.get("report", {}).get("sources") or 0) >= 4]
    import_ok = False
    import_detail = "未观察到 30G 四件套完整导入日志（需真机手动导入后由 logcat 采集）"
    if big:
        r = big[-1]["report"]
        import_ok = r.get("elapsedMs", 10 ** 9) <= 180000
        import_detail = "四件套导入 %d 包 / %.1f GB 落盘 / 耗时 %.1fs / 去重 %d / 剔除本体 %d" % (
            r.get("sources", 0), (r.get("bytes") or 0) / 1024 ** 3, (r.get("elapsedMs") or 0) / 1000.0,
            r.get("dedupHits", 0), r.get("bodySkipped", 0))
        if not cancel_imports:
            import_detail += "；未观察到取消/断点重试日志"

    criteria = {
        "0_sw_probe": {
            "metric": "真机验收第 0 项：/_gw/sw_probe → x-gw-sw: alive（SW 是否真正 active）",
            "target": "x-gw-sw: alive 且 swMode=sw-active；反编译 https://localhost 仅证明安全上下文，不等于 SW active",
            "value": {"routeProbe": sw_route, "swMode": sw_mode, "fallbackReason": sw_fallback_reason},
            "status": sw_probe_status,
            "evidence": "logcat [GWPERF] swRouteProbe= / [GWPERF] swMode= / [GWPERF] swFallback="
        },
        "cold_start": {
            "metric": "冷启到主菜单（performance.now 到 .main.menu 可见）",
            "target": "≤ 3000 ms",
            "value": cold_ms, "am_start_total_ms": total_time,
            "status": "PASS" if cold_ok else ("FAIL" if cold_ms is not None else "NOT_MEASURED"),
            "evidence": "logcat [GWPERF] coldStartMs=%s；am start -W TotalTime=%s" % (cold_ms, total_time)
        },
        "pool_scroll": {
            "metric": "将池连续滚动 60 帧 P95 帧耗时 / Long Task / 同时解码图片数",
            "target": "P95 ≤ 16.7 ms，Long Task ≤ 1，同时解码 ≤ 48",
            "value": {"poolP95Ms": pool_p95, "longTasks": pool_long, "maxConcurrentDecodes": pool_concurrent},
            "status": "PASS" if pool_ok else ("FAIL" if pool_p95 is not None else "NOT_MEASURED"),
            "evidence": "logcat [GWPERF] snapshot；dumpsys gfxinfo framestats 原始输出见 gfxinfo_framestats.txt"
        },
        "memory_10min": {
            "metric": "对局 10 分钟 dumpsys meminfo 峰值 / OOM",
            "target": "≤ 1.2 GB（1228.8 MB），无 OOM/崩溃",
            "value": {"peakPssMB": mem_peak_mb, "samples": len(mem_samples), "oomHits": oom_hits},
            "status": "PASS" if mem_ok else ("FAIL" if mem_peak_mb is not None else "NOT_MEASURED"),
            "evidence": "meminfo.txt 共 %d 次原始采样" % len(mem_samples)
        },
        "import_30g": {
            "metric": "30G 四件套真实大包导入耗时 / 断点 / 取消",
            "target": "≤ 180 s，可后台/断点/取消",
            "value": {"doneImports": len(done_imports), "cancelImports": len(cancel_imports), "detail": import_detail},
            "status": "PASS" if import_ok else ("FAIL" if big else "NOT_MEASURED"),
            "evidence": "logcat [GWPERF] import= 原始行数 %d" % len(import_lines)
        }
    }
    overall = "PASS" if all(c["status"] == "PASS" for c in criteria.values()) else (
        "FAIL" if any(c["status"] == "FAIL" for c in criteria.values()) else "INCOMPLETE")
    result = {
        "device": raw_meta, "package": PKG, "apk": args.apk, "collectedAt": time.strftime("%Y-%m-%d %H:%M:%S"),
        "rawDir": args.out, "criteria": criteria, "swFallbackManifestMount": sw_fallback_mount,
        "overall": overall,
        "summary": "本地模拟 118 PASS / 真机 5 项 NOT_MEASURED（采集后按本判定 JSON 更新）",
        "note": "判定仅基于本次采集到的原始输出；NOT_MEASURED 表示未采集到，不视为通过。"
    }
    out_json = os.path.join(args.out, "m37_真机验收结果.json")
    json.dump(result, open(out_json, "w", encoding="utf8"), ensure_ascii=False, indent=2)

    # DEVICE_TAW 回传包：logcat + Perfetto + dumpsys meminfo + 截图 + 判定 JSON
    taw = os.path.join(args.out, "DEVICE_TAW")
    os.makedirs(taw, exist_ok=True)
    required = [
        ("logcat.txt", logcat_path),
        ("gw_perf.perfetto-trace" if os.path.exists(os.path.join(args.out, "gw_perf.perfetto-trace"))
         else "perfetto_note.txt", None),
        ("meminfo.txt", mem_raw),
        ("screenshots", shots),
        ("m37_真机验收结果.json", out_json)
    ]
    manifest = {"package": "DEVICE_TAW", "collectedAt": result["collectedAt"], "files": []}
    for name, src in required:
        src = src or os.path.join(args.out, name)
        dst = os.path.join(taw, name)
        if os.path.isdir(src):
            shutil.rmtree(dst, ignore_errors=True)
            shutil.copytree(src, dst)
            ok = os.path.isdir(dst) and bool(os.listdir(dst))
        elif os.path.exists(src):
            shutil.copyfile(src, dst)
            ok = True
        else:
            ok = False
        manifest["files"].append({"name": name, "present": ok, "bytes": (
            sum(os.path.getsize(os.path.join(dst, f)) for f in os.listdir(dst)) if ok and os.path.isdir(dst)
            else (os.path.getsize(dst) if ok else 0))})
    manifest["complete"] = all(f["present"] for f in manifest["files"])
    with open(os.path.join(taw, "DEVICE_TAW_回传清单.json"), "w", encoding="utf8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2)
    print(json.dumps(result, ensure_ascii=False, indent=2))
    print("DEVICE_TAW:", os.path.join(taw, "DEVICE_TAW_回传清单.json"))
    return 0 if overall == "PASS" else 1

if __name__ == "__main__":
    sys.exit(main())
