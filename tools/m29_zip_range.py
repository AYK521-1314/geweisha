#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M29：只读 HTTP Range ZIP 中央目录解析（支持 ZIP64），不下载整包、不落盘素材。

用于云电脑后台对上游 Release ZIP 做内容统计。仅读取：
  1) 文件尾 EOCD / ZIP64 EOCD locator / ZIP64 EOCD（几十 KB）
  2) 中央目录区（通常几百 KB ~ 几 MB）
  3) 少量小文本条目（extension.js / README 等，可选且设字节上限）
"""

from __future__ import annotations

import struct
import urllib.request
import zlib
from dataclasses import dataclass
from typing import Iterable

EOCD_SIG = b"PK\x05\x06"
CDH_SIG = b"PK\x01\x02"
LFH_SIG = b"PK\x03\x04"
Z64_EOCD_SIG = b"PK\x06\x06"
Z64_LOC_SIG = b"PK\x06\x07"
UA = "geweisha-m29-market-scanner/1.0 (read-only Range analysis)"


@dataclass
class CdEntry:
    name: str
    uncomp: int
    comp: int
    method: int
    local_offset: int
    flags: int = 0

    @property
    def is_dir(self) -> bool:
        return self.name.endswith("/")


class RangeReader:
    """HTTP Range 读取器：只按显式 bytes=start-end 区间请求，失败不回退整包下载。"""

    def __init__(self, url: str, timeout: int = 45, retries: int = 3):
        self.url = url
        self.timeout = timeout
        self.retries = retries
        self.size = 0
        self.fetches = 0
        self.bytes_read = 0
        self._cache: dict[tuple[int, int], bytes] = {}

    def _request(self, start: int, end: int) -> tuple[bytes, int, bool]:
        """返回 (data, total_size, partial)。非 206 视为不支持 Range，抛错。"""
        last = None
        for attempt in range(self.retries):
            try:
                req = urllib.request.Request(
                    self.url,
                    headers={"Range": f"bytes={start}-{end}", "User-Agent": UA},
                )
                with urllib.request.urlopen(req, timeout=self.timeout) as resp:
                    cr = resp.headers.get("Content-Range", "")
                    data = resp.read()
                    if resp.status == 206:
                        total = int(cr.rsplit("/", 1)[1]) if "/" in cr and cr.rsplit("/", 1)[1].isdigit() else 0
                        return data, total, True
                    # 有些代理把单段 Range 返回 200 全量：仅当包本身足够小时接受，否则拒绝对大包整包拉取
                    total = int(resp.headers.get("Content-Length") or len(data))
                    if end - start + 1 >= total:
                        return data, total, False
                    raise RuntimeError(f"远端不支持 Range（HTTP {resp.status}，包体 {total} B），拒绝整包下载")
            except Exception as e:  # noqa: BLE001
                last = e
                if attempt + 1 >= self.retries:
                    break
        raise RuntimeError(f"Range 请求失败 {start}-{end}: {last}")

    def fetch(self, start: int, end: int) -> bytes:
        if start > end:
            return b""
        if self.size and end >= self.size:
            end = self.size - 1
        if start > end:
            return b""
        key = (start, end)
        if key in self._cache:
            return self._cache[key]
        data, total, _ = self._request(start, end)
        if total and not self.size:
            self.size = total
        self.fetches += 1
        self.bytes_read += len(data)
        if len(data) != end - start + 1:
            raise RuntimeError(f"Range 长度不符：期望 {end - start + 1}，实得 {len(data)}")
        if len(self._cache) < 64:
            self._cache[key] = data
        return data

    def tail(self, n: int) -> tuple[bytes, int]:
        """先尝试按总大小拉尾部 n 字节；若尚不知总大小，先拉 0-0 拿 Content-Range。"""
        if not self.size:
            _, total, _ = self._request(0, 0)
            self.size = total
        take = min(n, self.size)
        return self.fetch(self.size - take, self.size - 1), self.size


def _u16(b: bytes, p: int) -> int:
    return struct.unpack_from("<H", b, p)[0]


def _u32(b: bytes, p: int) -> int:
    return struct.unpack_from("<I", b, p)[0]


def _u64(b: bytes, p: int) -> int:
    return struct.unpack_from("<Q", b, p)[0]


def parse_central_dir(reader: RangeReader, max_cd_bytes: int = 48 * 1024 * 1024) -> tuple[list[CdEntry], dict]:
    """用尾部 Range + 中央目录 Range 解析完整条目表，返回 (entries, meta)。"""
    tail, size = reader.tail(66 * 1024)
    eocd = tail.rfind(EOCD_SIG)
    if eocd < 0:
        raise RuntimeError("未找到 ZIP EOCD（可能不是 ZIP 或 Range 区间错误）")
    total_entries = _u16(tail, eocd + 10)
    cd_size = _u32(tail, eocd + 12)
    cd_offset = _u32(tail, eocd + 16)
    zip64 = False

    loc = tail.rfind(Z64_LOC_SIG)
    if loc >= 0 and loc + 20 <= len(tail):
        z64_off = _u64(tail, loc + 8)
        z64 = reader.fetch(z64_off, z64_off + 55)
        if _u32(z64, 0) == 0x06064B50:
            zip64 = True
            total_entries = _u64(z64, 32)
            cd_size = _u64(z64, 40)
            cd_offset = _u64(z64, 48)

    if cd_size > max_cd_bytes:
        raise RuntimeError(f"中央目录 {cd_size} B 超过安全上限 {max_cd_bytes} B")
    cd = reader.fetch(cd_offset, cd_offset + cd_size - 1) if cd_size else b""

    entries: list[CdEntry] = []
    p = 0
    while p + 46 <= len(cd) and len(entries) < total_entries:
        if _u32(cd, p) != 0x02014B50:
            break
        method = _u16(cd, p + 10)
        flags = _u16(cd, p + 8)
        comp = _u32(cd, p + 20)
        uncomp = _u32(cd, p + 24)
        name_len = _u16(cd, p + 28)
        extra_len = _u16(cd, p + 30)
        comment_len = _u16(cd, p + 32)
        local_off = _u32(cd, p + 42)
        name_raw = cd[p + 46: p + 46 + name_len]
        if flags & 0x800:
            name = name_raw.decode("utf-8", "replace")
        else:
            try:
                name = name_raw.decode("utf-8")
            except UnicodeDecodeError:
                name = name_raw.decode("gb18030", "replace")
        extra = cd[p + 46 + name_len: p + 46 + name_len + extra_len]
        ep = 0
        while ep + 4 <= len(extra):
            hid, hsz = _u16(extra, ep), _u16(extra, ep + 2)
            ep += 4
            if hid == 0x0001:
                q = ep
                if uncomp == 0xFFFFFFFF and q + 8 <= ep + hsz:
                    uncomp = _u64(extra, q)
                    q += 8
                if comp == 0xFFFFFFFF and q + 8 <= ep + hsz:
                    comp = _u64(extra, q)
                    q += 8
                if local_off == 0xFFFFFFFF and q + 8 <= ep + hsz:
                    local_off = _u64(extra, q)
                    q += 8
                break
            ep += hsz
        entries.append(CdEntry(name, uncomp, comp, method, local_off, flags))
        p += 46 + name_len + extra_len + comment_len

    meta = {
        "zip64": zip64,
        "declared_entries": total_entries,
        "cd_size": cd_size,
        "cd_offset": cd_offset,
        "archive_size": size,
    }
    return entries, meta


def read_entry(reader: RangeReader, entry: CdEntry, max_uncomp: int = 512 * 1024) -> bytes | None:
    """按 Range 只读单个小条目内容（STORE / DEFLATE），超过上限返回 None。"""
    if entry.is_dir or entry.uncomp > max_uncomp or entry.comp > max_uncomp:
        return None
    lfh = reader.fetch(entry.local_offset, entry.local_offset + 29)
    if _u32(lfh, 0) != 0x04034B50:
        return None
    data_off = entry.local_offset + 30 + _u16(lfh, 26) + _u16(lfh, 28)
    raw = reader.fetch(data_off, data_off + entry.comp - 1) if entry.comp else b""
    if entry.method == 0:
        out = raw
    elif entry.method == 8:
        try:
            out = zlib.decompress(raw, -15)
        except zlib.error:
            return None
    else:
        return None
    return out[:max_uncomp]


def decode_bytes(raw: bytes, flags: int = 0) -> str:
    if flags & 0x800:
        return raw.decode("utf-8", "replace")
    try:
        return raw.decode("utf-8")
    except UnicodeDecodeError:
        return raw.decode("gb18030", "replace")
