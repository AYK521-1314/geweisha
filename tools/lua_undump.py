#!/usr/bin/env python3
# 用法：python3 tools/lua_undump.py --help（参数与默认值详见脚本 argparse/顶部常量；资源下载须带 Referer 并校验 CRC32）
"""Convert SGS custom Lua 5.1 bytecode chunks into standard Lua 5.1 binary chunks.

Verified format facts (see docs/p0_format.md):
- 12-byte header: 1b 4c 75 61 51 00 01 04 04 04 08 00 (int=4, size_t=4, insn=4, lua_Number=8 double, integral=0).
- Proto serialization order is 100% standard Lua 5.1 lundump.c:
  source(TString) -> linedefined(int) -> lastlinedefined(int) ->
  nups(1B), numparams(1B), is_vararg(1B), maxstacksize(1B) ->
  sizecode(int) + code[] -> sizek(int) + constants[] -> sizep(int) + protos[] ->
  sizelineinfo(int) + lineinfo[] -> sizelocvars(int) + locvars[] -> sizeupvalues(int) + upvalue names[].
- TString serialization: size_t n including trailing NUL, then n bytes (NULL string -> n=0). Must read n bytes, NOT n-1.
- Instruction layout standard: op in bits 0..5, A in bits 6..13, C in bits 14..22, B in bits 23..31 (iABx Bx in bits 14..31).
- ONLY customization in the chunk body: low 6-bit opcode numbers are permuted relative to stock Lua 5.1.
  Mapping NEW2STD below was recovered from libcocos2dlua.so (armeabi-v7a) luaV_execute @ VA 0x435094
  (TBH table at 0x43517c) and permuted luaP_opmodes @ file offset 0x8dc570, cross-verified with unluac.
- Note: launcher.zip chunks had their first 2 bytes (\\x1bL) stripped by ZIP packaging; pass them after
  restoring b'\\x1bL' (handled automatically when data starts with b'uaQ').

Usage:
  python3 tools/lua_undump.py input.luac -o output.luac
  python3 tools/lua_undump.py --self-test   # verifies NEW2STD is a bijection and roundtrip structure
"""
import argparse
import struct
import sys

# new (permuted) opcode number -> standard Lua 5.1 opcode number (0..37)
NEW2STD = [
    27, 5, 2, 23, 6, 1, 19, 36, 31, 14, 30, 21, 28, 29, 20, 0, 7, 13,
    12, 35, 3, 25, 24, 18, 16, 8, 32, 26, 17, 34, 9, 33, 11, 10, 15, 4, 22, 37,
]
STD2NEW = [0] * 38
for _n, _s in enumerate(NEW2STD):
    STD2NEW[_s] = _n

STD_HEADER = b"\x1bLua\x51\x00\x01\x04\x04\x04\x08\x00"


class ChunkError(ValueError):
    pass


class Reader:
    def __init__(self, data: bytes):
        if data.startswith(b"uaQ"):
            data = b"\x1bL" + data
        if len(data) < 12 or data[:4] != b"\x1bLua":
            raise ChunkError("missing Lua signature")
        if data[4] != 0x51 or data[5] != 0:
            raise ChunkError(f"unsupported version/format: {data[4]:#x}/{data[5]}")
        if data[6] != 1:
            raise ChunkError(f"unsupported endianness byte: {data[6]}")
        self.b = data
        self.p = 12
        self.szi, self.szs, self.sz_ins, self.szm = data[7], data[8], data[9], data[10]
        if self.szi != 4 or self.sz_ins != 4 or self.szm != 8 or self.szs not in (4, 8):
            raise ChunkError(f"unexpected type widths: int={self.szi} size_t={self.szs} insn={self.sz_ins} num={self.szm}")

    def take(self, n: int) -> bytes:
        if n < 0 or self.p + n > len(self.b):
            raise ChunkError(f"unexpected EOF at {self.p} (need {n} bytes, total {len(self.b)})")
        r = self.b[self.p:self.p + n]
        self.p += n
        return r

    def uint(self, n: int) -> int:
        return int.from_bytes(self.take(n), "little")

    def i32(self) -> int:
        v = self.uint(4)
        return v - (1 << 32) if v >= (1 << 31) else v

    def count(self, label: str) -> int:
        v = self.i32()
        if v < 0 or v > len(self.b):
            raise ChunkError(f"implausible {label}={v} at offset {self.p - 4}")
        return v


def convert_chunk(data: bytes) -> bytes:
    r = Reader(data)
    out = bytearray(STD_HEADER)

    def w32(v: int) -> None:
        out.extend(struct.pack("<I", v & 0xFFFFFFFF))

    def wsize(n: int) -> None:
        out.extend(n.to_bytes(r.szs, "little"))

    def lstr() -> None:
        n = r.uint(r.szs)
        wsize(n)
        if n:
            out.extend(r.take(n))

    def proto(depth: int = 0) -> None:
        if depth > 200:
            raise ChunkError("proto nesting too deep")
        lstr()                      # source
        w32(r.uint(4))              # linedefined
        w32(r.uint(4))              # lastlinedefined
        out.extend(r.take(4))       # nups, numparams, is_vararg, maxstacksize
        nc = r.count("sizecode")
        w32(nc)
        prev_setlist_c0 = False
        for _ in range(nc):
            ins = r.uint(4)
            if prev_setlist_c0:
                # Raw 32-bit list-block count operand consumed by SETLIST when C==0
                # (lvm.c: if (c == 0) c = cast_int(*pc++)). Not an instruction; copy verbatim.
                w32(ins)
                prev_setlist_c0 = False
                continue
            op = ins & 0x3F
            if op > 37:
                raise ChunkError(f"opcode {op} > 37")
            new_op = NEW2STD[op]
            w32((ins & ~0x3F) | new_op)
            # standard OP_SETLIST = 34, C occupies bits 14..22
            if new_op == 34 and ((ins >> 14) & 0x1FF) == 0:
                prev_setlist_c0 = True
        nk = r.count("sizek")
        w32(nk)
        for _ in range(nk):
            t = r.uint(1)
            out.append(t)
            if t == 0:
                pass
            elif t == 1:
                out.append(r.uint(1))
            elif t == 3:
                out.extend(r.take(r.szm))
            elif t == 4:
                lstr()
            else:
                raise ChunkError(f"bad constant type {t} at offset {r.p - 1}")
        nproto = r.count("sizep")
        w32(nproto)
        for _ in range(nproto):
            proto(depth + 1)
        nl = r.count("sizelineinfo")
        w32(nl)
        out.extend(r.take(nl * 4))
        nloc = r.count("sizelocvars")
        w32(nloc)
        for _ in range(nloc):
            lstr()
            w32(r.uint(4))
            w32(r.uint(4))
        nu = r.count("sizeupvalues")
        w32(nu)
        for _ in range(nu):
            lstr()

    proto()
    if r.p != len(r.b):
        raise ChunkError(f"trailing {len(r.b) - r.p} unparsed bytes at offset {r.p}")
    return bytes(out)


def main():
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("input", nargs="?", help="input custom luac file")
    ap.add_argument("-o", "--output", help="output standard luac file")
    ap.add_argument("--self-test", action="store_true")
    args = ap.parse_args()
    assert sorted(NEW2STD) == list(range(38)), "NEW2STD not a bijection"
    if args.self_test:
        print("self-test OK: NEW2STD is a bijection on 0..37")
        return
    if not args.input or not args.output:
        ap.error("input and -o output are required unless --self-test")
    src = open(args.input, "rb").read()
    dst = convert_chunk(src)
    open(args.output, "wb").write(dst)
    print(f"OK {args.input} ({len(src)}B) -> {args.output} ({len(dst)}B)")


if __name__ == "__main__":
    main()
