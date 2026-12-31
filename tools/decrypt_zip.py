#!/usr/bin/env python3
# 用法：python3 tools/decrypt_zip.py --help（参数与默认值详见脚本 argparse/顶部常量；资源下载须带 Referer 并校验 CRC32）
"""Offline decryptor for Yoka Cocos Lua bundles (launcher.zip / game.zip / config.zip).

Verified against v1.0.349 (com.yoka.sgstenth.mi):
  Container format = ASCII sign (default "sgsEpadGsign28k", 15 bytes)
                     + XXTEA ciphertext (little-endian uint32 btea, delta 0x9E3779B9).
  Key (default "sgsYpad7Lo0khJf", 15 bytes, padded to 16 bytes with NUL for key schedule).
  Both strings come from AppDelegate::applicationDidFinishLaunching in
  lib/armeabi-v7a/libcocos2dlua.so (see docs/e1_entry.md for offsets).

This script decrypts a LOCAL encrypted bundle file into a standard ZIP and verifies
every ZIP entry CRC via zipfile.ZipFile.testzip(). It never downloads anything itself.
"""
import argparse
import io
import os
import struct
import zipfile

DEFAULT_KEY = b"sgsYpad7Lo0khJf"
DEFAULT_SIGN = b"sgsEpadGsign28k"


def xxtea_decrypt_cocos(buf: bytes, key: bytes) -> bytes:
    """Cocos2d-x xxtea.cpp btea decryption (little-endian, 16-byte padded key)."""
    k = bytearray(16)
    k[:min(16, len(key))] = key[:16]
    kw = list(struct.unpack("<4I", bytes(k)))

    n = (len(buf) + 3) // 4
    pad = bytearray(n * 4)
    pad[:len(buf)] = buf
    v = list(struct.unpack(f"<{n}I", bytes(pad)))
    if n < 2:
        return b""

    delta = 0x9E3779B9
    rounds = 6 + 52 // n
    s = (rounds * delta) & 0xFFFFFFFF
    y = v[0]
    while s:
        e = (s >> 2) & 3
        for p in range(n - 1, 0, -1):
            z = v[p - 1]
            mx = ((((z >> 5) ^ ((y << 2) & 0xFFFFFFFF)) + ((y >> 3) ^ ((z << 4) & 0xFFFFFFFF)))
                  ^ ((s ^ y) + (kw[(p & 3) ^ e] ^ z)))
            v[p] = (v[p] - mx) & 0xFFFFFFFF
            y = v[p]
        z = v[n - 1]
        mx = ((((z >> 5) ^ ((y << 2) & 0xFFFFFFFF)) + ((y >> 3) ^ ((z << 4) & 0xFFFFFFFF)))
              ^ ((s ^ y) + (kw[e] ^ z)))
        v[0] = (v[0] - mx) & 0xFFFFFFFF
        y = v[0]
        s = (s - delta) & 0xFFFFFFFF
    return struct.pack(f"<{n}I", *v)


def decrypt_bundle(data: bytes, key: bytes = DEFAULT_KEY, sign: bytes = DEFAULT_SIGN) -> bytes:
    if data.startswith(sign):
        body = data[len(sign):]
    else:
        raise ValueError(f"Bundle does not start with expected sign {sign!r}; head={data[:16]!r}")
    dec = xxtea_decrypt_cocos(body, key)
    eocd_pos = dec.rfind(b"PK\x05\x06")
    if eocd_pos < 0:
        raise RuntimeError("Decrypted buffer contains no ZIP EOCD (PK\\x05\\x06); wrong key/sign or format")
    comment_len = struct.unpack_from("<H", dec, eocd_pos + 20)[0]
    end = eocd_pos + 22 + comment_len
    zbytes = dec[:end]
    zf = zipfile.ZipFile(io.BytesIO(zbytes))
    bad = zf.testzip()
    if bad is not None:
        raise RuntimeError(f"ZIP CRC verification failed at member: {bad}")
    return zbytes


def main():
    ap = argparse.ArgumentParser(description="Decrypt Yoka sign+XXTEA bundle to verified ZIP (offline).")
    ap.add_argument("input", help="Encrypted bundle file (e.g. work/e1/game.zip)")
    ap.add_argument("-o", "--out", required=True, help="Output decrypted .zip path")
    ap.add_argument("--key", default=DEFAULT_KEY.decode(), help="XXTEA key string")
    ap.add_argument("--sign", default=DEFAULT_SIGN.decode(), help="XXTEA sign prefix string")
    ap.add_argument("--extract-dir", default=None, help="Optional dir to extract all ZIP members into")
    args = ap.parse_args()

    raw = open(args.input, "rb").read()
    zbytes = decrypt_bundle(raw, args.key.encode("utf-8"), args.sign.encode("utf-8"))
    os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
    with open(args.out, "wb") as f:
        f.write(zbytes)
    zf = zipfile.ZipFile(args.out)
    members = [n for n in zf.namelist() if not n.endswith("/")]
    print(f"[ok] decrypted {os.path.basename(args.input)} -> {args.out} ({len(zbytes):,} B), "
          f"{len(members)} file entries, zipfile.testzip()=None (all CRC OK)")
    if args.extract_dir:
        zf.extractall(args.extract_dir)
        print(f"[ok] extracted to {args.extract_dir}")


if __name__ == "__main__":
    main()
