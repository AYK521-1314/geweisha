#!/usr/bin/env python3
"""导出合并单包的精简中央目录布局（只读 ~19 MB 中央目录，不读 17 GB 数据）。"""
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))
import m20c_common

FULL = ROOT / "public_packs" / "dist" / "geweisha_full.zip"
OUTS = [
    ROOT / "docs" / "m20c_zip_layout.json",
    ROOT / "public_packs" / "dist" / "m20c_zip_layout.json",
]

layout = m20c_common.compute_zip_layout(FULL)
compact = m20c_common.compact_layout(layout)
for p in OUTS:
    m20c_common.write_json_atomic(p, compact)
    print(f"WROTE {p} ({p.stat().st_size:,} B, entries={compact['entryCount']})")
