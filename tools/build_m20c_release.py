#!/usr/bin/env python3
"""M20C 正式产物生成：合并单一 ZIP64、实测 SHA256、按需分包索引。

输入：public_packs/dist/body_pack.zip + full_extension_pack.zip（四锚点均不改）
输出：public_packs/dist/geweisha_full.zip、docs/m20c_chunk_index.json、
      public_packs/dist/m20c_chunk_index.json、docs/m20c_release_report.json
"""
from __future__ import annotations

import hashlib
import json
import sys
import time
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))
import m20c_common

BODY = ROOT / "public_packs" / "dist" / "body_pack.zip"
EXT = ROOT / "public_packs" / "dist" / "full_extension_pack.zip"
FULL = ROOT / "public_packs" / "dist" / "geweisha_full.zip"
INDEX_DOC = ROOT / "docs" / "m20c_chunk_index.json"
INDEX_MIRROR = ROOT / "public_packs" / "dist" / "m20c_chunk_index.json"
REPORT = ROOT / "docs" / "m20c_release_report.json"
TARGET_CHUNK = 200 * 1024 * 1024  # 200 MiB，单次几十~几百 MB


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            h.update(block)
    return h.hexdigest()


def main():
    t0 = time.time()
    print("[1/5] 合并两个 ZIP 为单一 ZIP64 ...", flush=True)
    report = m20c_common.merge_two_zips(BODY, EXT, FULL)
    print(f"      合并完成: {report['bytes']:,} B, entries={report['entry_count']}, "
          f"sha256={report['sha256']}", flush=True)

    print("[2/5] 读取合并包中央目录 ...", flush=True)
    layout = m20c_common.compute_zip_layout(FULL)
    assert layout["entry_count"] == report["entry_count"]
    assert layout["bytes"] == report["bytes"]

    print("[3/5] 抽样校验合并包条目 CRC32 与内容 ...", flush=True)
    sample_indices = sorted({
        0, 1, 2, layout["entry_count"] // 4, layout["entry_count"] // 2,
        3 * layout["entry_count"] // 4, layout["entry_count"] - 2,
        layout["entry_count"] - 1,
    })
    with zipfile.ZipFile(BODY) as zb, zipfile.ZipFile(EXT) as ze, zipfile.ZipFile(FULL) as zf:
        body_names = zb.namelist()
        ext_names = ze.namelist()
        assert zf.namelist() == body_names + ext_names, "合并包条目顺序不一致"
        for idx in sample_indices:
            name = zf.namelist()[idx]
            src = zb if idx < len(body_names) else ze
            assert zf.read(name) == src.read(name), f"抽样内容不一致: {name}"
        bad = zf.testzip()
        assert bad is None, f"CRC32 校验失败: {bad}"

    print("[4/5] 生成按需分包索引与逐包 SHA256 ...", flush=True)
    plan = m20c_common.build_chunk_plan(layout, TARGET_CHUNK)
    plan["fullZip"] = {
        "file": "geweisha_full.zip",
        "bytes": report["bytes"],
        "sha256": report["sha256"],
        "entryCount": report["entry_count"],
    }
    plan["sourceAnchors"] = {
        "body": {"bytes": BODY.stat().st_size, "sha256": "d716ca53ebaa6ee7be206d481435a2793b9765d220329c0f6f06eae2f371fe2a"},
        "ext": {"bytes": EXT.stat().st_size, "sha256": "c9283c16890c23a5c9c1f623beea5ee8893bd45cf538a9e40cafb23d6808ce82"},
    }
    m20c_common.write_json_atomic(INDEX_DOC, plan)
    m20c_common.write_json_atomic(INDEX_MIRROR, plan)

    print("[5/5] 写出实测报告 ...", flush=True)
    tier = plan["tiers"]
    out = {
        "schema": "M20C-release-report-v1",
        "elapsedSeconds": round(time.time() - t0, 2),
        "merged": report,
        "verifiedZipEntries": layout["entry_count"],
        "verifiedSampleCount": len(sample_indices),
        "testzip": "PASS",
        "chunkCount": plan["chunkCount"],
        "targetChunkBytes": TARGET_CHUNK,
        "totalRemoteBytes": plan["totalRemoteBytes"],
        "standardTierBytes": tier["standard"]["bytes"],
        "standardTierChunks": len(tier["standard"]["chunks"]),
        "hdTierBytes": tier["hd"]["bytes"],
        "hdTierChunks": len(tier["hd"]["chunks"]),
        "defaultPresetRemoteBytes": plan["presets"]["defaultRemoteBytes"],
        "categoryChunkCounts": {k: len(v) for k, v in plan["byCategory"].items()},
        "repoCount": len(plan["byRepo"]),
        "roleCount": len(plan["byRole"]),
    }
    m20c_common.write_json_atomic(REPORT, out)
    print(json.dumps(out, ensure_ascii=False, indent=2), flush=True)


if __name__ == "__main__":
    main()
