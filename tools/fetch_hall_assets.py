#!/usr/bin/env python3
# 用法：python3 tools/fetch_hall_assets.py --help（参数与默认值详见脚本 argparse/顶部常量；资源下载须带 Referer 并校验 CRC32）
"""M0-4: 按 default.res.json 中 fqyzHall 首屏资源组按需拉取 atlas/png/sk 并逐个校验 CRC32/大小。"""
import hashlib
import json
import os
import urllib.request
import zlib
from concurrent.futures import ThreadPoolExecutor

ROOT = "/workspace"
M0_DIR = os.path.join(ROOT, "work/m0")
CDN_BASE = "https://web.sanguosha.com/10/pc/"
REFERER = "https://web.sanguosha.com/10/pc/"
LOCAL_ROOT = os.path.join(ROOT, "assets/web")

version = json.load(open(os.path.join(M0_DIR, "version.json"), encoding="utf-8"))
cfg = json.load(open(os.path.join(M0_DIR, "default.res.json"), encoding="utf-8"))

group = next(g for g in cfg["groups"] if g["name"] == "fqyzHall")
gkeys = [k.strip() for k in group["keys"].split(",") if k.strip()]
rmap = {r["name"]: r for r in cfg["resources"]}

# 构造下载任务：6 个组内资源 + atlas/sk 的配套 .png（若 version.json 中存在）
tasks = []
seen_full = set()


def add_task(name, rel_url, role, ver_key_override=None):
    full_rel = "res/" + rel_url  # version.json 键
    ver_key = ver_key_override or full_rel
    vh = version.get(ver_key)
    local_rel = "assets/web/" + rel_url[len("assets/"):] if rel_url.startswith("assets/") else "assets/web/" + rel_url
    if full_rel in seen_full and role != "group_key":
        return
    seen_full.add(full_rel)
    tasks.append({
        "name": name, "rel_url": rel_url, "full_rel": full_rel, "ver_key": ver_key,
        "expected_crc_hex": vh, "expected_crc": int(vh, 16) if vh else None,
        "role": role, "local_rel": local_rel, "local_abs": os.path.join(ROOT, local_rel),
        "cdn_url": CDN_BASE + "res/" + rel_url + (("?v=" + vh) if vh else ""),
    })


for k in gkeys:
    r = rmap[k]
    add_task(k, r["url"], "group_key")


def fetch(t):
    last_err = None
    for url in (t["cdn_url"], CDN_BASE + "res/" + t["rel_url"]):
        try:
            req = urllib.request.Request(url, headers={"Referer": REFERER})
            with urllib.request.urlopen(req, timeout=60) as resp:
                body = resp.read()
                status = resp.getcode()
                clen = resp.headers.get("Content-Length")
            crc = zlib.crc32(body) & 0xFFFFFFFF
            t["http_status"] = status
            t["size_bytes"] = len(body)
            t["content_length_header"] = int(clen) if clen else None
            t["size_ok"] = (status == 200 and len(body) > 0 and (t["content_length_header"] in (None, len(body))))
            t["crc32_hex"] = "%08x" % crc
            t["crc32_int"] = crc
            t["hash_ok"] = (t["expected_crc"] is not None and crc == t["expected_crc"])
            t["md5"] = hashlib.md5(body).hexdigest()
            t["sha256"] = hashlib.sha256(body).hexdigest()
            t["verified"] = bool(t["size_ok"] and t["hash_ok"])
            t["downloaded_from"] = url
            t["error"] = ""
            os.makedirs(os.path.dirname(t["local_abs"]), exist_ok=True)
            with open(t["local_abs"], "wb") as f:
                f.write(body)
            return t
        except Exception as e:
            last_err = "%s:%s" % (type(e).__name__, e)
    t["verified"] = False
    t["error"] = last_err or "unknown"
    return t


# 先下载组内资源，拿到 atlas meta.image 后再确定精确配套 png
results = list(ThreadPoolExecutor(max_workers=8).map(fetch, tasks))
all_tasks = list(results)
for t in results:
    if t["rel_url"].endswith(".atlas") and t.get("size_ok"):
        aj = json.load(open(t["local_abs"], encoding="utf-8"))
        img_name = (aj.get("meta") or {}).get("image") or (os.path.basename(t["rel_url"])[:-6] + ".png")
        img_rel = os.path.join(os.path.dirname(t["rel_url"]), img_name).replace("\\", "/")
        add_task(t["name"] + "__image", img_rel, "atlas_companion_png")
    elif t["rel_url"].endswith(".sk") and t.get("size_ok"):
        png_rel = t["rel_url"][:-3] + ".png"
        if "res/" + png_rel in version:
            add_task(t["name"] + "__png", png_rel, "sk_companion_png")

done_keys = {x["rel_url"] for x in all_tasks}
new_tasks = [t for t in tasks if t["rel_url"] not in done_keys]
all_tasks += list(ThreadPoolExecutor(max_workers=8).map(fetch, new_tasks))

# 构建图集帧索引：皮肤名（去 .png） -> 图集/贴图/帧矩形
atlas_frames = {}
for t in all_tasks:
    if t["rel_url"].endswith(".atlas") and t.get("size_ok"):
        aj = json.load(open(t["local_abs"], encoding="utf-8"))
        companion = next(x for x in all_tasks if x["role"] == "atlas_companion_png" and
                         os.path.dirname(x["rel_url"]) == os.path.dirname(t["rel_url"]) and
                         x["name"] == t["name"] + "__image")
        for fk, fv in aj.get("frames", {}).items():
            sname = fk[:-4] if fk.endswith(".png") else fk
            atlas_frames[sname] = {
                "frame_key": fk,
                "atlas_cdn_url": t["cdn_url"],
                "atlas_local_rel": t["local_rel"],
                "image_cdn_url": companion["cdn_url"],
                "image_local_rel": companion["local_rel"],
                "frame": fv["frame"],
                "sourceSize": fv.get("sourceSize"),
            }

ok_n = sum(1 for t in all_tasks if t.get("verified"))
report = {
    "group_name": group["name"],
    "group_keys": gkeys,
    "total_files": len(all_tasks),
    "verified_files": ok_n,
    "verify_rate": ok_n / len(all_tasks) if all_tasks else 0.0,
    "all_pass": ok_n == len(all_tasks),
    "items": all_tasks,
}
with open(os.path.join(M0_DIR, "assets_fetch_report.json"), "w", encoding="utf-8") as f:
    json.dump(report, f, ensure_ascii=False, indent=2)
with open(os.path.join(M0_DIR, "atlas_frames.json"), "w", encoding="utf-8") as f:
    json.dump(atlas_frames, f, ensure_ascii=False, indent=2)

print("ASSETS: total=%d verified=%d rate=%.2f%%" % (len(all_tasks), ok_n, 100.0 * ok_n / len(all_tasks)))
for t in all_tasks:
    print("  [%s] %-38s %10d B crc32=%s expected=%s" % ("OK" if t.get("verified") else "FAIL",
          t["name"], t.get("size_bytes", 0), t.get("crc32_hex"), t.get("expected_crc_hex")))
