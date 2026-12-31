#!/usr/bin/env python3
# 用法：python3 tools/apk_cd.py --help（参数与默认值详见脚本 argparse/顶部常量；资源下载须带 Referer 并校验 CRC32）
"""Read only the ZIP End-of-Central-Directory and Central Directory of a remote APK
via HTTP Range requests (never downloads or extracts the full APK).

Output TSV columns (no header row, tab-separated):
    off  csize  usize  comp  name
  off   = relative offset of local file header (from Central Directory)
  csize = compressed size (bytes)
  usize = uncompressed size (bytes)
  comp  = ZIP compression method id (0=stored, 8=deflate, ...)
  name  = entry name
"""
import argparse
import collections
import json
import struct
import sys
import urllib.parse
import urllib.request

EOCD_SIG = b"PK\x05\x06"
EOCD64_LOCATOR_SIG = b"PK\x06\x07"
EOCD64_SIG = b"PK\x06\x06"
CD_SIG = b"PK\x01\x02"


class RemoteRangeReader:
    def __init__(self, url: str, timeout: float = 60.0):
        self.url = url
        self.timeout = timeout
        self.size = None
        self.bytes_fetched = 0
        self.requests = []

    def _open(self, start: int, end: int):
        """Fetch inclusive byte range [start, end]. Refuse non-206 responses."""
        req = urllib.request.Request(
            self.url,
            headers={"Range": f"bytes={start}-{end}", "Accept-Encoding": "identity"},
        )
        resp = urllib.request.urlopen(req, timeout=self.timeout)
        status = resp.status
        if status != 206:
            resp.close()
            raise RuntimeError(
                f"Server returned HTTP {status} instead of 206 for Range "
                f"bytes={start}-{end}; aborting to avoid full download."
            )
        cr = resp.headers.get("Content-Range", "")
        if not cr.lower().startswith(f"bytes {start}-"):
            resp.close()
            raise RuntimeError(f"Unexpected Content-Range: {cr!r}")
        if self.size is None and "/" in cr:
            total = cr.rsplit("/", 1)[1]
            if total.isdigit():
                self.size = int(total)
        return resp

    def read_range(self, start: int, length: int) -> bytes:
        if length < 0 or start < 0:
            raise ValueError(f"Invalid range start={start} length={length}")
        if self.size is not None:
            length = min(length, self.size - start)
        end = start + length - 1
        with self._open(start, end) as resp:
            data = resp.read(length + 1)
        if len(data) > length:
            data = data[:length]
        if len(data) != length:
            raise RuntimeError(f"Short read at {start}: got {len(data)}, expected {length}")
        self.bytes_fetched += len(data)
        self.requests.append({"start": start, "end": end, "bytes": len(data)})
        return data

    def tail(self, n: int = 131072):
        # Probe total size via a 1-byte suffix range first so we know file size.
        with self._open(0, 0) as resp:
            # Some servers return Content-Range on 0-0; read 1 byte only.
            resp.read(1)
        if self.size is None:
            raise RuntimeError("Could not determine remote file size from Content-Range")
        n = min(n, self.size)
        self.bytes_fetched += 1
        self.requests.append({"start": 0, "end": 0, "bytes": 1})
        return self.size, self.read_range(self.size - n, n)


def resolve_redirects(url: str, timeout: float = 30.0) -> str:
    """Follow redirects (app store short link -> CDN signed URL) without downloading body."""
    req = urllib.request.Request(url, method="HEAD")
    opener = urllib.request.build_opener()
    with opener.open(req, timeout=timeout) as resp:
        return resp.geturl()


def find_eocd(tail: bytes, total_size: int):
    pos = tail.rfind(EOCD_SIG)
    if pos < 0 or pos + 22 > len(tail):
        raise RuntimeError("EOCD (PK\\x05\\x06) not found in fetched tail")
    (sig, disk_no, cd_disk, entries_disk, entries_total,
     cd_size, cd_offset, comment_len) = struct.unpack_from("<4s4H2IH", tail, pos)
    if pos + 22 + comment_len > len(tail):
        raise RuntimeError("Truncated EOCD comment")
    info = {
        "eocd_pos_in_tail": pos,
        "disk_no": disk_no,
        "cd_disk": cd_disk,
        "entries_disk": entries_disk,
        "entries_total": entries_total,
        "cd_size": cd_size,
        "cd_offset": cd_offset,
        "comment_len": comment_len,
        "zip64": False,
    }
    # ZIP64 check
    if (entries_total == 0xFFFF or cd_offset == 0xFFFFFFFF or cd_size == 0xFFFFFFFF):
        loc_pos = tail.rfind(EOCD64_LOCATOR_SIG, 0, pos)
        if loc_pos < 0:
            raise RuntimeError("ZIP64 locator missing")
        _, z64_disk, z64_off, _ = struct.unpack_from("<4sIQI", tail, loc_pos)
        z64 = reader_read_eocd64_cache(z64_off)
        info.update({
            "zip64": True,
            "entries_total": z64["entries_total"],
            "cd_size": z64["cd_size"],
            "cd_offset": z64["cd_offset"],
        })
    return info


_eocd64_reader = None
def reader_read_eocd64_cache(offset):
    data = _eocd64_reader.read_range(offset, 56)
    (sig, size, ver_made, ver_need, disk_no, cd_disk, entries_disk,
     entries_total, cd_size, cd_offset) = struct.unpack("<4sQ2H2I4Q", data)
    assert sig == EOCD64_SIG
    return {"entries_total": entries_total, "cd_size": cd_size, "cd_offset": cd_offset}


def parse_cd(buf: bytes, expected_count: int):
    entries = []
    pos = 0
    n = len(buf)
    while pos + 46 <= n:
        if buf[pos:pos + 4] != CD_SIG:
            # Allow trailing digital signature record etc. after last entry
            break
        fields = struct.unpack_from("<4s6H3I5H2I", buf, pos)
        (sig, ver_made, ver_need, flags, comp, mtime, mdate, crc, csize, usize,
         fn_len, extra_len, comment_len, disk_start, int_attr, ext_attr, lho) = fields
        name_start = pos + 46
        name_bytes = buf[name_start:name_start + fn_len]
        if flags & (1 << 11):
            name = name_bytes.decode("utf-8")
        else:
            try:
                name = name_bytes.decode("utf-8")
            except UnicodeDecodeError:
                name = name_bytes.decode("cp437")
        entries.append({
            "off": lho,
            "csize": csize,
            "usize": usize,
            "comp": comp,
            "name": name,
            "flags": flags,
        })
        pos = name_start + fn_len + extra_len + comment_len
    if expected_count is not None and len(entries) != expected_count:
        raise RuntimeError(f"Parsed {len(entries)} CD entries, EOCD expected {expected_count}")
    return entries


def ext_of(name: str) -> str:
    base = name.rsplit("/", 1)[-1]
    if base.startswith(".") and base.count(".") == 1:
        return "(no_ext)"
    idx = base.rfind(".")
    if idx <= 0:
        return "(no_ext)"
    return base[idx:].lower()


def main():
    global _eocd64_reader
    ap = argparse.ArgumentParser(description="Fetch APK ZIP Central Directory only (HTTP Range).")
    src = ap.add_mutually_exclusive_group(required=True)
    src.add_argument("--url", help="Remote APK URL (must support HTTP Range 206)")
    src.add_argument("--file", help="Local APK path (reads only EOCD + CD via seek)")
    ap.add_argument("--out", default="data/entries.tsv", help="Output TSV path")
    ap.add_argument("--stats-json", default=None, help="Optional JSON path for aggregated stats")
    ap.add_argument("--tail-size", type=int, default=131072, help="Initial tail bytes to read")
    args = ap.parse_args()

    local_fh = None
    if args.file:
        import os
        size = os.path.getsize(args.file)
        local_fh = open(args.file, "rb")
        class LocalReader:
            def __init__(self):
                self.size = size
                self.bytes_fetched = 0
                self.requests = []
            def tail(self, n=131072):
                n = min(n, size)
                self.bytes_fetched += n
                return size, self._slice(size - n, n)
            def _slice(self, start, length):
                local_fh.seek(start)
                return local_fh.read(length)
            def read_range(self, start, length):
                self.bytes_fetched += length
                return self._slice(start, length)
        reader = LocalReader()
        final_url = args.file
    else:
        # Resolve app store download page redirect via HEAD first (no body download)
        try:
            final_url = resolve_redirects(args.url)
        except Exception as e:
            print(f"[warn] HEAD redirect resolve failed ({e}); using original URL", file=sys.stderr)
            final_url = args.url
        reader = RemoteRangeReader(final_url)
        _eocd64_reader = reader

    total_size, tail = reader.tail(args.tail_size)
    eocd = find_eocd(tail, total_size)
    cd_offset, cd_size = eocd["cd_offset"], eocd["cd_size"]
    if cd_offset + cd_size > total_size:
        raise RuntimeError("CD offset+size beyond file size")

    # Reuse tail bytes if CD already lies inside fetched tail
    tail_start = total_size - len(tail)
    if cd_offset >= tail_start and cd_offset + cd_size <= total_size:
        cd_buf = tail[cd_offset - tail_start: cd_offset - tail_start + cd_size]
        print("[info] CD fully inside initial tail buffer; extra CD fetch skipped", file=sys.stderr)
    else:
        cd_buf = reader.read_range(cd_offset, cd_size)

    entries = parse_cd(cd_buf, eocd["entries_total"])

    import os
    out_dir = os.path.dirname(os.path.abspath(args.out))
    os.makedirs(out_dir, exist_ok=True)
    with open(args.out, "w", encoding="utf-8", newline="\n") as f:
        for e in entries:
            # Guard against tabs/newlines breaking TSV columns
            safe_name = e["name"].replace("\t", "%09").replace("\n", "%0A")
            f.write(f"{e['off']}\t{e['csize']}\t{e['usize']}\t{e['comp']}\t{safe_name}\n")

    # Aggregations
    top_dirs = collections.defaultdict(lambda: [0, 0, 0])  # count, usize, csize
    exts = collections.defaultdict(lambda: [0, 0])
    res_sub = collections.defaultdict(lambda: [0, 0, 0])
    lib_abi = collections.defaultdict(lambda: [0, 0])
    comp_methods = collections.Counter()
    top_level_dirs_only = collections.Counter()

    for e in entries:
        name = e["name"]
        parts = name.split("/")
        top = parts[0] if len(parts) > 1 else "(root_files)"
        top_dirs[top][0] += 1
        top_dirs[top][1] += e["usize"]
        top_dirs[top][2] += e["csize"]
        if len(parts) > 1 and not name.endswith("/"):
            top_level_dirs_only[parts[0]] += 1
        if not name.endswith("/"):
            exts[ext_of(name)][0] += 1
            exts[ext_of(name)][1] += e["usize"]
        comp_methods[e["comp"]] += 1
        if name.startswith("assets/res/"):
            rest = name[len("assets/res/"):]
            rp = rest.split("/")
            key = "assets/res/" + (rp[0] if len(rp) > 1 else "(root_files)")
            if name.endswith("/"):
                continue
            res_sub[key][0] += 1
            res_sub[key][1] += e["usize"]
            res_sub[key][2] += e["csize"]
            if len(rp) > 2 and rp[0] == "new":
                sub2 = "assets/res/new/" + rp[1]
                res_sub[sub2][0] += 1
                res_sub[sub2][1] += e["usize"]
                res_sub[sub2][2] += e["csize"]
        if name.startswith("lib/") and len(parts) >= 3 and not name.endswith("/"):
            lib_abi[parts[1]][0] += 1
            lib_abi[parts[1]][1] += e["usize"]

    stats = {
        "source_url": final_url if not args.file else None,
        "apk_size_bytes": total_size,
        "entry_count": len(entries),
        "file_entry_count": sum(1 for e in entries if not e["name"].endswith("/")),
        "cd_offset": cd_offset,
        "cd_size": cd_size,
        "eocd": eocd,
        "bytes_fetched_via_ranges": reader.bytes_fetched,
        "range_requests": reader.requests,
        "compression_methods": dict(sorted(comp_methods.items())),
        "top_dirs": dict(sorted(top_dirs.items(), key=lambda kv: -kv[1][1])),
        "top_extensions_by_count": sorted(exts.items(), key=lambda kv: -kv[1][0])[:40],
        "top_extensions_by_size": sorted(exts.items(), key=lambda kv: -kv[1][1])[:30],
        "assets_res_subdirs": dict(sorted(res_sub.items(), key=lambda kv: -kv[1][1])),
        "lib_abi": dict(lib_abi),
        "largest_entries": [
            {"name": e["name"], "usize": e["usize"], "csize": e["csize"], "comp": e["comp"]}
            for e in sorted(entries, key=lambda x: -x["usize"])[:25]
        ],
        "key_entries": [
            {k: e[k] for k in ("name", "off", "csize", "usize", "comp")}
            for e in entries if any(
                pat in e["name"] for pat in (
                    "global-metadata.dat", "game.zip", "config.zip", "libil2cpp.so",
                    "libpuerts.so", "classes.dex", "AndroidManifest.xml", "ScriptingAssemblies.json",
                    "RuntimeInitializeOnLoads.json"
                )
            )
        ],
    }

    if args.stats_json:
        with open(args.stats_json, "w", encoding="utf-8") as f:
            json.dump(stats, f, ensure_ascii=False, indent=2)

    print(f"[ok] entries={len(entries)} -> {args.out}")
    print(f"[ok] APK size={total_size:,} B ({total_size/1024**3:.4f} GiB); "
          f"CD offset={cd_offset:,}, size={cd_size:,}; "
          f"bytes fetched via ranges={reader.bytes_fetched:,} "
          f"({reader.bytes_fetched/total_size*100:.4f}% of APK)")
    print(f"[ok] compression methods: {dict(sorted(comp_methods.items()))}")
    print(f"[ok] top extensions by count: {stats['top_extensions_by_count'][:20]}")


if __name__ == "__main__":
    main()
