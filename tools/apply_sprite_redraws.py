#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把 AI 重绘的小标切图贴回 sprites/*.webp（官方坐标 JSON 零改动，lossless WEBP）。

合规口径（M24 A' 类）：
- 只借用官方帧的尺寸/坐标/alpha 轮廓，不写入任何官方 RGB 像素；
- 生成图以对应官方帧作参考图重绘（不逐像素复制），等比缩放 LANCZOS 零裁切；
- 生成图按四角背景去底再与官方 alpha 相乘，杜绝白/黑底露出；
- 共用坐标的动画序列帧复用同一重绘画面，防止旧占位覆盖；
- 同步导出每帧原尺寸 RGBA 切图供核对，产出目录 hall_redraw/。
"""
import argparse
import hashlib
import json
import subprocess
import sys
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
INTERNAL = ROOT / 'work/产区/shousha_lobby_内测完整版/assets/lobby'
PUBLIC = ROOT / 'src/android-build/hall_assets/shousha_lobby/assets/lobby'
sys.path.insert(0, str(ROOT / 'tools'))
from extract_ui_frames import extract_frame  # noqa: E402
from atlas_build_utils import bg_alpha, frame_key, pack_tile  # noqa: E402

PALETTE = [
    (0x8C, 0x2A, 0x22), (0xC8, 0xA4, 0x5C), (0x6E, 0x9B, 0x8E),
    (0xE6, 0xDF, 0xD3), (0x2B, 0x3A, 0x55), (0x5C, 0x40, 0x33),
    (0x7A, 0x9B, 0x76),
]


def frame_color(name: str):
    h = sum(ord(c) * (i + 7) for i, c in enumerate(name)) % (len(PALETTE) * 3)
    return PALETTE[h % len(PALETTE)]


def paste_atlas(atlas_name: str, mapping: dict, export_dir: Path | None):
    json_p = PUBLIC / f'sprites/{atlas_name}.json'
    webp_p = PUBLIC / f'sprites/{atlas_name}.webp'
    data = json.loads(json_p.read_text(encoding='utf-8'))
    size = data['meta']['size']
    ref_img = Image.open(INTERNAL / f'sprites/{atlas_name}.webp').convert('RGBA')
    atlas = Image.new('RGBA', (size['w'], size['h']), (0, 0, 0, 0))
    tiles = {}
    done = []
    for frame, entry in sorted(data['frames'].items()):
        src_p = Path(mapping.get(frame, ''))
        if not src_p.is_file():
            continue
        ref_frame = extract_frame(ref_img, entry)
        art = Image.open(src_p).convert('RGB').resize(ref_frame.size, Image.Resampling.LANCZOS)
        tile = art.convert('RGBA')
        tile.putalpha(ImageChops.multiply(ref_frame.getchannel('A'), bg_alpha(art)))
        tiles[frame] = tile
        done.append(frame)
    coord_tiles = {frame_key(entry): tile for frame, tile in tiles.items()
                   for entry in [data['frames'][frame]]}
    for frame, entry in sorted(data['frames'].items()):
        if frame in tiles:
            tile = tiles[frame]
        elif frame_key(entry) in coord_tiles:
            tile = coord_tiles[frame_key(entry)]
        else:
            ref_frame = extract_frame(ref_img, entry)
            art = Image.new('RGB', ref_frame.size, frame_color(frame))
            if ref_frame.width >= 40 and ref_frame.height >= 20:
                ImageDraw.Draw(art).text((3, 3), frame[:12], fill=(235, 225, 205))
            tile = art.convert('RGBA')
            tile.putalpha(ImageChops.multiply(ref_frame.getchannel('A'), bg_alpha(art)))
        if export_dir and frame in tiles:
            tile.save(export_dir / f'{frame}.png', 'PNG')
        atlas.alpha_composite(pack_tile(tile, entry), (entry['frame']['x'], entry['frame']['y']))
    atlas.save(webp_p, 'WEBP', lossless=True, method=6)
    print(f'[{atlas_name}] {len(done)}/{len(data["frames"])} frames', webp_p.stat().st_size,
          'bytes sha16', hashlib.sha256(webp_p.read_bytes()).hexdigest()[:16])
    return done


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--map', required=True)
    ap.add_argument('--export-dir', default=None)
    args = ap.parse_args()
    mapping = json.loads(Path(args.map).read_text(encoding='utf-8'))
    export_dir = Path(args.export_dir) if args.export_dir else None
    if export_dir:
        export_dir.mkdir(parents=True, exist_ok=True)
    total = []
    for atlas_name in ['light', 'vip', 'btn', 'menu']:
        sub = {k: v['src'] for k, v in mapping.items() if v.get('atlas') == atlas_name}
        if sub:
            total += paste_atlas(atlas_name, sub, export_dir)
    for name in ['avatar', 'taixu']:
        if name in mapping:
            src_p = Path(mapping[name]['src'])
            dst_p = PUBLIC / f'sprites/{name}.webp'
            ref_im = Image.open(INTERNAL / f'sprites/{name}.webp').convert('RGB')
            art = Image.open(src_p).convert('RGB').resize(ref_im.size, Image.Resampling.LANCZOS)
            art.save(dst_p, 'WEBP', lossless=True, method=6)
            if export_dir:
                art.convert('RGBA').save(export_dir / f'{name}.png', 'PNG')
            total.append(name)
            print(f'[{name}] {art.size} {dst_p.stat().st_size} bytes')
    subprocess.run([sys.executable, str(ROOT / 'tools/register_redraws.py'),
                    '--model', 'MiniMax H3 Image 2K/4K (lossless WEBP, reference: official UI frame)'],
                   check=True)
    print('[done] redrawn', len(total), 'sprite frames:', ','.join(sorted(total)))


if __name__ == '__main__':
    main()
