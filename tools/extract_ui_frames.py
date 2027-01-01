#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""按 TexturePacker JSON 坐标解包 ui.webp 的帧（与 shoushaLobby.js extractFrame 等价）。

产区官方切图仅用于内部对照/AI 重绘参考，绝不进公开仓库。
用法：
  python3 tools/extract_ui_frames.py --src <ui.webp> --json <ui.json> --out <dir> [--only mode1,mode2]
"""
import argparse
import json
from pathlib import Path

from PIL import Image


def extract_frame(atlas: Image.Image, entry: dict) -> Image.Image:
    fr = entry['frame']
    x, y, w, h = fr['x'], fr['y'], fr['w'], fr['h']
    rotated = bool(entry.get('rotated'))
    ss = entry.get('spriteSourceSize') or {}
    src = entry.get('sourceSize') or {}
    dx, dy = ss.get('x', 0), ss.get('y', 0)
    out_w = src.get('w', w)
    out_h = src.get('h', h)

    if rotated:
        # TexturePacker 顺时针 90° 存储：图集内实际区域为 (h, w)
        crop = atlas.crop((x, y, x + h, y + w))
        crop = crop.rotate(90, expand=True)  # 逆时针 90° 还原
        canvas = Image.new('RGBA', (out_w, out_h), (0, 0, 0, 0))
        canvas.paste(crop, (dx, dy))
        return canvas
    canvas = Image.new('RGBA', (out_w, out_h), (0, 0, 0, 0))
    crop = atlas.crop((x, y, x + w, y + h))
    canvas.paste(crop, (dx, dy))
    return canvas


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--src', required=True)
    ap.add_argument('--json', required=True)
    ap.add_argument('--out', required=True)
    ap.add_argument('--only', default='')
    args = ap.parse_args()
    atlas = Image.open(args.src).convert('RGBA')
    data = json.loads(Path(args.json).read_text(encoding='utf-8'))
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    only = set(args.only.split(',')) if args.only else None
    for name, entry in sorted(data['frames'].items()):
        if only and name not in only:
            continue
        im = extract_frame(atlas, entry)
        im.save(out / f'{name}.png')
        print(f'{name:16s} {im.width}x{im.height}')
    print(f'[done] {out}')


if __name__ == '__main__':
    main()
