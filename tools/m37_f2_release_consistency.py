#!/usr/bin/env python3
"""M37-F2 口径一致性核对：APK 实际字节数 / release.json / 镜像首页 / 官网首页 / 线上直链。"""
import hashlib, json, os, re, urllib.request

ROOT = "/workspace"
APK = os.path.join(ROOT, "内测产物", "M37", "geweisha-allinone-com.geweisha.game.apk")
MIRROR = os.path.join(ROOT, "public_packs", "dist", "mirror_l1")
REL = os.path.join(MIRROR, "release.json")
IDX = os.path.join(MIRROR, "index.html")
SITE = os.path.join(ROOT, "m15_site", "index.html")
ENTER = os.path.join(ROOT, "m15_site", "enter-v3.html")
REP = os.path.join(ROOT, "内测产物", "M37", "m37_补充验收报告.json")
LIVE = "https://af87faa5b813cc9b7.app.workbuddy.host/"
LIVE_APK = LIVE + "geweisha-allinone-com.geweisha.game.apk?sharecode=ZHPO33QJMH"

PASS, FAIL = [], []
def chk(ok, name, detail=""):
    (PASS if ok else FAIL).append((name, detail))
    print(("PASS  " if ok else "FAIL  ") + name + ((" | " + detail) if detail else ""))

def sha256(p):
    h = hashlib.sha256()
    with open(p, "rb") as f:
        for c in iter(lambda: f.read(8 * 1024 * 1024), b""): h.update(c)
    return h.hexdigest()

def main():
    size = os.path.getsize(APK)
    digest = sha256(APK)
    rel = json.load(open(REL, encoding="utf8"))
    chk(rel["bytes"] == size, "release.json bytes == APK 实际字节数", f"{rel['bytes']} vs {size}")
    chk(rel["sha256"] == digest, "release.json sha256 == APK 实际 SHA256", digest)
    idx = open(IDX, encoding="utf8").read()
    chk(digest in idx and f"{size:,} B" in idx, "镜像首页 SHA256 与字节数与 APK 一致", f"{size:,} B")
    chk(digest in idx, "镜像首页无旧 SHA256 残留", "旧 39b8d1b8… 残留" if "39b8d1b8" in idx else "")
    for p in (SITE, ENTER):
        s = open(p, encoding="utf8").read()
        chk("内测产物" in s and "待真机复核" in s, os.path.basename(p) + " 标注「内测产物 · 待真机复核」")
        chk("本地模拟 118 PASS / 真机 5 项 NOT_MEASURED" in s, os.path.basename(p) + " 使用诚实验收汇总口径")
    chk(f"{size:,} B" in open(SITE, encoding="utf8").read()
        and f"{size:,} B" in open(ENTER, encoding="utf8").read(),
        "官网首页与入口页字节数与 APK 一致", f"{size:,} B")
    rep = json.load(open(REP, encoding="utf8"))
    chk(rep["size"] == size and rep["sha256"] == digest, "补充验收报告字节数/SHA256 与 APK 一致")
    chk("本地模拟 118 PASS / 真机 5 项 NOT_MEASURED" in rep["acceptanceStatus"], "补充验收报告不写成整体 118 PASS 已通过")
    for f in ("geweisha-allinone-com.geweisha.game.apk", "geweisha-allinone-v1.11.7.apk"):
        p = os.path.join(MIRROR, f)
        chk(os.path.exists(p) and os.path.getsize(p) == size, "镜像两处 APK 名均为同一新包：" + f)
    # 线上直链与首页核对
    try:
        req = urllib.request.Request(LIVE_APK, method="HEAD")
        with urllib.request.urlopen(req, timeout=15) as r:
            cl = int(r.headers.get("Content-Length", "-1"))
        chk(cl == size, "线上镜像 APK Content-Length == 实际字节数", f"online={cl} local={size}")
        with urllib.request.urlopen(LIVE + "?sharecode=ZHPO33QJMH", timeout=15) as r:
            live_html = r.read().decode("utf8", "ignore")
        chk(digest in live_html and f"{size:,} B" in live_html
            and "本地模拟 118 PASS / 真机 5 项 NOT_MEASURED" in live_html,
            "线上镜像首页已同步新 SHA256/字节数/验收口径")
        with urllib.request.urlopen(LIVE + "release.json?sharecode=ZHPO33QJMH", timeout=15) as r:
            live_rel = json.loads(r.read().decode("utf8"))
        chk(live_rel.get("bytes") == size and live_rel.get("sha256") == digest, "线上 release.json 与 APK 一致")
    except Exception as e:
        chk(False, "线上核对（网络不可达或发布未完成）", str(e)[:160])

    print(f"\nSUMMARY: {len(PASS)} PASS / {len(FAIL)} FAIL")
    if FAIL: raise SystemExit(1)

if __name__ == "__main__":
    main()
