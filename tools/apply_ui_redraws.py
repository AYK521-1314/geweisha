#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把 AI 4K 重绘结果按官方 TexturePacker 坐标贴回大厅 ui.webp。

合规口径（M24 A' 类）：
- 只借用官方帧的**尺寸、坐标与 alpha 轮廓形状**，不写入任何官方 RGB 像素；
- 颜色/画面全部来自 AI 重绘（以对应官方帧为参考图生成，不逐像素复制），
  尚未重绘的帧填原创占位色；
- 生成图按四角背景去底，再与官方 alpha 轮廓相乘，杜绝白/黑底与矩形露出；
- 官方图集中共用同一坐标的动画序列帧复用同一重绘画面，防止旧占位覆盖；
- 输出同名同尺寸 lossless WEBP，坐标 JSON 零改动；登记 A' 台账供 CI 门禁放行。

用法：
  python3 tools/apply_ui_redraws.py --theme 经典主题 --map /tmp/ui_map.json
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


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--theme', default='经典主题')
    ap.add_argument('--map', required=True, help='frame -> generated image path JSON')
    ap.add_argument('--no-label', action='store_true')
    ap.add_argument('--no-mask-frames', default='mode1,mode2,mode3,mode4',
                    help='这些帧保留生成图完整画面（含自带边框），不套官方 alpha 轮廓')
    ap.add_argument('--pad-crop-frames', default='guan,leftlong,vipbg1,vipbg2',
                    help='这些帧参考图曾加等比黑底以绕过模型比例限制，贴回前裁掉人为黑底')
    ap.add_argument('--export-dir', default=None, help='同步导出每帧原尺寸 RGBA 切图（与贴回图集同管线）')
    args = ap.parse_args()
    no_mask = set(x.strip() for x in args.no_mask_frames.split(',') if x.strip())
    pad_crop = set(x.strip() for x in args.pad_crop_frames.split(',') if x.strip())
    export_dir = Path(args.export_dir) if args.export_dir else None
    if export_dir:
        export_dir.mkdir(parents=True, exist_ok=True)
    mapping = json.loads(Path(args.map).read_text(encoding='utf-8'))
    json_p = PUBLIC / f'themes/{args.theme}/ui.json'
    webp_p = PUBLIC / f'themes/{args.theme}/ui.webp'
    data = json.loads(json_p.read_text(encoding='utf-8'))
    size = data['meta']['size']
    ref_img = Image.open(INTERNAL / f'themes/{args.theme}/ui.webp').convert('RGBA')
    atlas = Image.new('RGBA', (size['w'], size['h']), (0, 0, 0, 0))
    tiles = {}
    done = []
    # 第一遍：生成所有重绘帧 tile，按坐标建立共享映射
    for frame, entry in sorted(data['frames'].items()):
        src_p = Path(mapping.get(frame, ''))
        if not src_p.is_file():
            continue
        ref_frame = extract_frame(ref_img, entry)
        src = Image.open(src_p).convert('RGB')
        if frame in pad_crop:
            import numpy as np
            arr = np.asarray(src, dtype=np.uint8)
            ys, xs = np.where(arr.max(axis=2) > 18)
            if len(xs):
                src = src.crop((max(0, int(xs.min()) - 8), max(0, int(ys.min()) - 8),
                                min(src.width, int(xs.max()) + 9), min(src.height, int(ys.max()) + 9)))
        art = src.resize(ref_frame.size, Image.Resampling.LANCZOS)
        tile = art.convert('RGBA')
        if frame not in no_mask:
            tile.putalpha(ImageChops.multiply(ref_frame.getchannel('A'), bg_alpha(art)))
        tiles[frame] = tile
        done.append(frame)
    coord_tiles = {frame_key(entry): tile for frame, tile in tiles.items()
                   for entry in [data['frames'][frame]]}
    # 第二遍：按官方坐标贴回；共用坐标的未重绘帧复用同一重绘画面
    for frame, entry in sorted(data['frames'].items()):
        if frame in tiles:
            tile = tiles[frame]
        elif frame_key(entry) in coord_tiles:
            tile = coord_tiles[frame_key(entry)]
        else:
            ref_frame = extract_frame(ref_img, entry)
            art = Image.new('RGB', ref_frame.size, frame_color(frame))
            if not args.no_label and ref_frame.width >= 60 and ref_frame.height >= 30:
                d = ImageDraw.Draw(art)
                d.text((4, 4), frame, fill=(245, 235, 215))
            tile = art.convert('RGBA')
            tile.putalpha(ImageChops.multiply(ref_frame.getchannel('A'), bg_alpha(art)))
        if export_dir and frame in tiles:
            tile.save(export_dir / f'{frame}.png', 'PNG')
        atlas.alpha_composite(pack_tile(tile, entry), (entry['frame']['x'], entry['frame']['y']))

    atlas.save(webp_p, 'WEBP', lossless=True, method=6)
    print('saved', webp_p.relative_to(ROOT), webp_p.stat().st_size, 'bytes',
          'sha16', hashlib.sha256(webp_p.read_bytes()).hexdigest()[:16])
    subprocess.run([sys.executable, str(ROOT / 'tools/register_redraws.py'),
                    '--only', f'assets/lobby/themes/{args.theme}/ui.webp',
                    '--model', 'MiniMax H3 Image 4K (lossless WEBP, reference: official UI frame)'],
                   check=True)
    print(f'[done] redrawn {len(done)}/{len(data["frames"])} frames:', ','.join(done))


if __name__ == '__main__':
    main()
