#!/usr/bin/env python3
"""M20C 多人分发降本：核心行为回归测试（先红后绿，纯标准库）。

运行：python3 tools/test_m20c_core.py
断言期望值全部从方案需求独立推导，不抄被测实现。
"""
import hashlib
import io
import json
import os
import struct
import sys
import tempfile
import threading
import unittest
import urllib.error
import urllib.request
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))

import m20c_common
import m20c_delta
import range_http_server


def make_zip(path, entries, zip64=False, compress=zipfile.ZIP_STORED):
    with zipfile.ZipFile(path, "w", compression=compress, allowZip64=zip64) as z:
        for name, data in entries:
            z.writestr(name, data)
    return path


class TestMergeSingleZip(unittest.TestCase):
    """把两个 ZIP 合并为一个合法 ZIP64，local 字节原样保留、中央目录统一。"""

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.d = Path(self.tmp.name)
        self.body_entries = [
            ("repoA__ui/assets/GF_btn.png", b"A" * 1000),
            ("repoA__ui/assets/GF_bg.png", b"B" * 2048),
        ]
        self.ext_entries = [
            ("repoB__voice/audio/GF_v01.mp3", b"C" * 512),
            ("repoB__skin/GF_huanfu.png", b"D" * 333),
        ]
        self.body = make_zip(self.d / "body.zip", self.body_entries, zip64=True)
        self.ext = make_zip(self.d / "ext.zip", self.ext_entries, zip64=True)

    def tearDown(self):
        self.tmp.cleanup()

    def test_merge_preserves_all_entries_crc_and_payload(self):
        out = self.d / "full.zip"
        report = m20c_common.merge_two_zips(self.body, self.ext, out)
        self.assertTrue(report["zip64"])
        expected = dict(self.body_entries + self.ext_entries)
        with zipfile.ZipFile(out) as z:
            self.assertEqual(z.namelist(), list(expected.keys()))
            bad = z.testzip()
            self.assertIsNone(bad)
            for name, data in expected.items():
                self.assertEqual(z.read(name), data, name)
        # 合并包 SHA256 必须与逐字节读取一致
        h = hashlib.sha256()
        with open(out, "rb") as f:
            for block in iter(lambda: f.read(1 << 20), b""):
                h.update(block)
        self.assertEqual(report["sha256"], h.hexdigest())

    def test_shift_cd_entry_upgrades_32bit_offset_to_zip64(self):
        """L1 合并关键回归：32 位偏移加上 body 长度溢出 4 GiB 时必须升级 ZIP64。"""
        src = self.d / "small.zip"
        make_zip(src, [("repoX__ui/GF_x.png", b"X" * 100)], zip64=False)
        layout = m20c_common.compute_zip_layout(src)
        rec = next(m20c_common._iter_cd_records(src, layout))
        shift = 10_000_000_000  # body 约 9.4 GB，必然溢出 32 位
        upgraded = m20c_common._shift_cd_entry(rec, shift)
        off32 = struct.unpack_from("<I", upgraded, 42)[0]
        self.assertEqual(off32, 0xFFFFFFFF)
        name_len, extra_len, comment_len = struct.unpack_from("<HHH", upgraded, 28)
        extra = upgraded[46 + name_len:46 + name_len + extra_len]
        ep = 0
        z64_payload = None
        while ep + 4 <= len(extra):
            hid, hlen = struct.unpack_from("<HH", extra, ep)
            if hid == 0x0001:
                z64_payload = extra[ep + 4:ep + 4 + hlen]
                break
            ep += 4 + hlen
        self.assertIsNotNone(z64_payload)
        self.assertEqual(struct.unpack_from("<Q", z64_payload, 0)[0],
                         layout["entries"][0]["header_offset"] + shift)

    def test_layout_offsets_are_monotonic_and_cover_file(self):
        out = self.d / "full.zip"
        m20c_common.merge_two_zips(self.body, self.ext, out)
        layout = m20c_common.compute_zip_layout(out)
        self.assertEqual(layout["entry_count"], 4)
        size = out.stat().st_size
        self.assertEqual(layout["local_end"], layout["central_dir_offset"])
        self.assertEqual(layout["central_dir_offset"] + layout["central_dir_size"] + layout["trailer_size"], size)
        offsets = [e["header_offset"] for e in layout["entries"]]
        self.assertEqual(offsets, sorted(offsets))
        self.assertEqual(offsets[0], 0)


class TestChunkIndex(unittest.TestCase):
    """按需分包索引：全覆盖、无重叠、可独立校验、默认不强下全量。"""

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.d = Path(self.tmp.name)
        # 构造足够触发分包的夹具：目标每包 1024 B；含 UI / 皮肤 / 语音 / 高清大图
        entries = [
            ("repoHD__portrait/GF_portrait_hd.png", b"Z" * (9 * 1024 * 1024)),
        ]
        for i in range(12):
            entries.append((f"repo{i % 3}__ui/assets/GF_skin_{i:02d}.png", bytes([i]) * 300))
        for i in range(4):
            entries.append((f"repo{i % 3}__ui/assets/GF_btn_{i:02d}.png", bytes([100 + i]) * 300))
        for i in range(6):
            entries.append((f"repo{i % 3}__voice/GF_v_{i:02d}.mp3", bytes([200 + i]) * 250))
        entries.append(("repoB__skeleton/GF_hero_01.skel", b"K" * 400))
        entries.append(("repoB__font/GF_font.ttf", b"F" * 400))
        self.src = make_zip(self.d / "all.zip", entries, zip64=True)
        self.layout = m20c_common.compute_zip_layout(self.src)
        self.plan = m20c_common.build_chunk_plan(self.layout, target_chunk_bytes=1024)

    def tearDown(self):
        self.tmp.cleanup()

    def test_chunks_cover_every_entry_without_gap_or_overlap(self):
        chunks = self.plan["chunks"]
        self.assertGreater(len(chunks), 1)
        self.assertEqual(chunks[0]["start"], 0)
        # 分包只覆盖 local 字节区间；中央目录与 EOCD 由索引与客户端提供
        self.assertEqual(sum(c["bytes"] for c in chunks), self.layout["central_dir_offset"])
        self.assertEqual(
            sum(c["bytes"] for c in chunks) + self.layout["central_dir_size"] + self.layout["trailer_size"],
            self.src.stat().st_size,
        )
        for a, b in zip(chunks, chunks[1:]):
            self.assertEqual(a["end"], b["start"])
        covered = [idx for c in chunks for idx in c["entry_indices"]]
        self.assertEqual(covered, list(range(self.layout["entry_count"])))

    def test_chunk_sha256_matches_raw_byte_slice(self):
        data = self.src.read_bytes()
        for c in self.plan["chunks"]:
            raw = data[c["start"]:c["end"]]
            self.assertEqual(len(raw), c["bytes"])
            self.assertEqual(hashlib.sha256(raw).hexdigest(), c["sha256"], c["id"])

    def test_default_preset_downloads_zero_remote_bytes(self):
        presets = self.plan["presets"]
        self.assertEqual(presets["default"], [])
        self.assertEqual(presets["defaultRemoteBytes"], 0)
        self.assertEqual(len(presets["downloadAll"]), len(self.plan["chunks"]))

    def test_category_index_resolves_existing_chunks(self):
        ids = {c["id"] for c in self.plan["chunks"]}
        by_cat = self.plan["byCategory"]
        self.assertIn("VOICES", by_cat)
        self.assertIn("STATIC_SKINS", by_cat)
        self.assertIn("UI_THEME", by_cat)
        self.assertIn("SKELETON_SKINS", by_cat)
        for cat, refs in by_cat.items():
            if cat in ("JARS", "CODE_SPEC"):
                continue  # 夹具不含该类别
            self.assertTrue(refs, cat)
            for cid in refs:
                self.assertIn(cid, ids)

    def test_standard_tier_smaller_than_full(self):
        self.assertLess(self.plan["tiers"]["standard"]["bytes"], self.plan["totalRemoteBytes"])

    def test_extract_from_chunk_restores_crc_verified_entries(self):
        raw = self.src.read_bytes()
        with zipfile.ZipFile(self.src) as z:
            expected = {i.filename: z.read(i.filename) for i in z.infolist()}
        restored_total = 0
        for c in self.plan["chunks"]:
            restored = m20c_common.extract_from_chunk(self.layout, c, raw[c["start"]:c["end"]])
            for name, data in restored.items():
                self.assertEqual(data, expected[name], name)
                restored_total += 1
        self.assertEqual(restored_total, self.layout["entry_count"])


class TestDelta(unittest.TestCase):
    """块级增量更新：版本更新只传差异块，禁止整包重下。"""

    def test_only_changed_blocks_are_transferred(self):
        old = bytes(range(256)) * (3 * 1024 * 1024 // 256)
        new = bytearray(old)
        pos = 2 * m20c_delta.BLOCK_BYTES + 17
        new[pos:pos + 10] = b"NEWCONTENT"
        new = bytes(new)
        patch = m20c_delta.make_delta(old, new)
        self.assertEqual(patch["blockBytes"], m20c_delta.BLOCK_BYTES)
        self.assertEqual(len(patch["changedBlocks"]), 1)
        self.assertEqual(patch["changedBlocks"][0]["index"], 2)
        self.assertLess(patch["deltaBytes"], len(new) // 10)
        rebuilt = m20c_delta.apply_delta(old, patch)
        self.assertEqual(rebuilt, new)
        self.assertEqual(hashlib.sha256(rebuilt).hexdigest(), hashlib.sha256(new).hexdigest())

    def test_identical_data_produces_empty_delta(self):
        data = b"x" * (m20c_delta.BLOCK_BYTES + 1)
        patch = m20c_delta.make_delta(data, data)
        self.assertEqual(patch["changedBlocks"], [])
        self.assertEqual(patch["deltaBytes"], 0)
        self.assertEqual(m20c_delta.apply_delta(data, patch), data)


class TestRangeServer(unittest.TestCase):
    """L1 镜像静态服务：必须支持 Range 206 / If-Range / 并发，否则 17 GB 一断归零。"""

    @classmethod
    def setUpClass(cls):
        cls.tmp = tempfile.TemporaryDirectory()
        cls.d = Path(cls.tmp.name)
        cls.payload = bytes(range(256)) * 64  # 16 KiB
        (cls.d / "sample.bin").write_bytes(cls.payload)
        cls.server = range_http_server.start_server(str(cls.d), host="127.0.0.1", port=0)
        cls.port = cls.server.server_address[1]
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()
        cls.tmp.cleanup()

    def test_range_returns_206_exact_slice(self):
        req = urllib.request.Request(f"http://127.0.0.1:{self.port}/sample.bin", headers={"Range": "bytes=0-1023"})
        with urllib.request.urlopen(req, timeout=5) as r:
            self.assertEqual(r.status, 206)
            self.assertEqual(r.headers.get("Accept-Ranges"), "bytes")
            self.assertEqual(r.read(), self.payload[:1024])
            self.assertIn(r.headers.get("Content-Range"), ("bytes 0-1023/16384",))

    def test_open_ended_range_and_etag_if_range(self):
        with urllib.request.urlopen(f"http://127.0.0.1:{self.port}/sample.bin", timeout=5) as r:
            etag = r.headers.get("ETag")
            self.assertTrue(etag)
        req = urllib.request.Request(
            f"http://127.0.0.1:{self.port}/sample.bin",
            headers={"Range": "bytes=16300-", "If-Range": etag},
        )
        with urllib.request.urlopen(req, timeout=5) as r:
            self.assertEqual(r.status, 206)
            self.assertEqual(r.read(), self.payload[16300:])

    def test_invalid_range_returns_416(self):
        req = urllib.request.Request(f"http://127.0.0.1:{self.port}/sample.bin", headers={"Range": "bytes=999999-"})
        with self.assertRaises(urllib.error.HTTPError) as ctx:
            urllib.request.urlopen(req, timeout=5)
        self.assertEqual(ctx.exception.code, 416)


if __name__ == "__main__":
    unittest.main(verbosity=2)
