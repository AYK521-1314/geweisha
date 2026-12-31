#!/usr/bin/env python3
"""M20C 实测值同步：下载清单、下载器配置、官网、精简布局，不改动既有四锚点。"""
from __future__ import annotations

import json
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))
import m20c_common

report = json.loads((ROOT / "docs" / "m20c_release_report.json").read_text(encoding="utf-8"))
plan = json.loads((ROOT / "docs" / "m20c_chunk_index.json").read_text(encoding="utf-8"))
merged = report["merged"]

# 1) docs/site/download_manifest.json（保留 body/ext 原字段不动）
dm_path = ROOT / "docs" / "site" / "download_manifest.json"
dm = json.loads(dm_path.read_text(encoding="utf-8"))
dm["m20cMerged"] = {
    "file": "/workspace/public_packs/dist/geweisha_full.zip",
    "zip_bytes": merged["bytes"],
    "sha256": merged["sha256"],
    "entries": report["verifiedZipEntries"],
    "chunkCount": report["chunkCount"],
    "targetChunkBytes": report["targetChunkBytes"],
    "standardTierBytes": report["standardTierBytes"],
    "hdTierBytes": report["hdTierBytes"],
    "defaultPresetRemoteBytes": report["defaultPresetRemoteBytes"],
    "note": "M20C 合并单包 ZIP64（body+ext 原字节 + 统一中央目录）；原 body/ext 锚点原样保留作溯源",
}
m20c_common.write_json_atomic(dm_path, dm)
m20c_common.write_json_atomic(ROOT / "m15_site" / "manifest.json", dm)

# 2) docs/resource_downloader_config.json
cfg_path = ROOT / "docs" / "resource_downloader_config.json"
cfg = json.loads(cfg_path.read_text(encoding="utf-8"))
cfg["mergedFullZip"] = {
    "file": "geweisha_full.zip",
    "bytes": merged["bytes"],
    "sha256": merged["sha256"],
    "entryCount": report["verifiedZipEntries"],
    "chunkCount": report["chunkCount"],
    "standardTierBytes": report["standardTierBytes"],
    "hdTierBytes": report["hdTierBytes"],
    "verifiedCrc32": report["testzip"] == "PASS",
}
cfg["sources"]["list"][0]["expectedSha256"] = merged["sha256"]
cfg["sources"]["list"][0]["expectedBytes"] = merged["bytes"]
m20c_common.write_json_atomic(cfg_path, cfg)

# 3) 精简布局 + 官网重生成
for script in ("export_m20c_layout.py", "build_m15_site_aaa.py"):
    r = subprocess.run([sys.executable, str(ROOT / "tools" / script)], capture_output=True, text=True)
    print(script, "rc=", r.returncode, r.stdout.strip(), r.stderr.strip()[:300], flush=True)
    if r.returncode != 0:
        raise SystemExit(r.returncode)

print("SYNC OK: merged", merged["bytes"], "B, sha256", merged["sha256"])
