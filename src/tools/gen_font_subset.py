#!/usr/bin/env python3
"""生成运行期字符集常量与 Noto Sans CJK 子集字体（FreeType 用）。

- 扫描 game 模块源码中的全部非 ASCII 字符 → GameChars.java（FreeTypeFontParameter.characters 用）
- ASCII 可打印字符 + 上述字符 → font/NotoSansCJKsc-M1.otf（仅含这些字形，OFL 授权）

用法：python3 tools/gen_font_subset.py
"""
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "game/src/main/java"
OUT_JAVA = SRC / "com/sgsreplica/game/GameChars.java"
OUT_FONT = ROOT / "game/src/main/resources/font/NotoSansCJKsc-M1.otf"
SYS_TTC = Path("/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc")


def main() -> int:
    from fontTools.ttLib import TTCollection
    chars = set(range(0x20, 0x7F))
    for f in SRC.rglob("*.java"):
        if f.name == "GameChars.java":
            continue
        chars |= {ord(ch) for ch in f.read_text(encoding="utf-8") if ord(ch) > 0x7E}
    text = "".join(chr(c) for c in sorted(chars) if c > 0x7E)
    OUT_JAVA.write_text(
        "package com.sgsreplica.game;\n\n"
        "/** 由 tools/gen_font_subset.py 生成：源码中出现的全部非 ASCII 字符（共 %d 个）。 */\n"
        "public final class GameChars {\n    public static final String CJK = \"%s\";\n\n    private GameChars() {\n    }\n}\n"
        % (len(text), text.replace("\\", "\\\\").replace('"', '\\"')),
        encoding="utf-8")

    # 在 TTC 中找到简体中文 (SC) 字形的字体索引
    coll = TTCollection(str(SYS_TTC))
    idx = next(i for i, font in enumerate(coll.fonts)
               if any("CJK SC" in str(n) for n in font["name"].names if n.nameID == 1))
    OUT_FONT.parent.mkdir(parents=True, exist_ok=True)
    chars_file = OUT_FONT.parent / "chars.txt"
    chars_file.write_text("".join(chr(c) for c in sorted(chars)), encoding="utf-8")
    subprocess.run([sys.executable, "-m", "fontTools.subset", str(SYS_TTC), f"--font-number={idx}",
                    f"--text-file={chars_file}", f"--output-file={OUT_FONT}",
                    "--layout-features=*", "--no-hinting", "--desubroutinize"], check=True)
    chars_file.unlink()
    print(f"GameChars.java: 非 ASCII 字符 {len(text)} 个；字体子集 TTC#{idx}(SC) → {OUT_FONT.name} "
          f"{OUT_FONT.stat().st_size} B")
    return 0


if __name__ == "__main__":
    sys.exit(main())
