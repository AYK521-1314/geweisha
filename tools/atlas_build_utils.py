#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""大厅图集贴回公共工具：背景去底 + 共享坐标帧复用（M24 A' 类）。"""
import numpy as np
from PIL import Image


def bg_alpha(art_rgb: Image.Image) -> Image.Image:
    """按四角背景色生成柔和去底 alpha，消除生成图自带白底/黑底。"""
    a = np.asarray(art_rgb.convert('RGB'), dtype=np.int16)
    corners = np.concatenate([
        a[:4, :4].reshape(-1, 3), a[:4, -4:].reshape(-1, 3),
        a[-4:, :4].reshape(-1, 3), a[-4:, -4:].reshape(-1, 3),
    ])
    bg = np.median(corners, axis=0)
    dist = np.abs(a - bg).max(axis=2).astype(np.float32)
    return Image.fromarray((np.clip((dist - 8.0) / 28.0, 0, 1) * 255).astype(np.uint8), 'L')


def frame_key(entry: dict):
    fr = entry['frame']
    return (fr['x'], fr['y'], fr['w'], fr['h'], bool(entry.get('rotated')))


def pack_tile(tile: Image.Image, entry: dict) -> Image.Image:
    fr = entry['frame']
    x, y, w, h = fr['x'], fr['y'], fr['w'], fr['h']
    ss = entry.get('spriteSourceSize') or {}
    dx, dy = ss.get('x', 0), ss.get('y', 0)
    packed = tile.crop((dx, dy, dx + w, dy + h))
    if entry.get('rotated'):
        packed = packed.rotate(-90, expand=True)
    return packed
