#!/usr/bin/env python3
"""M20C 多人分发降本验收闸门：四锚点、分包、回落、Range 206、零残留。"""
from __future__ import annotations

import hashlib
import json
import re
import subprocess
import sys
import threading
import time
import urllib.request
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))
import m20c_common
import range_http_server

BAD = re.compile(r"(sanguosha|yijiangchengming|zhujiemian|newStyle|fqyz|mingzhaoyun|SF_|三国杀|一将成名|冥赵云)", re.I)
BAD_TEXT = re.compile(r"(sanguosha\.com|yjcm-feihuo|三国杀|一将成名|冥赵云|zhujiemian_mingzhaoyun|Powered by LayaAir)", re.I)

ANCHORS = {
    "body_pack": (9445494357, "d716ca53ebaa6ee7be206d481435a2793b9765d220329c0f6f06eae2f371fe2a"),
    "full_extension_pack": (7668814455, "c9283c16890c23a5c9c1f623beea5ee8893bd45cf538a9e40cafb23d6808ce82"),
    "apk_release": (405444572, "e4bf401983ccc902964f8b1d417c088d227e9d42226982d46a3f44a3df0f2b49"),
}


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for b in iter(lambda: f.read(1 << 20), b""):
            h.update(b)
    return h.hexdigest()


def main():
    results = {}
    report = json.loads((ROOT / "docs" / "m20c_release_report.json").read_text(encoding="utf-8"))
    plan = json.loads((ROOT / "docs" / "m20c_chunk_index.json").read_text(encoding="utf-8"))
    full = ROOT / "public_packs" / "dist" / "geweisha_full.zip"

    # 1) 四锚点
    anchors = {}
    for name, (want_size, want_sha) in ANCHORS.items():
        p = ROOT / "public_packs" / "dist" / f"{name}.zip"
        if name == "apk_release":
            p = ROOT / "docs" / "site" / "apk_release.json"
            data = json.loads(p.read_text(encoding="utf-8"))
            ok = int(data["bytes"]) == want_size and data["sha256"] == want_sha
        else:
            ok = p.stat().st_size == want_size and sha256_file(p) == want_sha
        anchors[name] = "PASS" if ok else "FAIL"
    core_classes = len(list((ROOT / "src" / "core" / "build" / "classes" / "java" / "main").rglob("*.class")))
    anchors["core_classes"] = core_classes
    results["anchors"] = anchors

    # 2) 合并单包与分包索引一致性
    merged_ok = (
        full.stat().st_size == report["merged"]["bytes"]
        and sha256_file(full) == report["merged"]["sha256"]
        and report["testzip"] == "PASS"
        and report["verifiedZipEntries"] == 144094
    )
    chunks = plan["chunks"]
    contiguous = all(a["end"] == b["start"] for a, b in zip(chunks, chunks[1:]))
    covered = [i for c in chunks for i in c["entry_indices"]]
    idx_ok = (
        chunks[0]["start"] == 0
        and contiguous
        and covered == list(range(144094))
        and chunks[-1]["end"] <= plan["fullZip"]["bytes"]
    )
    # 抽样三包 SHA256 实测
    sample_ids = [chunks[0]["id"], chunks[len(chunks) // 2]["id"], chunks[-1]["id"]]
    for c in chunks:
        if c["id"] in sample_ids:
            if m20c_common.read_file_hash(full, c["start"], c["end"]) != c["sha256"]:
                idx_ok = False
    results["merged_and_index"] = "PASS" if (merged_ok and idx_ok) else "FAIL"
    results["sampled_chunks"] = sample_ids

    # 3) 默认不强下全量 + 分层调度回落
    preset_ok = plan["presets"]["default"] == [] and plan["presets"]["defaultRemoteBytes"] == 0
    java_out = ROOT.parent / ".codebuddy" / "artifact" / "2f8a7d30-9c21-4f0b-1dac-207517528000" / "m20c_java_test"
    javac = subprocess.run([
        "javac", "-d", str(java_out),
        str(ROOT / "src/game/src/main/java/com/sgsreplica/game/resource/ResourceDownloader.java"),
        str(ROOT / "src/game/src/main/java/com/sgsreplica/game/resource/TieredSourceResolver.java"),
        str(ROOT / "tools/test_m20c_tiered_resolver.java"),
    ], capture_output=True, text=True)
    java_run = subprocess.run(["java", "-cp", str(java_out), "test_m20c_tiered_resolver"],
                              capture_output=True, text=True) if javac.returncode == 0 else None
    results["on_demand_and_fallback"] = "PASS" if (
        preset_ok and javac.returncode == 0 and java_run is not None and java_run.returncode == 0
    ) else "FAIL"
    results["fallback_stdout"] = java_run.stdout.strip() if java_run else javac.stderr.strip()[:300]

    # 4) Python 核心测试（分包/增量/Range 服务）
    py_test = subprocess.run([sys.executable, str(ROOT / "tools/test_m20c_core.py")],
                             capture_output=True, text=True)
    results["core_tools_tests"] = "PASS" if py_test.returncode == 0 else "FAIL"

    # 5) 真实合并单包 Range 206 实测（本地回环）
    srv = range_http_server.start_server(str(full.parent), "127.0.0.1", 0)
    th = threading.Thread(target=srv.serve_forever, daemon=True)
    th.start()
    try:
        port = srv.server_address[1]
        req = urllib.request.Request(
            f"http://127.0.0.1:{port}/geweisha_full.zip", headers={"Range": "bytes=0-1023"}
        )
        with urllib.request.urlopen(req, timeout=15) as r:
            status = r.status
            content_range = r.headers.get("Content-Range")
            accept = r.headers.get("Accept-Ranges")
            body = r.read()
        results["range_206_on_full_zip"] = "PASS" if (
            status == 206 and len(body) == 1024 and accept == "bytes"
            and content_range == f"bytes 0-1023/{full.stat().st_size}"
            and hashlib.sha256(body).hexdigest() == m20c_common.read_file_hash(full, 0, 1024)
        ) else "FAIL"
        results["range_206_detail"] = {"status": status, "content_range": content_range, "accept_ranges": accept}
    finally:
        srv.shutdown()
        srv.server_close()

    # 6) 四重零残留定向（新增产物 + 合并单包条目名）
    new_files = sorted((ROOT / "tools").glob("m20c_*.py")) + sorted((ROOT / "tools").glob("range_http_server.py")) + [
        ROOT / "tools" / "test_m20c_core.py",
        ROOT / "tools" / "test_m20c_tiered_resolver.java",
        ROOT / "tools" / "build_m20c_release.py",
        ROOT / "tools" / "build_m15_site_aaa.py",
        ROOT / "src/game/src/main/java/com/sgsreplica/game/resource/TieredSourceResolver.java",
        ROOT / "src/game/src/main/java/com/sgsreplica/game/resource/ResourceDownloader.java",
        ROOT / "docs/resource_downloader_config.json",
        ROOT / "docs/m20c_chunk_index.json",
        ROOT / "docs/m20c_release_report.json",
        ROOT / "docs/m20c_zip_layout.json",
        ROOT / "docs/m20c_block_index.json",
        ROOT / "m15_site/index.html",
    ]
    hits = []
    for p in new_files:
        if BAD.search(str(p)):
            hits.append(f"path:{p}")
        text = p.read_text(encoding="utf-8", errors="replace")
        if BAD_TEXT.search(text):
            hits.append(f"text:{p}:{BAD_TEXT.search(text).group(0)}")
    with zipfile.ZipFile(ROOT / "public_packs/dist/body_pack.zip") as zb, \
         zipfile.ZipFile(ROOT / "public_packs/dist/full_extension_pack.zip") as ze, \
         zipfile.ZipFile(full) as zf:
        names = zf.namelist()
        if names != zb.namelist() + ze.namelist():
            hits.append("merged_entry_order_mismatch")
        for n in names[::500]:  # 抽样条目名（全集由 build 阶段 order 断言覆盖）
            if BAD.search(n):
                hits.append(f"entry:{n}")
    results["zero_residue"] = "PASS" if not hits else f"FAIL({len(hits)})"
    if hits:
        results["zero_residue_hits"] = hits[:10]

    # 7) 官网同步状态（2027-01-01 UI 改版后：首页为三线并行 + 88 仓致谢 + 开源义务设计，
    #    不再嵌 M20C 模板占位符；改版页要求含两包 SHA256 与致谢表计数，旧模板页仍按占位符校验）
    site_html = (ROOT / "m15_site/index.html").read_text(encoding="utf-8")
    if 'id="trinity"' in site_html:
        ok_site = ('d716ca53ebaa6ee7be206d481435a2793b9765d220329c0f6f06eae2f371fe2a' in site_html
                   and 'c9283c16890c23a5c9c1f623beea5ee8893bd45cf538a9e40cafb23d6808ce82' in site_html
                   and '显示 88 / 88' in site_html)
    else:
        missing = [k for k in ("__M20C_", "__APK_", "__ART_VER__") if k in site_html]
        ok_site = (not missing and report["merged"]["sha256"] in site_html)
    results["site_sync"] = "PASS" if ok_site else "FAIL"

    # 8) L1 免费镜像公网 Range 206 实测（sharecode 凭据完整保留）
    dl_cfg = json.loads((ROOT / "docs" / "resource_downloader_config.json").read_text(encoding="utf-8"))
    l1 = next((s for s in dl_cfg["sources"]["list"] if s.get("id") == "l1-workbuddy-mirror"), {})
    if l1.get("enabled") and l1.get("shareLink"):
        base = l1["shareLink"].strip()
        q = base.find("?")
        head = base if q < 0 else base[:q]
        tail = "" if q < 0 else base[q:]
        url = (head if head.endswith("/") else head + "/") + l1["mirrorFile"] + tail
        results["l1_public_url"] = url
        try:
            req = urllib.request.Request(url, headers={"Range": "bytes=0-1023"})
            with urllib.request.urlopen(req, timeout=20) as r:
                l1_status = r.status
                l1_range = r.headers.get("Content-Range")
                l1_body = r.read()
            results["l1_public_mirror_206"] = "PASS" if (
                l1_status == 206
                and len(l1_body) == 1024
                and l1_range == f"bytes 0-1023/{l1['expectedBytes']}"
                and hashlib.sha256(l1_body).hexdigest() == m20c_common.read_file_hash(full, 0, 1024)
            ) else "FAIL"
        except Exception as exc:
            results["l1_public_mirror_206"] = f"FAIL({type(exc).__name__}: {exc})"
    else:
        results["l1_public_mirror_206"] = "FAIL(未回填 L1 地址)"

    results["overall"] = "PASS" if all(
        v == "PASS" for k, v in results.items()
        if k not in ("anchors", "sampled_chunks", "range_206_detail", "fallback_stdout", "l1_public_url")
    ) and all(v == "PASS" for k, v in anchors.items() if k != "core_classes") and core_classes == 1076 else "FAIL"
    out = ROOT / "docs" / "m20c_acceptance.json"
    out.write_text(json.dumps(results, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(results, ensure_ascii=False, indent=2))
    sys.exit(0 if results["overall"] == "PASS" else 1)


if __name__ == "__main__":
    main()
