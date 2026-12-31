#!/usr/bin/env python3
"""M20C 块级增量更新索引：对合并单包按 1 MiB 计算 SHA256 块表。"""
from __future__ import annotations

import hashlib
import json
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))
import m20c_common

FULL = ROOT / "public_packs" / "dist" / "geweisha_full.zip"
BLOCK = 1 << 20
OUTS = [
    ROOT / "docs" / "m20c_block_index.json",
    ROOT / "public_packs" / "dist" / "m20c_block_index.json",
]


def main():
    t0 = time.time()
    size = FULL.stat().st_size
    hashes = []
    with open(FULL, "rb") as f:
        for block in iter(lambda: f.read(BLOCK), b""):
            hashes.append(hashlib.sha256(block).hexdigest())
    obj = {
        "schema": "M20C-block-index-v1",
        "file": "geweisha_full.zip",
        "bytes": size,
        "blockBytes": BLOCK,
        "blockCount": len(hashes),
        "mode": "逐块 SHA256；版本更新只下发变化块，禁止整包重下",
        "blocks": hashes,
    }
    for p in OUTS:
        m20c_common.write_json_atomic(p, obj)
        print(f"WROTE {p} ({p.stat().st_size:,} B, blocks={len(hashes)})", flush=True)
    print(f"elapsed={time.time() - t0:.1f}s", flush=True)


if __name__ == "__main__":
    main()
