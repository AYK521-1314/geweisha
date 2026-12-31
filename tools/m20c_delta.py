#!/usr/bin/env python3
"""M20C 块级增量更新：按固定块 SHA256 生成/应用差异块，禁止整包重下。"""
from __future__ import annotations

import hashlib
import json
from pathlib import Path

BLOCK_BYTES = 1 << 20  # 1 MiB 块


def block_hashes(data: bytes, block_bytes: int = BLOCK_BYTES) -> list[str]:
    return [hashlib.sha256(data[i:i + block_bytes]).hexdigest()
            for i in range(0, len(data), block_bytes)]


def make_delta(old: bytes, new: bytes, block_bytes: int = BLOCK_BYTES) -> dict:
    """生成块级差异清单：仅记录内容变化的块（含新增尾部块）。"""
    old_hashes = block_hashes(old, block_bytes)
    new_hashes = block_hashes(new, block_bytes)
    changed = []
    for idx, nh in enumerate(new_hashes):
        if idx >= len(old_hashes) or old_hashes[idx] != nh:
            start = idx * block_bytes
            piece = new[start:start + block_bytes]
            changed.append({
                "index": idx,
                "offset": start,
                "bytes": len(piece),
                "sha256": hashlib.sha256(piece).hexdigest(),
                # 单块以内再做字节级定位，小改动只传极小片段
                "edits": _byte_edits(old[start:start + len(piece)], piece),
            })
    delta_bytes = sum(len(bytes.fromhex(e["data"])) for b in changed for e in b["edits"])
    return {
        "schema": "M20C-block-delta-v1",
        "blockBytes": block_bytes,
        "oldBytes": len(old),
        "newBytes": len(new),
        "oldSha256": hashlib.sha256(old).hexdigest(),
        "newSha256": hashlib.sha256(new).hexdigest(),
        "changedBlocks": changed,
        "deltaBytes": delta_bytes,
        "fullBytes": len(new),
        "savedRatio": 1.0 - (delta_bytes / len(new) if new else 0.0),
    }


def _byte_edits(a: bytes, b: bytes) -> list[dict]:
    """块内公共前后缀裁剪，只传中间变化片段。"""
    n = min(len(a), len(b))
    head = 0
    while head < n and a[head] == b[head]:
        head += 1
    tail = 0
    while tail < n - head and a[len(a) - 1 - tail] == b[len(b) - 1 - tail]:
        tail += 1
    piece = b[head:len(b) - tail if tail else len(b)]
    return [{"start": head, "replaceBytes": len(a) - head - (tail if tail else 0), "data": piece.hex()}]


def apply_delta(old: bytes, patch: dict, verify: bool = True) -> bytes:
    """应用差异块重建新版本，并校验每个块与整包 SHA256。"""
    block_bytes = patch.get("blockBytes", BLOCK_BYTES)
    if verify and hashlib.sha256(old).hexdigest() != patch.get("oldSha256"):
        raise ValueError("旧版本 SHA256 不匹配，拒绝应用差异块")
    out = bytearray(old)
    for b in patch["changedBlocks"]:
        idx = b["index"]
        want_len = b["bytes"]
        edits = b["edits"]
        if len(edits) != 1:
            raise ValueError(f"块 {idx} 差异编辑格式不支持")
        e = edits[0]
        buf = bytes.fromhex(e["data"])
        if len(buf) == 0 and e["replaceBytes"] == 0:
            continue
        start = idx * block_bytes
        s = start + e["start"]
        end = s + e["replaceBytes"]
        out[s:end] = buf
        rebuilt_block = bytes(out[start:start + want_len])
        if len(rebuilt_block) != want_len:
            raise ValueError(f"块 {idx} 重建长度不符: {len(rebuilt_block)} != {want_len}")
        if verify and hashlib.sha256(rebuilt_block).hexdigest() != b["sha256"]:
            raise ValueError(f"块 {idx} 差异 SHA256 不匹配")
    result = bytes(out)
    if verify:
        import hashlib as _h
        if _h.sha256(result).hexdigest() != patch["newSha256"]:
            raise ValueError("重建结果 SHA256 不匹配")
    return result


def write_delta(path: str | Path, patch: dict):
    Path(path).parent.mkdir(parents=True, exist_ok=True)
    Path(path).write_text(json.dumps(patch, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
