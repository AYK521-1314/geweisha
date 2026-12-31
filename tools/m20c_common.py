#!/usr/bin/env python3
"""M20C 公共库：ZIP64 结构解析、单包合并、按需分包索引与分包还原。

纯标准库实现。所有字节区间均来自 ZIP 中央目录的实测偏移，不做推测。
"""
from __future__ import annotations

import hashlib
import io
import json
import struct
import zlib
from pathlib import Path

EOCD_SIG = b"PK\x05\x06"
ZIP64_EOCD_SIG = b"PK\x06\x06"
ZIP64_LOCATOR_SIG = b"PK\x06\x07"
CD_HEADER_SIG = b"PK\x01\x02"
MAX32 = 0xFFFFFFFF
MAX16 = 0xFFFF

CATEGORIES = (
    "UI_THEME", "PORTRAITS", "STATIC_SKINS", "SKELETON_SKINS",
    "VOICES", "FONTS", "JARS", "CODE_SPEC",
)

_AUDIO = {"mp3", "ogg", "wav", "flac", "m4a", "opus", "aac"}
_FONT = {"ttf", "otf", "woff", "woff2", "ttc"}
_IMAGE = {"png", "jpg", "jpeg", "webp", "gif", "bmp"}
_SKELETON = {"skel", "atlas"}
_CODE = {
    "cs", "js", "ts", "jsx", "tsx", "java", "py", "md", "txt", "json",
    "xml", "yaml", "yml", "tsv", "csv", "ini", "cfg", "bat", "sh",
    "gitattributes", "gitignore", "license", "html", "css", "lua",
}


def read_file_hash(path: str | Path, start: int = 0, end: int | None = None,
                   chunk_size: int = 1 << 20) -> str:
    """流式计算 [start, end) 的 SHA256。"""
    h = hashlib.sha256()
    with open(path, "rb") as f:
        f.seek(start)
        remaining = (end - start) if end is not None else None
        while True:
            n = chunk_size if remaining is None else min(chunk_size, remaining)
            if n <= 0:
                break
            block = f.read(n)
            if not block:
                raise EOFError(f"文件提前结束: {path} at {f.tell()}")
            h.update(block)
            if remaining is not None:
                remaining -= len(block)
    return h.hexdigest()


def _find_eocd(tail: bytes) -> int:
    pos = tail.rfind(EOCD_SIG)
    while pos != -1:
        if pos + 22 <= len(tail):
            comment_len = struct.unpack_from("<H", tail, pos + 20)[0]
            if pos + 22 + comment_len == len(tail):
                return pos
        pos = tail.rfind(EOCD_SIG, 0, pos)
    raise ValueError("找不到合法 EOCD")


def compute_zip_layout(path: str | Path) -> dict:
    """读取 ZIP/ZIP64 中央目录，返回每个条目的真实偏移与尺寸。"""
    path = str(path)
    size = Path(path).stat().st_size
    tail_len = min(size, 1 << 18)
    with open(path, "rb") as f:
        f.seek(size - tail_len)
        tail = f.read()
    base = size - tail_len
    eocd = _find_eocd(tail)
    _, _, _, _, total_entries, cd_size32, cd_off32, _ = struct.unpack_from(
        "<4sHHHHIIH", tail, eocd
    )
    zip64 = cd_size32 == MAX32 or cd_off32 == MAX32 or total_entries == MAX16
    locator_pos = eocd - 20
    if zip64:
        if locator_pos < 0 or tail[locator_pos:locator_pos + 4] != ZIP64_LOCATOR_SIG:
            raise ValueError("缺少 ZIP64 locator")
        zip64_eocd_off = struct.unpack_from("<Q", tail, locator_pos + 8)[0]
        zpos = zip64_eocd_off - base
        if zpos < 0 or tail[zpos:zpos + 4] != ZIP64_EOCD_SIG:
            raise ValueError("缺少 ZIP64 EOCD")
        rec_size = struct.unpack_from("<Q", tail, zpos + 4)[0]
        fields = struct.unpack_from("<HHIIQQQQ", tail, zpos + 12)
        _, _, _, _, _, total_entries, cd_size, cd_off = fields
        if rec_size != 44:
            raise ValueError(f"ZIP64 EOCD 记录长度异常: {rec_size}")
    else:
        cd_size, cd_off, total_entries = cd_size32, cd_off32, total_entries
    if cd_off + cd_size > size:
        raise ValueError("中央目录越界")
    with open(path, "rb") as f:
        f.seek(cd_off)
        cd = f.read(cd_size)
    entries = []
    pos = 0
    count = 0
    while pos < len(cd):
        if cd[pos:pos + 4] != CD_HEADER_SIG:
            raise ValueError(f"中央目录条目签名错误 @ {pos}")
        (_, ver_made, ver_need, flags, method, mod_time, mod_date, crc,
         comp32, uncomp32, name_len, extra_len, comment_len, disk_start,
         int_attr, ext_attr, off32) = struct.unpack_from("<4sHHHHHHIIIHHHHHII", cd, pos)
        name_b = cd[pos + 46:pos + 46 + name_len]
        extra_b = cd[pos + 46 + name_len:pos + 46 + name_len + extra_len]
        pos += 46 + name_len + extra_len + comment_len
        uncomp, comp, off, disk = uncomp32, comp32, off32, disk_start
        ep = 0
        while ep + 4 <= len(extra_b):
            hid, hlen = struct.unpack_from("<HH", extra_b, ep)
            ep += 4
            payload = extra_b[ep:ep + hlen]
            ep += hlen
            if hid != 0x0001:
                continue
            qp = 0
            if uncomp == MAX32:
                uncomp = struct.unpack_from("<Q", payload, qp)[0]; qp += 8
            if comp == MAX32:
                comp = struct.unpack_from("<Q", payload, qp)[0]; qp += 8
            if off == MAX32:
                off = struct.unpack_from("<Q", payload, qp)[0]; qp += 8
            if disk == MAX16:
                disk = struct.unpack_from("<I", payload, qp)[0]; qp += 4
        if disk != 0:
            raise ValueError("不支持多盘 ZIP")
        try:
            name = name_b.decode("utf-8")
        except UnicodeDecodeError:
            name = name_b.decode("gbk", errors="replace")
        entries.append({
            "index": count,
            "name": name,
            "name_bytes": name_b,
            "extra_bytes": extra_b,
            "flags": flags,
            "method": method,
            "crc32": crc,
            "compress_size": comp,
            "file_size": uncomp,
            "header_offset": off,
            "mod_time": mod_time,
            "mod_date": mod_date,
            "int_attr": int_attr,
            "ext_attr": ext_attr,
            "ver_made": ver_made,
            "ver_need": ver_need,
        })
        count += 1
    if count != total_entries:
        raise ValueError(f"条目数不符: {count} != {total_entries}")
    return {
        "file": str(path),
        "bytes": size,
        "zip64": zip64,
        "entry_count": count,
        "entries": entries,
        "central_dir_offset": cd_off,
        "central_dir_size": cd_size,
        "trailer_size": size - cd_off - cd_size,
        "local_end": cd_off,
    }


def _copy_exact(src_f, dst_f, h, start: int, end: int, buf_size: int = 1 << 20):
    src_f.seek(start)
    remaining = end - start
    while remaining > 0:
        block = src_f.read(min(buf_size, remaining))
        if not block:
            raise EOFError("源文件提前结束")
        dst_f.write(block)
        if h is not None:
            h.update(block)
        remaining -= len(block)


def _shift_cd_entry(raw: bytes, shift: int) -> bytes:
    """把单个中央目录条目的 local header 偏移加上 shift；32 位溢出时升级为 ZIP64 extra。"""
    if shift == 0:
        return raw
    name_len, extra_len, comment_len = struct.unpack_from("<HHH", raw, 28)
    head_len = 46 + name_len
    comp32 = struct.unpack_from("<I", raw, 20)[0]
    uncomp32 = struct.unpack_from("<I", raw, 24)[0]
    disk16 = struct.unpack_from("<H", raw, 34)[0]
    off32 = struct.unpack_from("<I", raw, 42)[0]
    extra = raw[head_len:head_len + extra_len]

    # 读取已有 0x0001 ZIP64 extra，同时保留其他 extra 块
    other = bytearray()
    old_z64 = None
    ep = 0
    while ep + 4 <= len(extra):
        hid, hlen = struct.unpack_from("<HH", extra, ep)
        payload = extra[ep + 4:ep + 4 + hlen]
        if hid == 0x0001:
            old_z64 = payload
        else:
            other += extra[ep:ep + 4 + hlen]
        ep += 4 + hlen
    qp = 0
    uncomp64, comp64, off64, disk64 = uncomp32, comp32, off32, disk16
    if old_z64 is not None:
        if uncomp32 == MAX32:
            uncomp64 = struct.unpack_from("<Q", old_z64, qp)[0]; qp += 8
        if comp32 == MAX32:
            comp64 = struct.unpack_from("<Q", old_z64, qp)[0]; qp += 8
        if off32 == MAX32:
            off64 = struct.unpack_from("<Q", old_z64, qp)[0]; qp += 8
        if disk16 == MAX16:
            disk64 = struct.unpack_from("<I", old_z64, qp)[0]; qp += 4

    new_off = off64 + shift
    if off32 != MAX32 and new_off <= MAX32:
        return raw[:42] + struct.pack("<I", new_off) + raw[46:]

    # ZIP64 规范字段顺序：uncomp(仅哨兵) → comp(仅哨兵) → offset(必写) → disk(仅哨兵)
    z64 = bytearray()
    if uncomp32 == MAX32:
        z64 += struct.pack("<Q", uncomp64)
    if comp32 == MAX32:
        z64 += struct.pack("<Q", comp64)
    z64 += struct.pack("<Q", new_off)
    if disk16 == MAX16:
        z64 += struct.pack("<I", disk64)
    new_extra = bytes(other) + struct.pack("<HH", 0x0001, len(z64)) + bytes(z64)
    head = bytearray(raw[:46])
    struct.pack_into("<H", head, 30, len(new_extra))
    struct.pack_into("<I", head, 42, MAX32)
    return bytes(head) + raw[46:head_len] + new_extra + raw[head_len + extra_len:]


def _iter_cd_records(path: str | Path, layout: dict):
    with open(path, "rb") as f:
        f.seek(layout["central_dir_offset"])
        cd = f.read(layout["central_dir_size"])
    pos = 0
    for e in layout["entries"]:
        name_len, extra_len, comment_len = struct.unpack_from("<HHH", cd, pos + 28)
        rec_len = 46 + name_len + extra_len + comment_len
        yield cd[pos:pos + rec_len]
        pos += rec_len
    if pos != len(cd):
        raise ValueError("中央目录解析未耗尽")


def merge_two_zips(src_a: str | Path, src_b: str | Path, out: str | Path,
                   buf_size: int = 1 << 20) -> dict:
    """把两个 ZIP 合并为一个合法 ZIP64：local 字节原封不动，重建统一中央目录。"""
    la = compute_zip_layout(src_a)
    lb = compute_zip_layout(src_b)
    shift_b = la["local_end"]
    h = hashlib.sha256()
    with open(src_a, "rb") as fa, open(src_b, "rb") as fb, open(out, "wb") as fo:
        _copy_exact(fa, fo, h, 0, la["local_end"], buf_size)
        _copy_exact(fb, fo, h, 0, lb["local_end"], buf_size)
        cd_off = shift_b + lb["local_end"]
        new_cd = bytearray()
        for rec in _iter_cd_records(src_a, la):
            new_cd += rec
        for rec in _iter_cd_records(src_b, lb):
            new_cd += _shift_cd_entry(rec, shift_b)
        fo.write(new_cd)
        h.update(new_cd)
        total = la["entry_count"] + lb["entry_count"]
        zip64_eocd_off = cd_off + len(new_cd)
        # ZIP64 EOCD (56 B) + locator (20 B) + EOCD (22 B)
        z64 = (ZIP64_EOCD_SIG + struct.pack("<QHHIIQQQQ", 44, 45, 45, 0, 0,
                                            total, total, len(new_cd), cd_off))
        loc = ZIP64_LOCATOR_SIG + struct.pack("<IQI", 0, zip64_eocd_off, 1)
        eocd = EOCD_SIG + struct.pack(
            "<HHHHIIH", 0, 0, MAX16 if total >= MAX16 else total,
            MAX16 if total >= MAX16 else total,
            MAX32 if len(new_cd) > MAX32 else len(new_cd),
            MAX32 if cd_off > MAX32 else cd_off, 0,
        )
        trailer = z64 + loc + eocd
        fo.write(trailer)
        h.update(trailer)
        out_bytes = shift_b + lb["local_end"] + len(new_cd) + len(trailer)
    return {
        "out": str(out),
        "bytes": out_bytes,
        "sha256": h.hexdigest(),
        "zip64": True,
        "entry_count": total,
        "central_dir_offset": cd_off,
        "central_dir_size": len(new_cd),
        "trailer_size": len(trailer),
        "sources": [
            {"file": str(src_a), "local_bytes": la["local_end"], "entries": la["entry_count"]},
            {"file": str(src_b), "local_bytes": lb["local_end"], "entries": lb["entry_count"]},
        ],
    }


def classify_entry(name: str, file_size: int = 0) -> str:
    """按路径与扩展名归类；只做静态归类，不改动任何条目。"""
    lower = name.lower()
    base = lower.rsplit("/", 1)[-1]
    ext = base.rsplit(".", 1)[-1] if "." in base else ""
    if ext in _AUDIO:
        return "VOICES"
    if ext in _FONT:
        return "FONTS"
    if ext == "jar":
        return "JARS"
    if ext in _SKELETON or any(k in lower for k in ("/skeleton", "/spine", "_skel", "_skeleton")):
        return "SKELETON_SKINS"
    if ext in _CODE or not ext:
        return "CODE_SPEC"
    if ext in _IMAGE:
        if any(k in lower for k in ("pifu", "huanfu", "skin", "dingyue")):
            return "STATIC_SKINS"
        if any(k in lower for k in ("/ui", "/hall", "/theme", "/menu", "/icon", "/button", "gf_ui", "gf_btn")):
            return "UI_THEME"
        return "PORTRAITS"
    return "CODE_SPEC"


def _chunk_label(entries: list[dict]) -> str:
    """按分包内高清大图字节占比判断档位：>=2 MiB 静态图占该包静态图字节 >=25% => hd。

    实测分布：>=2 MiB 静态图仅占数量 2.2%，却占静态图总字节 35.9%；
    按字节占比分档才能把少数大图分包与默认标准档有效区分。
    """
    images = [e for e in entries if classify_entry(e["name"], e["file_size"]) in ("PORTRAITS", "STATIC_SKINS", "UI_THEME")]
    if not images:
        return "standard"
    total_bytes = sum(e["file_size"] for e in images)
    big_bytes = sum(e["file_size"] for e in images if e["file_size"] >= 2 * 1024 * 1024)
    return "hd" if total_bytes > 0 and big_bytes * 4 >= total_bytes else "standard"


def build_chunk_plan(layout: dict, target_chunk_bytes: int, hash_range=None) -> dict:
    """把 ZIP 条目顺序切分为连续字节区间分包，优先在仓库边界切分。

    hash_range(start, end) -> sha256 hex：默认按 layout['file'] 流式计算。
    """
    if hash_range is None:
        hash_range = lambda s, e: read_file_hash(layout["file"], s, e)
    entries = layout["entries"]
    n = len(entries)
    ends = [entries[i + 1]["header_offset"] for i in range(n - 1)] + [layout["central_dir_offset"]]
    groups: list[list[int]] = []
    cur: list[int] = []
    cur_bytes = 0
    for i, e in enumerate(entries):
        span = ends[i] - e["header_offset"]
        repo = e["name"].split("/", 1)[0]
        prev_repo = entries[cur[0]]["name"].split("/", 1)[0] if cur else None
        if cur:
            would_exceed = cur_bytes + span > target_chunk_bytes
            boundary = repo != prev_repo
            # 仓库边界优先；同仓库超大段才在内部切分
            if would_exceed and (boundary or cur_bytes >= target_chunk_bytes * 0.5):
                groups.append(cur)
                cur, cur_bytes = [], 0
        cur.append(i)
        cur_bytes += span
    if cur:
        groups.append(cur)

    chunks = []
    by_category = {c: [] for c in CATEGORIES}
    by_repo: dict[str, list[str]] = {}
    by_role: dict[str, list[str]] = {}
    entry_to_chunk: dict[str, str] = {}
    tier_bytes = {"standard": 0, "hd": 0}
    for g_idx, g in enumerate(groups):
        cid = f"chunk-{g_idx + 1:04d}"
        start = entries[g[0]]["header_offset"]
        end = ends[g[-1]]
        size = end - start
        g_entries = [entries[i] for i in g]
        cats: dict[str, int] = {}
        for e in g_entries:
            cat = classify_entry(e["name"], e["file_size"])
            cats[cat] = cats.get(cat, 0) + 1
            by_category[cat].append(cid)
            repo = e["name"].split("/", 1)[0]
            by_repo.setdefault(repo, [])
            if cid not in by_repo[repo]:
                by_repo[repo].append(cid)
            role = "/".join(e["name"].split("/")[:2])
            by_role.setdefault(role, [])
            if cid not in by_role[role]:
                by_role[role].append(cid)
            entry_to_chunk[e["name"]] = cid
        tier = _chunk_label(g_entries)
        tier_bytes[tier] += size
        chunks.append({
            "id": cid,
            "start": start,
            "end": end,
            "bytes": size,
            "sha256": hash_range(start, end),
            "tier": tier,
            "entry_indices": [int(i) for i in g],
            "entry_count": len(g),
            "categories": cats,
            "repos": sorted({e["name"].split("/", 1)[0] for e in g_entries}),
        })
    total_remote = sum(c["bytes"] for c in chunks)
    return {
        "schema": "M20C-on-demand-chunk-index-v1",
        "zipBytes": layout["bytes"],
        "totalRemoteBytes": total_remote,
        "targetChunkBytes": target_chunk_bytes,
        "chunkCount": len(chunks),
        "chunks": chunks,
        "byCategory": by_category,
        "byRepo": by_repo,
        "byRole": by_role,
        "entryToChunk": entry_to_chunk,
        "tiers": {
            "standard": {"bytes": tier_bytes["standard"], "chunks": [c["id"] for c in chunks if c["tier"] == "standard"]},
            "hd": {"bytes": tier_bytes["hd"], "chunks": [c["id"] for c in chunks if c["tier"] == "hd"]},
        },
        "presets": {
            "default": [],
            "defaultRemoteBytes": 0,
            "standard": [c["id"] for c in chunks if c["tier"] == "standard"],
            "downloadAll": [c["id"] for c in chunks],
        },
    }


def extract_from_chunk(layout: dict, chunk: dict, raw: bytes) -> dict[str, bytes]:
    """从单个分包的原始字节按索引还原条目，并逐条校验 CRC32。"""
    base = chunk["start"]
    out = {}
    for idx in chunk["entry_indices"]:
        e = layout["entries"][idx]
        rel = e["header_offset"] - base
        if raw[rel:rel + 4] != b"PK\x03\x04":
            raise ValueError(f"分包 {chunk['id']} 条目 {e['name']} local header 缺失")
        name_len, extra_len = struct.unpack_from("<HH", raw, rel + 26)
        data_off = rel + 30 + name_len + extra_len
        comp = raw[data_off:data_off + e["compress_size"]]
        if len(comp) != e["compress_size"]:
            raise ValueError(f"分包 {chunk['id']} 条目 {e['name']} 数据截断")
        if e["method"] == 0:
            data = comp
        elif e["method"] == 8:
            data = zlib.decompress(comp, -15)
        else:
            raise ValueError(f"不支持的压缩方式: {e['method']}")
        if (zlib.crc32(data) & MAX32) != e["crc32"]:
            raise ValueError(f"CRC32 校验失败: {e['name']}")
        if len(data) != e["file_size"]:
            raise ValueError(f"条目尺寸不符: {e['name']}")
        out[e["name"]] = data
    return out


def compact_layout(layout: dict) -> dict:
    """精简布局：仅保留分包还原必需的条目元数据，供 App/CLI 随索引下载。"""
    keys = ("index", "name", "crc32", "compress_size", "file_size", "method", "header_offset")
    return {
        "schema": "M20C-compact-zip-layout-v1",
        "zipBytes": layout["bytes"],
        "entryCount": layout["entry_count"],
        "centralDirOffset": layout["central_dir_offset"],
        "centralDirSize": layout["central_dir_size"],
        "entries": [{k: e[k] for k in keys} for e in layout["entries"]],
    }


def write_json_atomic(path: str | Path, obj: dict):
    p = Path(path)
    p.parent.mkdir(parents=True, exist_ok=True)
    tmp = p.with_suffix(p.suffix + ".tmp")
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, separators=(",", ":"))
        f.write("\n")
    tmp.replace(p)
