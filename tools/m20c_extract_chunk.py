#!/usr/bin/env python3
"""M20C 分包按需拉取与还原：仅下载命中分包的连续字节区间，逐条校验 CRC32 后落盘。

示例：
  python3 tools/m20c_extract_chunk.py --index docs/m20c_chunk_index.json \
      --chunk chunk-0001 --base-url http://127.0.0.1:3000/geweisha_full.zip --out /tmp/out
  python3 tools/m20c_extract_chunk.py --index docs/m20c_chunk_index.json \
      --category VOICES --zip public_packs/dist/geweisha_full.zip --out /tmp/out
"""
from __future__ import annotations

import argparse
import hashlib
import json
import sys
import urllib.request
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))
import m20c_common

BUF = 1 << 20


def fetch_range(url: str, start: int, end: int) -> bytes:
    req = urllib.request.Request(url, headers={"Range": f"bytes={start}-{end}"})
    with urllib.request.urlopen(req, timeout=60) as r:
        if r.status != 206:
            raise RuntimeError(f"源不支持 Range 206: {url} -> {r.status}")
        data = r.read()
    if len(data) != end - start + 1:
        raise RuntimeError(f"Range 返回长度不符: {len(data)} != {end - start + 1}")
    return data


def read_local_range(path: Path, start: int, end: int) -> bytes:
    with open(path, "rb") as f:
        f.seek(start)
        return f.read(end - start + 1)


def main():
    ap = argparse.ArgumentParser(description="M20C 按需分包下载与 CRC32 校验还原")
    ap.add_argument("--index", required=True, help="m20c_chunk_index.json 路径")
    ap.add_argument("--chunk", help="分包 ID，如 chunk-0001")
    ap.add_argument("--category", help="按需类别，如 VOICES / PORTRAITS / STATIC_SKINS / SKELETON_SKINS / UI_THEME")
    ap.add_argument("--tier", choices=["standard", "hd"], help="按档位选择分包")
    ap.add_argument("--zip", help="本地合并单包路径（本地验收模式）")
    ap.add_argument("--base-url", help="合并单包 URL（HTTP Range 模式，须返回 206）")
    ap.add_argument("--out", required=True, help="还原输出目录")
    args = ap.parse_args()
    if not args.zip and not args.base_url:
        raise SystemExit("必须提供 --zip 或 --base-url 之一")

    plan = json.loads(Path(args.index).read_text(encoding="utf-8"))
    chunks = {c["id"]: c for c in plan["chunks"]}
    selected = []
    if args.chunk:
        if args.chunk not in chunks:
            raise SystemExit(f"未知分包: {args.chunk}")
        selected = [chunks[args.chunk]]
    elif args.category:
        ids = plan["byCategory"].get(args.category, [])
        if not ids:
            raise SystemExit(f"类别无分包: {args.category}")
        selected = [chunks[i] for i in ids]
    elif args.tier:
        ids = plan["tiers"][args.tier]["chunks"]
        selected = [chunks[i] for i in ids]
    else:
        raise SystemExit("请指定 --chunk / --category / --tier 之一")

    # 读取条目元数据：本地模式用中央目录；HTTP 模式从索引镜像的 layout 小文件读取
    layout_path = Path(args.index).parent / "m20c_zip_layout.json"
    if args.zip and not layout_path.exists():
        layout = m20c_common.compute_zip_layout(args.zip)
    else:
        if not layout_path.exists():
            raise SystemExit(f"HTTP 模式需要伴随布局文件: {layout_path}")
        layout = json.loads(layout_path.read_text(encoding="utf-8"))

    out_root = Path(args.out).resolve()
    out_root.mkdir(parents=True, exist_ok=True)
    total_files = 0
    total_bytes = 0
    for c in selected:
        start, end = c["start"], c["end"] - 1
        raw = read_local_range(Path(args.zip), start, end) if args.zip else fetch_range(args.base_url, start, end)
        if hashlib.sha256(raw).hexdigest() != c["sha256"]:
            raise RuntimeError(f"分包 SHA256 不匹配: {c['id']}")
        files = m20c_common.extract_from_chunk(layout, c, raw)
        for name, data in files.items():
            dest = (out_root / name).resolve()
            if out_root not in dest.parents and dest != out_root:
                raise RuntimeError(f"非法条目路径: {name}")
            dest.parent.mkdir(parents=True, exist_ok=True)
            dest.write_bytes(data)
            total_files += 1
            total_bytes += len(data)
        print(f"OK {c['id']}: {len(raw):,} B -> {len(files)} files", flush=True)
    print(f"DONE: {len(selected)} chunks, {total_files} files, {total_bytes:,} content bytes, CRC32 PASS")


if __name__ == "__main__":
    main()
