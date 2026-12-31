# 用法：python3 tools/arm_xref.py --help（参数与默认值详见脚本 argparse/顶部常量；资源下载须带 Referer 并校验 CRC32）
import struct, sys
from elftools.elf.elffile import ELFFile
from elftools.elf.sections import SymbolTableSection
from capstone import *
from capstone.arm import *

class ElfArm:
    def __init__(self, path):
        self.f = open(path, 'rb')
        self.elf = ELFFile(self.f)
        self.syms = {}
        self.addr_name = {}
        for sec in self.elf.iter_sections():
            if isinstance(sec, SymbolTableSection):
                for s in sec.iter_symbols():
                    v = s['st_value']
                    if v and s['st_shndx'] != 'SHN_UNDEF':
                        nm = s.name
                        self.syms[nm] = v
                        key = v & ~1
                        self.addr_name.setdefault(key, nm)
        self.segs = []
        for seg in self.elf.iter_segments():
            if seg['p_type'] == 'PT_LOAD':
                self.segs.append((seg['p_vaddr'], seg['p_offset'], seg['p_filesz']))
        text = self.elf.get_section_by_name('.text')
        self.text_addr = text['sh_addr']
        self.text_off = text['sh_offset']
        self.text_size = text['sh_size']
        self.f.seek(self.text_off)
        self.text = self.f.read(self.text_size)
        self.md_thumb = Cs(CS_ARCH_ARM, CS_MODE_THUMB)
        self.md_thumb.detail = True
        self.md_arm = Cs(CS_ARCH_ARM, CS_MODE_ARM)
        self.md_arm.detail = True

    def v2o(self, va):
        for va0, off0, sz in self.segs:
            if va0 <= va < va0 + sz:
                return off0 + (va - va0)
        raise ValueError(f"va {va:x} unmapped")

    def read_mem(self, va, n):
        off = self.v2o(va)
        self.f.seek(off)
        return self.f.read(n)

    def read_u32(self, va):
        b = self.read_mem(va, 4)
        return struct.unpack('<I', b)[0] if len(b) == 4 else None

    def read_cstr(self, va):
        try:
            off = self.v2o(va)
        except Exception:
            return None
        self.f.seek(off)
        b = self.f.read(128)
        end = b.find(b'\x00')
        if end < 0: return None
        raw = b[:end]
        if len(raw) >= 2 and all(32 <= c < 127 for c in raw):
            return raw.decode()
        return None

    def find_thumb_bl(self, target_va):
        # target_va is even address (thumb instruction address)
        # Thumb BL: hw1 = 0xF000 | (S<<10) | imm10 ; hw2 = 0xF800 | imm11 (or 0xF000|0x1800 etc, check (hw2 & 0xD000)==0xD000? standard BL hw2 top 5 bits = 11111 -> &0xF800==0xF800 or 0xD800)
        res = []
        taddr = self.text_addr
        data = self.text
        for i in range(0, len(data)-4, 2):
            hw1, hw2 = struct.unpack_from('<HH', data, i)
            if (hw1 & 0xF800) == 0xF000 and (hw2 & 0xD000) == 0xD000:
                s = (hw1 >> 10) & 1
                i1 = (~(((hw2 >> 13) & 1) ^ s)) & 1
                i2 = (~(((hw2 >> 12) & 1) ^ s)) & 1
                imm11 = hw2 & 0x7FF
                imm10 = hw1 & 0x3FF
                imm25 = (s << 24) | (i1 << 23) | (i2 << 22) | (imm10 << 12) | (imm11 << 1)
                if s:
                    imm25 -= (1 << 25)
                pc = taddr + i + 4
                dest = (pc + imm25) & ~1
                if dest == (target_va & ~1):
                    res.append(taddr + i)
        return res

    def sym_addr_by_substr(self, sub):
        return [(nm, v) for nm, v in self.syms.items() if sub in nm and self.addr_name.get(v & ~1) == nm]

    def disasm_func(self, start_va, max_bytes=0x600, resolve_names=True):
        thumb = bool(start_va & 1)
        addr = start_va & ~1
        raw = self.read_mem(addr, max_bytes)
        md = self.md_thumb if thumb else self.md_arm
        out = []
        ldr_pool = []
        insns = list(md.disasm(raw, addr))
        # find next known symbol boundary to limit function length if small
        end_limit = None
        for k in sorted(self.addr_name.keys()):
            if k > addr:
                end_limit = k
                break
        for ins in insns:
            if end_limit and ins.address >= end_limit and ins.mnemonic in ('push','stmdb'):
                break
            note = ''
            if ins.mnemonic in ('bl', 'blx') and ins.operands and ins.operands[0].type == ARM_OP_IMM:
                t = ins.operands[0].imm
                nm = self.addr_name.get(t & ~1)
                note = f"-> {nm}" if nm else f"-> 0x{t:x}"
            elif ins.mnemonic.startswith('ldr') and ins.operands and ins.operands[1].type == ARM_OP_MEM and ins.operands[1].mem.base == ARM_REG_PC:
                # literal pool
                pc_val = (ins.address + 4) & ~3
                la = pc_val + ins.operands[1].mem.disp
                val = self.read_u32(la)
                if val is not None:
                    s = self.read_cstr(val)
                    note = f"; [pool 0x{la:x}] = 0x{val:x}" + (f' "{s}"' if s else '')
            out.append(f"0x{ins.address:x}: {ins.mnemonic}\t{ins.op_str} {note}")
        return '\n'.join(out)

if __name__ == '__main__':
    e = ElfArm(sys.argv[1])
    if sys.argv[2] == 'bl':
        for sub in sys.argv[3:]:
            cands = e.sym_addr_by_substr(sub)
            for nm, va in cands[:5]:
                bls = e.find_thumb_bl(va)
                print(f"=== target {nm} @ {va:#x} : {len(bls)} Thumb BL callers ===")
                for b in bls[:20]:
                    # find nearest preceding symbol
                    prev = max((k for k in e.addr_name if k <= b), default=0)
                    print(f"  call at 0x{b:x}, nearest sym: {e.addr_name.get(prev)}+0x{b-prev:x}")
    elif sys.argv[2] == 'dis':
        va = int(sys.argv[3], 16)
        mb = int(sys.argv[4], 16) if len(sys.argv) > 4 else 0x600
        print(e.disasm_func(va, mb))
