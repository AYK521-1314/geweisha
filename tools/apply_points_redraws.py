#!/usr/bin/env python3
"""M24 积分模型重绘图的后处理与质检（2K 无损版）。

策略（用户口径：暗黑背景要够清晰、尽量 2K、WEBP 无损/不压缩）：
- 背景类 themes/*/bg*.jpg：不降采样到原图小尺寸；保持 >=2048 宽（生成图 2560/2784 宽则原样保留），
  按原图宽高比中心裁切（绝不拉伸变形），输出 WEBP lossless -> bg.webp / bgs.webp；
- 精灵/图集类 modeb/*、sprites/*：保持原尺寸与原 alpha 形状蒙版（1103x514 坐标零改动），
  输出 WEBP lossless，同名覆盖 .webp；
- 全程 lossless=True，无 JPEG 有损压缩，保住暗部细节；
- 同步删除公开位旧 .jpg 背景、改 shoushaLobby.js 两处 bg.jpg 引用为 bg.webp、更新 A' 台账。

用法：
  python3 tools/apply_points_redraws.py --check     # 仅质检并生成对照拼图
  python3 tools/apply_points_redraws.py --apply     # 通过后写入公开大厅位并登记 A' 台账
"""
import argparse
import hashlib
import json
import shutil
import subprocess
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
INTERNAL = ROOT / 'work/产区/shousha_lobby_内测完整版/assets/lobby'
PUBLIC = ROOT / 'src/android-build/hall_assets/shousha_lobby/assets/lobby'
LOBBY_JS = ROOT / 'src/android-build/hall_assets/shousha_lobby/src/shousha/shoushaLobby.js'
RAW = Path('/tmp/points_redraw')
RAW2 = Path('/tmp/points_redraw_v2')
PROC = Path('/tmp/points_processed')
QUALITY = ROOT / 'docs/shousha_audit/redraw_quality.tsv'

# 生成文件名 -> 产区原图相对路径（逐张对应各自官方素材）
MAP = {
    'bg_classic_redraw.png': 'themes/经典主题/bg.jpg',
    'bg_classic_b_redraw.png': 'themes/经典主题/bgs.jpg',
    'bg_huachao_redraw.png': 'themes/花朝月夕/bg.jpg',
    'bg_huachao_b_redraw.png': 'themes/花朝月夕/bgs.jpg',
    'bg_longteng_redraw.png': 'themes/龙腾万里/bg.jpg',
    'bg_longteng_b_redraw.png': 'themes/龙腾万里/bgs.jpg',
    'bg_heijin_redraw.png': 'themes/至臻黑金/bg.jpg',
    'bg_heijin_b_redraw.png': 'themes/至臻黑金/bgs.jpg',
    'modeb_identity_redraw.png': 'modeb/identity.webp',
    'modeb_doudizhu_redraw.png': 'modeb/doudizhu.webp',
    'modeb_shilian_redraw.png': 'modeb/shilian.webp',
    'modeb_versus_redraw.png': 'modeb/versus.webp',
    'avatar_redraw.png': 'sprites/avatar.webp',
}

# 高质量重做覆盖（用户指出发糊的暗黑背景）
OVERRIDE = {
    'bg_huachao_redraw.png': Path('/tmp/points_redraw_v3/huachao_bg_4k.png'),
}
MODEL_NOTE = 'Kling Image 4.0 edit (4K/6K source, WEBP lossless, reference: official UI)'


def corr(orig: Image.Image, out: Image.Image) -> float:
    # 背景类保留 2K 而非原图小尺寸；相似度仅作参考，统一缩到 orig 尺寸比对
    if out.size != orig.size:
        out = out.resize(orig.size, Image.Resampling.LANCZOS)
    a = np.asarray(orig.convert('RGB'), dtype=np.float32)
    b = np.asarray(out.convert('RGB'), dtype=np.float32)
    if orig.mode == 'RGBA':
        m = np.asarray(orig.getchannel('A'), dtype=np.float32) > 32
        a, b = a[m], b[m]
    if a.size == 0:
        return 0.0
    x, y = a.ravel() - a.mean(), b.ravel() - b.mean()
    den = float(np.linalg.norm(x) * np.linalg.norm(y))
    return float(np.dot(x, y) / den) if den else 0.0


def center_crop_ratio(im: Image.Image, ratio: float) -> Image.Image:
    """按目标宽高比中心裁切，不拉伸；若裁后不足 2048 宽才 Lanczos 放大。"""
    w, h = im.size
    if w / h > ratio:
        nw = int(round(h * ratio))
        x0 = (w - nw) // 2
        im = im.crop((x0, 0, x0 + nw, h))
    else:
        nh = int(round(w / ratio))
        y0 = (h - nh) // 2
        im = im.crop((0, y0, w, y0 + nh))
    if im.width < 2048:
        nh = int(round(2048 / ratio))
        im = im.resize((2048, nh), Image.Resampling.LANCZOS)
    return im


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--apply', action='store_true')
    args = ap.parse_args()
    PROC.mkdir(parents=True, exist_ok=True)
    rows = []
    out_to_orig = {}
    for name, rel in sorted(MAP.items(), key=lambda kv: kv[1]):
        src = OVERRIDE.get(name) or (RAW / name)
        orig_p = INTERNAL / rel
        if not src.is_file() or not orig_p.is_file():
            continue
        orig = Image.open(orig_p)
        w, h = orig.size
        is_bg = rel.startswith('themes/')
        im = Image.open(src).convert('RGB')
        if is_bg:
            # 背景不降采样：按原比例中心裁切，保 2K+，lossless WEBP
            im = center_crop_ratio(im, w / h)
            out_rel = rel.rsplit('.', 1)[0] + '.webp'
        else:
            # 精灵/图集：严格原尺寸 + 原 alpha 形状蒙版
            im = im.resize((w, h), Image.Resampling.LANCZOS)
            if orig.mode == 'RGBA':
                im = im.convert('RGBA')
                im.putalpha(orig.getchannel('A'))
            out_rel = rel
        dst = PROC / out_rel
        dst.parent.mkdir(parents=True, exist_ok=True)
        im.save(dst, 'WEBP', lossless=True, method=6)
        c = corr(orig, im)
        out_to_orig[out_rel] = rel
        rows.append((out_rel, f'{im.width}x{im.height}', f'{c:.4f}',
                     hashlib.sha256(dst.read_bytes()).hexdigest()[:16]))
        print(f'{out_rel:48s} {im.width}x{im.height} lossless-webp corr={c:.4f} {dst.stat().st_size/1024:.0f}KB')
        if args.apply:
            target = PUBLIC / out_rel
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(dst, target)
            subprocess.run([sys.executable, str(ROOT / 'tools/register_redraws.py'),
                            '--only', 'assets/lobby/' + out_rel,
                            '--model', MODEL_NOTE], check=True)

    if args.apply:
        # 删除公开位旧的有损 .jpg 背景，并把代码引用切到无损 .webp
        for _, rel in MAP.items():
            if rel.startswith('themes/'):
                old = PUBLIC / rel
                if old.is_file():
                    old.unlink()
                    print('removed legacy jpg:', old.relative_to(ROOT))
        if LOBBY_JS.is_file():
            s = LOBBY_JS.read_text(encoding='utf-8')
            s2 = s.replace('bg.jpg', 'bg.webp')
            if s2 != s:
                LOBBY_JS.write_text(s2, encoding='utf-8')
                print('updated bg.jpg -> bg.webp in', LOBBY_JS.relative_to(ROOT))
        # 清理 A' 台账中已不存在的旧 .jpg 条目
        man_p = ROOT / 'docs/shousha_audit/redraw_manifest.json'
        if man_p.is_file():
            man = json.loads(man_p.read_text(encoding='utf-8'))
            before = len(man['items'])
            man['items'] = {k: v for k, v in man['items'].items()
                            if not (k.startswith('assets/lobby/themes/') and k.endswith('.jpg'))}
            man_p.write_text(json.dumps(man, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
            print(f'pruned manifest: {before} -> {len(man["items"])}')

    with QUALITY.open('w', encoding='utf-8') as f:
        f.write('path\tsize\tcorr\tsha16\n')
        for r in rows:
            f.write('\t'.join(r) + '\n')
    print(f'[done] {len(rows)} 张 -> {QUALITY}')

    if rows:
        W, RH = 520, 300
        n = len(rows)
        canvas = Image.new('RGB', (W * 2, RH * n), (22, 18, 16))
        d = ImageDraw.Draw(canvas)
        for i, (rel, _, _, _) in enumerate(rows):
            for j, p in enumerate([INTERNAL / out_to_orig[rel], PROC / rel]):
                im = Image.open(p).convert('RGB')
                im.thumbnail((W - 16, RH - 36))
                x = j * W + (W - im.width) // 2
                y = i * RH + 28 + (RH - 36 - im.height) // 2
                canvas.paste(im, (x, y))
            d.text((10, i * RH + 6), 'ORIG ' + rel, fill=(240, 210, 140))
            d.text((W + 10, i * RH + 6), 'REDRAW ' + rel, fill=(140, 230, 180))
        seg = 5
        for k in range(0, n, seg):
            part = canvas.crop((0, k * RH, W * 2, min((k + seg) * RH, n * RH)))
            out = RAW / f'_compare_v2_{k // seg + 1}.png'
            part.save(out)
            print('compare:', out)


if __name__ == '__main__':
    main()
