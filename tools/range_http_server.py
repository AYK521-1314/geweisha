#!/usr/bin/env python3
"""M20C L1 免费加速镜像静态服务：多线程 + HTTP Range 206 + If-Range + ETag。

用法：
  PORT=8080 python3 tools/range_http_server.py --dir /path/to/mirror
默认绑定 0.0.0.0，单端口，可被「发布为应用」用 --start-cmd 覆盖启动。
"""
from __future__ import annotations

import argparse
import email.utils
import hashlib
import mimetypes
import os
import re
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import unquote, urlsplit

BUF_SIZE = 1 << 20
RANGE_RE = re.compile(r"^bytes=(\d*)-(\d*)$")


def file_tag(path: Path, st: os.stat_result) -> tuple[str, str]:
    """弱 ETag 由 size+mtime 生成（17 GB 不额外读盘做哈希）。"""
    tag = f'"{st.st_size:x}-{int(st.st_mtime):x}"'
    last = email.utils.formatdate(st.st_mtime, usegmt=True)
    return tag, last


class RangeHandler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    server_version = "GeweishaMirror/1.0"

    def log_message(self, fmt, *args):
        sys.stderr.write("%s - - [%s] %s\n" % (self.address_string(), self.log_date_time_string(), fmt % args))

    def _resolve(self) -> Path | None:
        root = Path(self.server.mirror_root).resolve()
        rel = unquote(urlsplit(self.path).path).lstrip("/")
        target = (root / rel).resolve()
        if target != root and root not in target.parents:
            return None
        if target.is_dir():
            target = target / "index.html"
        return target if target.is_file() else None

    def _head_common(self, path: Path, st: os.stat_result, extra: dict[str, str] | None = None):
        tag, last = file_tag(path, st)
        ctype, _ = mimetypes.guess_type(path.name)
        self.send_header("Content-Type", ctype or "application/octet-stream")
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("ETag", tag)
        self.send_header("Last-Modified", last)
        self.send_header("Cache-Control", "no-cache")
        if extra:
            for k, v in extra.items():
                self.send_header(k, v)

    def _parse_range(self, header: str, size: int) -> tuple[int, int] | None | str:
        """返回 (start, end) / None（不适用，走 200）/ 'invalid'（416）。"""
        m = RANGE_RE.match(header.strip())
        if not m or size == 0:
            return "invalid"
        a, b = m.group(1), m.group(2)
        if not a and not b:
            return "invalid"
        if not a:  # suffix range: -500
            n = int(b)
            if n <= 0:
                return "invalid"
            return (max(0, size - n), size - 1)
        start = int(a)
        if start >= size:
            return "invalid"
        end = int(b) if b else size - 1
        if b and end < start:
            return "invalid"
        return (start, min(end, size - 1))

    def _if_range_matches(self, value: str, st: os.stat_result) -> bool:
        tag, last = file_tag(self._current_path, st)
        return value.strip() == tag or value.strip() == last

    def _serve(self, send_body: bool):
        path = self._resolve()
        if path is None:
            self.send_error(404, "Not Found")
            return
        self._current_path = path
        st = path.stat()
        size = st.st_size
        range_hdr = self.headers.get("Range")
        if_hdr = self.headers.get("If-Range")
        if range_hdr and if_hdr and not self._if_range_matches(if_hdr, st):
            range_hdr = None  # 条件不满足，按 200 全量返回
        status = 200
        start, end = 0, size - 1
        if range_hdr:
            parsed = self._parse_range(range_hdr, size)
            if parsed == "invalid":
                self.send_response(416)
                self.send_header("Content-Range", f"bytes */{size}")
                self.send_header("Content-Length", "0")
                self.end_headers()
                return
            if parsed is not None:
                start, end = parsed
                status = 206
        length = (end - start + 1) if size else 0
        extra = {"Content-Range": f"bytes {start}-{end}/{size}"} if status == 206 else {}
        extra["Content-Length"] = str(length)
        self.send_response(status)
        self._head_common(path, st, extra)
        self.end_headers()
        if not send_body or length == 0:
            return
        try:
            with open(path, "rb") as f:
                f.seek(start)
                remain = length
                while remain > 0:
                    block = f.read(min(BUF_SIZE, remain))
                    if not block:
                        break
                    self.wfile.write(block)
                    remain -= len(block)
        except (BrokenPipeError, ConnectionResetError):
            pass  # 客户端中断属于正常分片取消

    def do_GET(self):
        self._serve(True)

    def do_HEAD(self):
        self._serve(False)


class RangeServer(ThreadingHTTPServer):
    daemon_threads = True
    allow_reuse_address = True
    request_queue_size = 128

    def __init__(self, server_address, mirror_root: str):
        self.mirror_root = mirror_root
        super().__init__(server_address, RangeHandler)


def start_server(root: str, host: str = "0.0.0.0", port: int | None = None) -> RangeServer:
    if port is None:
        port = int(os.environ.get("PORT", "3000"))
    return RangeServer((host, port), root)


def main():
    ap = argparse.ArgumentParser(description="M20C Range 206 多线程静态镜像服务")
    ap.add_argument("--dir", required=True, help="镜像根目录")
    ap.add_argument("--host", default="0.0.0.0")
    ap.add_argument("--port", type=int, default=None)
    args = ap.parse_args()
    root = Path(args.dir).resolve()
    if not root.is_dir():
        raise SystemExit(f"目录不存在: {root}")
    srv = start_server(str(root), args.host, args.port)
    print(f"M20C mirror serving {root} on {srv.server_address}", flush=True)
    try:
        srv.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        srv.server_close()


if __name__ == "__main__":
    main()
