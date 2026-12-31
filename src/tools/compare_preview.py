#!/usr/bin/env python3
"""T1.3 验收：桌面截图 vs hall_layout_preview.html 并排对比 + 逐控件像素差。

用法：python3 tools/compare_preview.py <game_initial.png> <html_ref.png>
输出：并排图 与 data/m1_layout_diff.tsv（每控件区域的平均绝对像素差 MAD，0–255）。
"""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent.parent  # 工作区根
OUT_PNG = ROOT / "docs/shots/m1_compare_initial.png"
OUT_TSV = ROOT / "data/m1_layout_diff.tsv"


def region_mad(a: np.ndarray, b: np.ndarray, box) -> float:
    x, y, w, h = box
    return float(np.abs(a[y:y + h, x:x + w].astype(int) - b[y:y + h, x:x + w].astype(int)).mean())


def main() -> int:
    game = Image.open(sys.argv[1]).convert("RGB")
    ref = Image.open(sys.argv[2]).convert("RGB")
    if game.size != ref.size:
        print(f"尺寸不一致: game={game.size} ref={ref.size}")
        return 2
    ga, ra = np.asarray(game), np.asarray(ref)
    layout = json.loads((ROOT / "data/hall_layout.json").read_text(encoding="utf-8"))
    rows = [("control", "type", "x", "y", "w", "h", "mad_vs_html", "mean_abs_diff_note")]
    worst = []
    for c in layout["controls"]:
        if c["w"] == 0 or c["h"] == 0:
            continue
        box = (c["abs_x"], c["abs_y"], c["w"], c["h"])
        mad = region_mad(ga, ra, box)
        rows.append((c["id"], c["control_type"], *box, f"{mad:.2f}", ""))
        if c["control_type"] in ("SgsFlatButton", "SgsTexture", "FQYZHallStartBtn") and c["resources"]:
            worst.append((mad, c["id"]))
    full = float(np.abs(ga.astype(int) - ra.astype(int)).mean())
    rows.append(("FULL", "1600x900", 0, 0, 1600, 900, f"{full:.2f}", ""))
    OUT_TSV.write_text("\n".join("\t".join(map(str, r)) for r in rows) + "\n", encoding="utf-8")

    side = Image.new("RGB", (1600 * 2 + 20, 900 + 44), (27, 29, 36))
    side.paste(ref, (0, 44))
    side.paste(game, (1620, 44))
    d = ImageDraw.Draw(side)
    try:
        font = ImageFont.truetype("/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc", 24)
    except OSError:
        font = ImageFont.load_default()
    d.text((16, 8), "基准：hall_layout_preview.html（无头 Chromium）", fill=(255, 255, 255), font=font)
    d.text((1636, 8), "M1：libGDX 桌面截图 1_initial.png", fill=(255, 255, 255), font=font)
    OUT_PNG.parent.mkdir(parents=True, exist_ok=True)
    side.save(OUT_PNG)

    worst.sort(reverse=True)
    over5 = [w for w in worst if w[0] > 5]
    print(f"全图 MAD={full:.2f}；带图控件 {len(worst)} 个，MAD>5 的 {len(over5)} 个：{over5}")
    print(f"并排图 {OUT_PNG}；逐控件 {OUT_TSV}（{len(rows) - 1} 行）")
    return 0 if len(over5) <= 3 else 1


if __name__ == "__main__":
    sys.exit(main())
