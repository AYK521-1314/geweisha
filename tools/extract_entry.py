#!/usr/bin/env python3
# 用法：python3 tools/extract_entry.py --help（参数与默认值详见脚本 argparse/顶部常量；资源下载须带 Referer 并校验 CRC32）
"""Extract individual ZIP entries from a remote APK via HTTP Range requests ONLY.

For each requested entry:
  1. Read EOCD + Central Directory via Range (206 verified) to get authoritative
     CRC32, csize, usize, compression method and local header offset (lho).
  2. Range-read the 30-byte Local File Header + filename + extra field to compute
     exact data_start = lho + 30 + local_fn_len + local_extra_len.
  3. Range-read ONLY [data_start, data_start + csize - 1] (strict HTTP 206 check,
     refuses HTTP 200 full-body responses).
  4. Decompress (method 0=store, 8=raw deflate), verify CRC32 and usize against
     Central Directory (and local header CRC when data descriptor flag is unset).
  5. Write decompressed entry bytes to <out>/<basename> (or preserve relative path
     with --preserve-path).

Usage:
  python3 tools/extract_entry.py --name AndroidManifest.xml --name classes.dex \
      --out work/a2/
  python3 tools/extract_entry.py --name 'lib/armeabi-v7a/libykbasic*.so' \
      --out work/e0/libs/
"""
import argparse
import fnmatch
import hashlib
import json
import os
import struct
import sys
import urllib.request
import zlib

EOCD_SIG = b"PK\x05\x06"
CD_SIG = b"PK\x01\x02"
LFH_SIG = b"PK\x03\x04"

DEFAULT_STORE_URL = "https://app.mi.com/download/1404639?id=com.yoka.sgstenth.mi"


class RangeClient:
    def __init__(self, url: str, timeout: float = 120.0):
        self.url = url
        self.timeout = timeout
        self.total_size = None
        self.bytes_fetched = 0
        self.request_log = []

    def read(self, start: int, length: int) -> bytes:
        if length <= 0:
            return b""
        end = start + length - 1
        req = urllib.request.Request(
            self.url,
            headers={"Range": f"bytes={start}-{end}", "Accept-Encoding": "identity"},
        )
        resp = urllib.request.urlopen(req, timeout=self.timeout)
        if resp.status != 206:
            resp.close()
            raise RuntimeError(
                f"Refusing non-206 response (HTTP {resp.status}) for Range "
                f"bytes={start}-{end}; aborting to avoid downloading full APK."
            )
        cr = resp.headers.get("Content-Range", "")
        if not cr.lower().startswith(f"bytes {start}-"):
            resp.close()
            raise RuntimeError(f"Unexpected Content-Range {cr!r} for start {start}")
        if self.total_size is None and "/" in cr:
            tail = cr.rsplit("/", 1)[1]
            if tail.isdigit():
                self.total_size = int(tail)
        data = resp.read(length)
        resp.close()
        if len(data) != length:
            raise RuntimeError(f"Short Range read: wanted {length}, got {len(data)}")
        self.bytes_fetched += len(data)
        self.request_log.append({"start": start, "end": end, "bytes": len(data)})
        return data


def resolve_final_url(store_url: str) -> str:
    req = urllib.request.Request(store_url, method="HEAD")
    with urllib.request.urlopen(req, timeout=30) as resp:
        return resp.geturl()


def load_cd_map(rc: RangeClient):
    # Fetch last 64 KiB to find EOCD (APK CD is ~1.6MB, EOCD sits at very end)
    # First probe size with 1 byte suffix
    req = urllib.request.Request(rc.url, headers={"Range": "bytes=-65536"})
    with urllib.request.urlopen(req, timeout=60) as resp:
        if resp.status != 206:
            raise RuntimeError(f"Suffix range returned HTTP {resp.status}, expected 206")
        tail = resp.read(65536)
        cr = resp.headers.get("Content-Range", "")
        total_size = int(cr.rsplit("/", 1)[1])
    rc.total_size = total_size
    tail_start = total_size - len(tail)
    rc.bytes_fetched += len(tail)
    rc.request_log.append({"start": tail_start, "end": total_size - 1, "bytes": len(tail)})

    pos = tail.rfind(EOCD_SIG)
    if pos < 0:
        raise RuntimeError("EOCD not found")
    # EOCD layout: sig(4) disk(2) cd_disk(2) entries_disk(2) entries_total(2) cd_size(4) cd_offset(4)
    entries_total = struct.unpack_from("<H", tail, pos + 10)[0]
    cd_size, cd_offset = struct.unpack_from("<II", tail, pos + 12)
    if cd_offset >= tail_start and cd_offset + cd_size <= total_size:
        cd_buf = tail[cd_offset - tail_start: cd_offset - tail_start + cd_size]
    else:
        cd_buf = rc.read(cd_offset, cd_size)

    cd_map = {}
    p = 0
    while p + 46 <= len(cd_buf) and cd_buf[p:p + 4] == CD_SIG:
        (sig, ver_made, ver_need, flags, comp, mtime, mdate, crc, csize, usize,
         fn_len, extra_len, comment_len, disk_start, int_attr, ext_attr, lho) = struct.unpack_from("<4s6H3I5H2I", cd_buf, p)
        ns = p + 46
        name = cd_buf[ns:ns + fn_len].decode("utf-8")
        cd_map[name] = {
            "name": name, "crc": crc, "csize": csize, "usize": usize,
            "comp": comp, "flags": flags, "lho": lho,
        }
        p = ns + fn_len + extra_len + comment_len
    if len(cd_map) != entries_total:
        raise RuntimeError(f"CD count mismatch: {len(cd_map)} vs {entries_total}")
    return cd_map


def cross_check_tsv(cd_map, tsv_path):
    if not os.path.exists(tsv_path):
        return False, "TSV not found"
    mismatches = 0
    checked = 0
    with open(tsv_path, encoding="utf-8") as f:
        for line in f:
            off, csize, usize, comp, name = line.rstrip("\n").split("\t", 4)
            e = cd_map.get(name)
            if not e:
                mismatches += 1
                continue
            checked += 1
            if (int(off), int(csize), int(usize), int(comp)) != (e["lho"], e["csize"], e["usize"], e["comp"]):
                mismatches += 1
    return mismatches == 0 and checked == len(cd_map), f"checked={checked} mismatches={mismatches}"


def extract_one(rc: RangeClient, meta: dict, out_dir: str, preserve_path: bool = False):
    lho = meta["lho"]
    # Read local file header fixed 30 bytes
    lfh = rc.read(lho, 30)
    (sig, ver, flags, comp_l, mt, md, crc_l, cs_l, us_l, fn_len, extra_len) = struct.unpack(
        "<4s5H3I2H", lfh
    )
    if sig != LFH_SIG:
        raise RuntimeError(f"Bad LFH sig at {lho} for {meta['name']}: {sig!r}")
    lname_extra = rc.read(lho + 30, fn_len + extra_len)
    lname = lname_extra[:fn_len].decode("utf-8")
    if lname != meta["name"]:
        raise RuntimeError(f"LFH name {lname!r} != CD name {meta['name']!r}")
    data_start = lho + 30 + fn_len + extra_len
    csize, usize = meta["csize"], meta["usize"]
    raw = rc.read(data_start, csize)

    if meta["comp"] == 0:
        data = raw
    elif meta["comp"] == 8:
        d = zlib.decompressobj(-15)
        data = d.decompress(raw) + d.flush()
    else:
        raise RuntimeError(f"Unsupported compression method {meta['comp']} for {meta['name']}")

    crc_calc = zlib.crc32(data) & 0xFFFFFFFF
    crc_ok = (crc_calc == meta["crc"])
    usize_ok = (len(data) == usize)
    lfh_crc_ok = True if (flags & 0x08) else (crc_l == crc_calc)

    if not (crc_ok and usize_ok and lfh_crc_ok):
        raise RuntimeError(
            f"Verification failed for {meta['name']}: crc_calc={crc_calc:#x} cd_crc={meta['crc']:#x} "
            f"usize_calc={len(data)} expected={usize} lfh_crc_ok={lfh_crc_ok}"
        )

    if preserve_path:
        dst = os.path.join(out_dir, meta["name"])
    else:
        dst = os.path.join(out_dir, os.path.basename(meta["name"]))
    os.makedirs(os.path.dirname(os.path.abspath(dst)), exist_ok=True)
    with open(dst, "wb") as f:
        f.write(data)

    return {
        "name": meta["name"],
        "out_path": dst,
        "data_start": data_start,
        "lfh_extra_len": extra_len,
        "range_fetched_bytes": csize,
        "csize": csize,
        "usize": usize,
        "comp": meta["comp"],
        "crc32": f"{crc_calc:08x}",
        "crc_ok": crc_ok,
        "usize_ok": usize_ok,
        "sha256": hashlib.sha256(data).hexdigest(),
    }


def main():
    ap = argparse.ArgumentParser(description="Range-only single APK entry extractor with CRC32/usize check.")
    ap.add_argument("--url", default=DEFAULT_STORE_URL, help="APK download URL (redirects followed via HEAD)")
    ap.add_argument("--direct-url", default=None, help="Direct CDN URL (skip redirect resolution)")
    ap.add_argument("--tsv", default="data/entries.tsv", help="A1 entries.tsv for cross-check")
    ap.add_argument("--name", action="append", required=True, help="Exact entry name or glob pattern (repeatable)")
    ap.add_argument("--out", default="work/a2", help="Output directory")
    ap.add_argument("--preserve-path", action="store_true", help="Keep full relative entry path under --out")
    ap.add_argument("--manifest-json", default=None, help="Optional JSON manifest output path")
    args = ap.parse_args()

    final_url = args.direct_url or resolve_final_url(args.url)
    print(f"[info] final URL host: {final_url.split('/')[2]}", file=sys.stderr)
    rc = RangeClient(final_url)
    cd_map = load_cd_map(rc)
    tsv_ok, tsv_msg = cross_check_tsv(cd_map, args.tsv)
    print(f"[info] TSV cross-check: ok={tsv_ok} ({tsv_msg}); CD entries={len(cd_map)}", file=sys.stderr)

    targets = []
    for pat in args.name:
        if any(ch in pat for ch in "*?["):
            matched = sorted(n for n in cd_map if fnmatch.fnmatchcase(n, pat))
            if not matched:
                raise SystemExit(f"No entry matched pattern: {pat}")
            for m in matched:
                if m not in targets:
                    targets.append(m)
        else:
            if pat not in cd_map:
                raise SystemExit(f"Entry not in Central Directory: {pat}")
            if pat not in targets:
                targets.append(pat)

    results = []
    for name in targets:
        info = extract_one(rc, cd_map[name], args.out, args.preserve_path)
        results.append(info)
        print(f"[ok] {name} -> {info['out_path']} | fetched={info['range_fetched_bytes']:,}B "
              f"usize={info['usize']:,}B crc32={info['crc32']} OK sha256={info['sha256'][:16]}...")

    summary = {
        "source_url": final_url,
        "tsv_cross_check_ok": tsv_ok,
        "total_network_bytes_incl_cd": rc.bytes_fetched,
        "entry_payload_bytes_fetched": sum(r["range_fetched_bytes"] for r in results),
        "apk_total_bytes": rc.total_size,
        "entries": results,
    }
    if args.manifest_json:
        os.makedirs(os.path.dirname(os.path.abspath(args.manifest_json)), exist_ok=True)
        with open(args.manifest_json, "w", encoding="utf-8") as f:
            json.dump(summary, f, ensure_ascii=False, indent=2)
    print(f"[ok] Done: {len(results)} files. Total network bytes (incl. CD)={rc.bytes_fetched:,} B "
          f"({rc.bytes_fetched / rc.total_size * 100:.3f}% of APK)")


if __name__ == "__main__":
    main()
