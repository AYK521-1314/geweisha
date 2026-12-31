#!/usr/bin/env python3
"""仅重建 M20C 按需分包索引与档位统计（复用已验证的合并单包，不重合并、不重跑 testzip）。"""
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))
import m20c_common

FULL = ROOT / "public_packs" / "dist" / "geweisha_full.zip"
REPORT = ROOT / "docs" / "m20c_release_report.json"
old_report = json.loads(REPORT.read_text(encoding="utf-8"))
layout = m20c_common.compute_zip_layout(FULL)
assert layout["bytes"] == old_report["merged"]["bytes"]
assert layout["entry_count"] == old_report["verifiedZipEntries"]
plan = m20c_common.build_chunk_plan(layout, old_report["targetChunkBytes"])
plan["fullZip"] = {
    "file": "geweisha_full.zip",
    "bytes": old_report["merged"]["bytes"],
    "sha256": old_report["merged"]["sha256"],
    "entryCount": old_report["verifiedZipEntries"],
}
plan["sourceAnchors"] = {
    "body": {"bytes": 9445494357, "sha256": "d716ca53ebaa6ee7be206d481435a2793b9765d220329c0f6f06eae2f371fe2a"},
    "ext": {"bytes": 7668814455, "sha256": "c9283c16890c23a5c9c1f623beea5ee8893bd45cf538a9e40cafb23d6808ce82"},
}
m20c_common.write_json_atomic(ROOT / "docs" / "m20c_chunk_index.json", plan)
m20c_common.write_json_atomic(ROOT / "public_packs" / "dist" / "m20c_chunk_index.json", plan)
old_report["chunkCount"] = plan["chunkCount"]
old_report["standardTierBytes"] = plan["tiers"]["standard"]["bytes"]
old_report["standardTierChunks"] = len(plan["tiers"]["standard"]["chunks"])
old_report["hdTierBytes"] = plan["tiers"]["hd"]["bytes"]
old_report["hdTierChunks"] = len(plan["tiers"]["hd"]["chunks"])
m20c_common.write_json_atomic(REPORT, old_report)
print(json.dumps({k: old_report[k] for k in (
    "chunkCount", "standardTierBytes", "standardTierChunks", "hdTierBytes", "hdTierChunks"
)}, ensure_ascii=False, indent=2))
