#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把经典主题已生成的 AI 重绘帧按其他主题各自坐标/alpha 复用贴回（零新增生图）。

合规口径（M24 A' 类）：仅使用 A' 重绘 RGB + 目标主题官方尺寸/坐标/alpha 轮廓，
不写入任何官方 RGB 像素；输出 lossless WEBP，坐标 JSON 零改动。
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
from apply_ui_redraws import frame_color  # noqa: E402

NO_MASK = {'mode1', 'mode2', 'mode3', 'mode4'}
PAD_CROP = {'guan', 'leftlong', 'vipbg1', 'vipbg2'}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--map', required=True)
    ap.add_argument('--themes', default='至臻黑金,花朝月夕,龙腾万里')
    args = ap.parse_args()
    mapping = json.loads(Path(args.map).read_text(encoding='utf-8'))
    for theme in [x.strip() for x in args.themes.split(',') if x.strip()]:
        json_p = PUBLIC / f'themes/{theme}/ui.json'
        webp_p = PUBLIC / f'themes/{theme}/ui.webp'
        data = json.loads(json_p.read_text(encoding='utf-8'))
        size = data['meta']['size']
        ref_img = Image.open(INTERNAL / f'themes/{theme}/ui.webp').convert('RGBA')
        atlas = Image.new('RGBA', (size['w'], size['h']), (0, 0, 0, 0))
        tiles = {}
        for frame, entry in sorted(data['frames'].items()):
            src_p = Path(mapping.get(frame, ''))
            if not src_p.is_file():
                continue
            ref_frame = extract_frame(ref_img, entry)
            src = Image.open(src_p).convert('RGB')
            if frame in PAD_CROP:
                import numpy as np
                arr = np.asarray(src, dtype=np.uint8)
                ys, xs = np.where(arr.max(axis=2) > 18)
                if len(xs):
                    src = src.crop((max(0, int(xs.min()) - 8), max(0, int(ys.min()) - 8),
                                    min(src.width, int(xs.max()) + 9), min(src.height, int(ys.max()) + 9)))
            art = src.resize(ref_frame.size, Image.Resampling.LANCZOS)
            tile = art.convert('RGBA')
            if frame not in NO_MASK:
                tile.putalpha(ImageChops.multiply(ref_frame.getchannel('A'), bg_alpha(art)))
            tiles[frame] = tile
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
                if ref_frame.width >= 60 and ref_frame.height >= 30:
                    ImageDraw.Draw(art).text((4, 4), frame, fill=(245, 235, 215))
                tile = art.convert('RGBA')
                tile.putalpha(ImageChops.multiply(ref_frame.getchannel('A'), bg_alpha(art)))
            atlas.alpha_composite(pack_tile(tile, entry), (entry['frame']['x'], entry['frame']['y']))
        atlas.save(webp_p, 'WEBP', lossless=True, method=6)
        print(f'[{theme}] reused {len(tiles)}/{len(data["frames"])}', webp_p.stat().st_size,
              'bytes sha16', hashlib.sha256(webp_p.read_bytes()).hexdigest()[:16])
    subprocess.run([sys.executable, str(ROOT / 'tools/register_redraws.py'),
                    '--model', 'MiniMax H3 Image 4K (reused A\' redraw, lossless WEBP)'],
                   check=True)


if __name__ == '__main__':
    main()
