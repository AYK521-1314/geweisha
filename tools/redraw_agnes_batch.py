#!/usr/bin/env python3
"""M24 A' 类 AI 图生图替换管线（Agnes 免费高清模型 agnes-image-2.5-flash）。

官方切图仅作参考图：高清重绘 → 同尺寸同名替换 → 原 alpha 蒙版保持图集坐标不变。
密钥仅走环境变量 AGNES_API_KEY，不落盘、不打印。
质检：与原图有效区相关系数，过似（>0.95 复制感强）或跑偏（<0.15）标记需重生成。
"""
import argparse
import base64
import hashlib
import io
import json
import os
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
INTERNAL = ROOT / 'work/产区/shousha_lobby_内测完整版/assets/lobby'
OUT = Path('/tmp/agnes_redraw')
MODEL = 'agnes-image-2.5-flash'
BASE = 'https://api.agnes-ai.cn/v1/images/generations'
REPORT = ROOT / 'docs/shousha_audit/redraw_quality.tsv'


def target_size(w: int, h: int):
    """按原比例取 Agnes 支持的最高分辨率档（≤2048×3072）。"""
    if w >= h:
        tw = 2048
        th = max(512, min(2048, round(2048 * h / w / 64) * 64))
    else:
        th = 3072
        tw = max(512, min(2048, round(3072 * w / h / 64) * 64))
    return f'{tw}x{th}'


def gen(prompt: str, size: str, ref_bytes: bytes, retries=3):
    key = os.environ.get('AGNES_API_KEY')
    if not key:
        raise RuntimeError('AGNES_API_KEY 未设置')
    du = 'data:image/png;base64,' + base64.b64encode(ref_bytes).decode()
    body = json.dumps({'model': MODEL, 'prompt': prompt, 'size': size, 'n': 1, 'image': du}).encode()
    for attempt in range(retries):
        try:
            req = urllib.request.Request(BASE, data=body, headers={
                'Authorization': 'Bearer ' + key, 'Content-Type': 'application/json'})
            with urllib.request.urlopen(req, timeout=240) as r:
                d = json.loads(r.read().decode())
            url = d['data'][0]['url']
            with urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': 'Mozilla/5.0'}), timeout=240) as r:
                return r.read()
        except urllib.error.HTTPError as e:
            if e.code == 429 and attempt + 1 < retries:
                time.sleep(12 * (attempt + 1))
                continue
            raise
        except Exception:
            if attempt + 1 < retries:
                time.sleep(5)
                continue
            raise


def prompt_for(rel: str) -> str:
    stem = Path(rel).stem
    if '/themes/' in rel and stem.startswith('bg'):
        return ('以图 1 为参考，在最高分辨率下重绘游戏大厅横屏背景图：保持深色中国风氛围、构图分区与暖冷光感，'
                '但所有山水、建筑轮廓、云纹、纹理与光效全部重新创作，不逐像素复制原图；'
                '无人物、无文字、无 logo、无水印。')
    if '/themes/' in rel:
        return ('以图 1 为参考，在最高分辨率下重绘游戏主题 UI 面板图集：保持与图 1 相同的面板分区、'
                '深色底与金色描边风格及按钮/文字位置；所有边框花纹、纹理与装饰细节重新创作，不逐像素复制原图；'
                '保留原有中文文字内容与清晰笔画，无乱码；无 logo、无水印。')
    if '/modeb/' in rel:
        return ('以图 1 为参考，在最高分辨率下重绘游戏模式选择卡背景图：保持相同的横版构图、配色与主体布局，'
                '所有纹样、边框、装饰与光效重新创作，不逐像素复制原图；保留原有中文文字与清晰笔画；'
                '无 logo、无水印。')
    return ('以图 1 为参考，在最高分辨率下重绘中国风游戏 UI 图集：保持与图 1 完全一致的图块排列、按钮/文字位置、'
            '深色底与金色描边配色；所有边框花纹、纹理、图标造型与光效全部重新创作，不逐像素复制原图；'
            '严格清晰渲染原有中文文字内容，不得出现乱码或错别字；无 logo、无水印。')


def quality(orig: Image.Image, redraw: Image.Image):
    a = np.asarray(orig.convert('RGB'), dtype=np.float32)
    b = np.asarray(redraw.convert('RGB'), dtype=np.float32)
    if orig.mode == 'RGBA':
        mask = np.asarray(orig.getchannel('A'), dtype=np.float32) > 32
        a, b = a[mask], b[mask]
    if a.size == 0:
        return 0.0
    x, y = a.ravel() - a.mean(), b.ravel() - b.mean()
    den = float(np.linalg.norm(x) * np.linalg.norm(y))
    return float(np.dot(x, y) / den) if den else 0.0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--only', nargs='*', default=[], help='仅处理指定相对路径')
    ap.add_argument('--limit', type=int, default=0)
    ap.add_argument('--sleep', type=float, default=4.0, help='每张间隔秒数（避开 Agnes 429 限流）')
    args = ap.parse_args()

    files = sorted(p for p in INTERNAL.rglob('*')
                   if p.is_file() and p.suffix.lower() in {'.webp', '.jpg', '.png'})
    if args.only:
        want = {s.replace('assets/lobby/', '') for s in args.only}
        files = [p for p in files if p.relative_to(INTERNAL).as_posix() in want]
    if args.limit:
        files = files[:args.limit]
    OUT.mkdir(parents=True, exist_ok=True)
    rows = []
    for i, p in enumerate(files, 1):
        rel = p.relative_to(INTERNAL).as_posix()
        orig = Image.open(p)
        w, h = orig.size
        size = target_size(w, h)
        buf = io.BytesIO()
        orig.convert('RGB').save(buf, 'PNG')
        try:
            raw = gen(prompt_for(rel), size, buf.getvalue())
            im = Image.open(io.BytesIO(raw)).convert('RGB')
            im = im.resize((w, h), Image.Resampling.LANCZOS)
            if orig.mode == 'RGBA':
                im = im.convert('RGBA')
                im.putalpha(orig.getchannel('A'))
            out_p = OUT / rel
            out_p.parent.mkdir(parents=True, exist_ok=True)
            ext = p.suffix.lower()
            im.save(out_p, 'WEBP' if ext == '.webp' else 'JPEG' if ext in {'.jpg', '.jpeg'} else 'PNG',
                    quality=92)
            corr = quality(orig, im)
            verdict = 'PASS' if 0.15 <= corr <= 0.95 else ('TOO_SIMILAR' if corr > 0.95 else 'DRIFT')
            print(f'[{i}/{len(files)}] {rel} {w}x{h} @{size} corr={corr:.3f} {verdict}', flush=True)
            rows.append((rel, f'{w}x{h}', size, f'{corr:.4f}', verdict, hashlib.sha256(out_p.read_bytes()).hexdigest()[:16]))
        except Exception as e:
            print(f'[{i}/{len(files)}] FAIL {rel}: {str(e)[:180]}', flush=True)
            rows.append((rel, f'{w}x{h}', size, 'ERR', str(e)[:80], ''))
        if i < len(files):
            time.sleep(args.sleep)

    REPORT.parent.mkdir(parents=True, exist_ok=True)
    with REPORT.open('w', encoding='utf-8') as f:
        f.write('path\tsize\tgen_size\tcorr\tverdict\tsha16\n')
        for r in rows:
            f.write('\t'.join(r) + '\n')
    print(f'[done] {len(rows)} 条质检报告 -> {REPORT}')


if __name__ == '__main__':
    main()
