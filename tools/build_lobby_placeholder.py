#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
build_lobby_placeholder.py — 「原创图集占位版」多功能大厅 demo 生成器

来源骨架：tangyeyu/shousha-ui-wumingsha（GPL-3.0，逐仓署名 tangyeyu）
产出目录：/workspace/work/geweisha-lobby-demo

核心思路（对应《开源多功能大厅检索与骨架复用方案》执行顺序第 1 条）：
  1. 代码模块（GPL-3.0，可复用可改造）原样拷贝 6 个 JS + 署名头注释；
  2. 资产（官方手杀还原图集，不可分发）一律不拷贝——改为按同名
     TexturePacker JSON 坐标**程序化生成原创灰块占位图**，坐标零改动，
     用于验证 1103×514 官方坐标系与全部交互；
  3. 皮肤典藏口径：不生成 assets/skins-index.json 与 assets/skins/，
     shoushaGallery.loadSkinsIndex() fetch 失败自动 .catch(()=>({})) 兜底，
     图鉴即只剩引擎/用户自备扩展来源。
"""
import json
import shutil
import subprocess
import sys
import colorsys
from pathlib import Path

from PIL import Image, ImageDraw

SRC = Path('/workspace/work/shousha-skeleton')
OUT = Path(sys.argv[sys.argv.index('--out') + 1] if '--out' in sys.argv else '/workspace/work/geweisha-lobby-demo')
LOBBY = SRC / 'assets/lobby'

# GPL-3.0 代码模块（复用改造）——逐仓署名 tangyeyu
CODE_MODULES = [
    'src/shousha/shoushaLobby.js',
    'src/shousha/shoushaGallery.js',
    'src/shousha/shoushaAudio.js',
    'src/shousha/shoushaLlmAI.js',
    'src/shousha/shoushaLlmAIEngine.js',
    'src/shousha/shoushaBanManager.js',
]

ATTRIB_HEADER = (
    '// 戈帷杀（geweisha）原创占位版复用 — 源码依据 GPL-3.0 改造自\n'
    '// tangyeyu/shousha-ui-wumingsha（https://github.com/tangyeyu/shousha-ui-wumingsha）\n'
    '// 本项目按 GPL-3.0 同以 GPL-3.0 开源并向原作者致谢；占位图集为本项目程序化原创生成，\n'
    '// 不含任何官方手杀还原素材。\n'
)

# 原创色板（玄墨 / 朱砂 / 鎏金 / 玉青 / 雾白 / 绀青 / 檀褐 / 竹月）
PALETTE = [
    (0x8C, 0x2A, 0x22),  # 朱砂
    (0xC8, 0xA4, 0x5C),  # 鎏金
    (0x6E, 0x9B, 0x8E),  # 玉青
    (0xE6, 0xDF, 0xD3),  # 雾白
    (0x2B, 0x3A, 0x55),  # 绀青
    (0x5C, 0x40, 0x33),  # 檀褐
    (0x7A, 0x9B, 0x76),  # 竹月
]
BASE_DARK = (0x14, 0x10, 0x0E)  # 玄墨底
THEME_TINT = {
    '经典主题': ((0x2B, 0x3A, 0x55), (0x14, 0x10, 0x0E)),   # 绀青→玄墨
    '至臻黑金': ((0x14, 0x10, 0x0E), (0xC8, 0xA4, 0x5C)),   # 玄墨→鎏金
    '龙腾万里': ((0x8C, 0x2A, 0x22), (0x5C, 0x40, 0x33)),   # 朱砂→檀褐
    '花朝月夕': ((0x6E, 0x9B, 0x8E), (0xE6, 0xDF, 0xD3)),   # 玉青→雾白
}


def frame_color(name: str):
    """按 frame 名稳定取色（哈希到色板 + 明度抖动）。"""
    h = sum(ord(c) * (i + 7) for i, c in enumerate(name)) % (len(PALETTE) * 3)
    r, g, b = PALETTE[h % len(PALETTE)]
    if h >= len(PALETTE):  # 每色 3 档明度
        hue, l, s = colorsys.rgb_to_hls(r / 255, g / 255, b / 255)
        l = min(0.92, max(0.18, l + (0.14 if h % 3 == 1 else -0.14)))
        r, g, b = colorsys.hls_to_rgb(hue, l, s)
        return (int(r * 255), int(g * 255), int(b * 255))
    return (r, g, b)


def gen_atlas_placeholder(json_path: Path, out_img: Path, label: str = ''):
    """按 TexturePacker JSON 的 frames 坐标画原创色块占位图（同尺寸、坐标零改动）。"""
    data = json.loads(json_path.read_text(encoding='utf-8'))
    meta = data.get('meta', {})
    w, h = meta.get('size', {}).get('w', 0), meta.get('size', {}).get('h', 0)
    if not w or not h:
        probe = Image.new('RGBA', (4, 4))
        # 无 meta 尺寸时用 frames 包络盒推算
        xs, ys = [], []
        for fr in data.get('frames', {}).values():
            f = fr.get('frame', fr)
            xs.append(f.get('x', 0) + f.get('w', 0))
            ys.append(f.get('y', 0) + f.get('h', 0))
        w, h = max(xs) or 4, max(ys) or 4
    img = Image.new('RGBA', (int(w), int(h)), (0, 0, 0, 0))
    dr = ImageDraw.Draw(img)
    frames = data.get('frames', {})
    for name, fr in frames.items():
        f = fr.get('frame', fr)
        x, y, fw, fh = int(f.get('x', 0)), int(f.get('y', 0)), int(f.get('w', 0)), int(f.get('h', 0))
        if fw <= 0 or fh <= 0:
            continue
        # rotated 帧在图集中以 (h,w) 存储——画布上仍按存储矩形画块
        if fr.get('rotated'):
            fw, fh = fh, fw
        c = frame_color(name)
        dr.rectangle([x, y, x + fw - 1, y + fh - 1], fill=c + (235,), outline=(0x14, 0x10, 0x0E, 255), width=1)
        # 大块画 frame 名，便于目视核对坐标
        if fw >= 56 and fh >= 18:
            dr.text((x + 3, y + 2), name[:22], fill=(0x14, 0x10, 0x0E, 255))
    out_img.parent.mkdir(parents=True, exist_ok=True)
    img.save(out_img, 'WEBP', quality=88)
    print(f'  [atlas] {label}: {out_img.relative_to(OUT)} ({w}x{h}, {len(frames)} frames)')


def gen_gradient_bg(out_img: Path, theme: str, size=(1334, 750), variant: int = 0):
    """原创渐变主题背景（每主题独立配色 + 简纹样）。"""
    c_top, c_bot = THEME_TINT[theme]
    w, hh = size
    img = Image.new('RGB', (w, hh))
    dr = ImageDraw.Draw(img)
    if variant == 1:  # bgs：横向渐变
        for x in range(w):
            t = x / max(1, w - 1)
            col = tuple(int(a + (b - a) * t) for a, b in zip(c_top, c_bot))
            dr.line([(x, 0), (x, hh)], fill=col)
    else:
        for y in range(hh):
            t = y / max(1, hh - 1)
            col = tuple(int(a + (b - a) * t) for a, b in zip(c_top, c_bot))
            dr.line([(0, y), (w, y)], fill=col)
    # 原创几何纹样：错位圆环
    accent = PALETTE[(len(theme) + variant) % len(PALETTE)]
    step = 128
    for iy in range(-1, hh // step + 2):
        for ix in range(-1, w // step + 2):
            cx, cy = ix * step + (step // 2 if iy % 2 else 0), iy * step + step // 2
            r0 = 34 + (ix + iy) % 3 * 6
            dr.ellipse([cx - r0, cy - r0, cx + r0, cy + r0], outline=accent, width=2)
    img.save(out_img, 'JPEG', quality=86)
    print(f'  [bg] {out_img.relative_to(OUT)} {w}x{hh}')


def gen_flat_placeholder(out_img: Path, size, label: str):
    """单图占位（avatar / kaizhan / taixu / modeb / modeb 系列等）。"""
    w, hh = size
    img = Image.new('RGBA', (w, hh), BASE_DARK + (255,))
    dr = ImageDraw.Draw(img)
    c = frame_color(label)
    pad = max(4, min(w, hh) // 10)
    dr.rounded_rectangle([pad, pad, w - pad - 1, hh - pad - 1], radius=min(w, hh) // 8, fill=c + (240,), outline=BASE_DARK + (255,), width=2)
    out_img.parent.mkdir(parents=True, exist_ok=True)
    img.save(out_img, 'WEBP', quality=88)
    print(f'  [flat] {out_img.relative_to(OUT)} {w}x{hh}')


def gen_silent_mp3s(out_dir: Path, names):
    """ffmpeg 生成 1s 静音 mp3（大厅 outgame/MidButton/Enter/TinyButton/Menu/PopUp/QuickStart）。"""
    out_dir.mkdir(parents=True, exist_ok=True)
    for n in names:
        dst = out_dir / f'{n}.mp3'
        subprocess.run(
            ['ffmpeg', '-loglevel', 'error', '-y', '-f', 'lavfi', '-i', 'anullsrc=r=44100:cl=stereo',
             '-t', '1', '-b:a', '32k', str(dst)],
            check=True, capture_output=True)
    print(f'  [audio] silent mp3 x{len(names)} -> {out_dir.relative_to(OUT)}')


def copy_code():
    for rel in CODE_MODULES:
        src = SRC / rel
        dst = OUT / rel
        dst.parent.mkdir(parents=True, exist_ok=True)
        text = src.read_text(encoding='utf-8')
        # 已带署名头则不重复注入
        if 'tangyeyu/shousha-ui-wumingsha' not in text.splitlines()[0]:
            lines = text.splitlines(keepends=True)
            # 保留原首行注释，署名头插在最前
            text = ATTRIB_HEADER + ''.join(lines)
        dst.write_text(text, encoding='utf-8')
        print(f'  [code] {rel} ({len(text)} bytes, GPL-3.0 attribution injected)')


def copy_atlas_json():
    """图集 JSON（纯坐标数据）原样拷贝，坐标零改动。"""
    n = 0
    for jf in list(LOBBY.glob('themes/*/*.json')) + list(LOBBY.glob('sprites/*.json')):
        dst = OUT / 'assets/lobby' / jf.relative_to(LOBBY)
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(jf, dst)
        n += 1
    print(f'  [json] atlas json x{n} (coordinates untouched)')


def write_shell():
    """demo 壳三件套：index.html（import map）+ noname-stub.js + main.js"""
    (OUT / 'index.html').write_text('''<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>戈帷杀 · 原创占位版多功能大厅 demo</title>
<script type="importmap">
{"imports":{"noname":"./noname-stub.js"}}
</script>
<style>
html, body { margin: 0; padding: 0; height: 100%; background: #14100E; overflow: hidden; }
#splash-root { position: absolute; inset: 0; }
</style>
</head>
<body>
<div id="splash-root"></div>
<script type="module" src="./main.js"></script>
</body>
</html>
''', encoding='utf-8')
    (OUT / 'noname-stub.js').write_text('''// noname-stub.js — 「原创占位版大厅 demo」的 noname 引擎桩
// 仅提供 shousha 骨架启动页 / 图鉴 / 禁用管理 / 音频所需的最小 API 面，
// 让 GPL-3.0 大厅代码脱离无名杀引擎在纯浏览器环境渲染。
function makeFallback(name = 'noname-stub') {
	const fn = function (...args) {
		console.debug(`[${name}] fallback call`, args.length, 'args');
		return fn;
	};
	return new Proxy(fn, {
		get(target, prop) {
			if (prop === Symbol.toPrimitive) return () => '';
			if (prop === 'toString') return () => `[${name}]`;
			if (prop === 'then') return undefined; // 防止被当 thenable
			if (!(prop in target)) target[prop] = makeFallback(`${name}.${String(prop)}`);
			return target[prop];
		},
		apply(target, thisArg, args) {
			console.debug(`[${name}] fallback call`, args.length, 'args');
			return target;
		},
	});
}

export const lib = makeFallback('lib');
lib.assetURL = './';
lib.configprefix = '';
lib.layoutfixed = [];
lib.onloadSplashes = [];
lib.mode = {};
lib.imported = { character: {} };
lib.config = {
	layout: 'default',
	all: { characters: [] },
	characters: [],
	banned: [],
};

export const game = makeFallback('game');
game.documentZoom = 1;
game.layout = 'default';
game.saveConfig = function (key, val, mode) {
	try {
		if (mode !== undefined) {
			(lib.config[mode] ??= {});
			lib.config[mode][key] = val;
		} else {
			lib.config[key] = val;
		}
	} catch { /* 忽略 */ }
	console.debug('[game.saveConfig]', key, mode ?? '(global)');
};
game.reload = function () {
	console.log('[game.reload] demo stub — no engine reload');
};

export const ui = makeFallback('ui');
ui.css = { layout: null };

export const get = makeFallback('get');
export const _status = makeFallback('_status');

export default { lib, game, ui, get, _status };
''', encoding='utf-8')
    (OUT / 'main.js').write_text('''// main.js — 占位版大厅 demo 入口
// window.decadeUIPath 让 getLobbyBase() 指向 demo 树内的 assets/lobby/
window.decadeUIPath = './';

import { lib } from './noname-stub.js';
import { registerShoushaLobbySplash, LOBBY_SPLASH_ID } from './src/shousha/shoushaLobby.js';

registerShoushaLobbySplash();
const splash = lib.onloadSplashes.find(s => s && s.id === LOBBY_SPLASH_ID);
if (!splash) {
	document.body.textContent = '[demo] 注册手杀大厅启动页失败';
	throw new Error('registerShoushaLobbySplash failed');
}

const node = document.getElementById('splash-root');
const resolve = mode => {
	// 真实引擎中此处将切换到对应游戏模式；demo 仅记录
	console.log('[demo] splash resolve mode =', mode);
};

try {
	await splash.init(node, resolve);
	console.log('[demo] lobby inited');
} catch (err) {
	console.error('[demo] init failed', err);
	document.title = '[demo] init failed: ' + err.message;
}
''', encoding='utf-8')
    print('  [shell] index.html + noname-stub.js + main.js')


def main():
    if OUT.exists():
        shutil.rmtree(OUT)
    OUT.mkdir(parents=True)
    print('== 1/5 code modules (GPL-3.0, attributed to tangyeyu) ==')
    copy_code()
    print('== 2/5 atlas json (coordinates untouched) ==')
    copy_atlas_json()
    print('== 3/5 original placeholder atlases ==')
    # 主题 ui 图集 + 背景
    for th in ['经典主题', '至臻黑金', '龙腾万里', '花朝月夕']:
        gen_atlas_placeholder(LOBBY / f'themes/{th}/ui.json', OUT / f'assets/lobby/themes/{th}/ui.webp', f'theme:{th}')
        gen_gradient_bg(OUT / f'assets/lobby/themes/{th}/bg.jpg', th)
        gen_gradient_bg(OUT / f'assets/lobby/themes/{th}/bgs.jpg', th, variant=1)
    # sprites 图集
    for key in ['mode', 'vip', 'light', 'btn', 'menu', 'jj']:
        gen_atlas_placeholder(LOBBY / f'sprites/{key}.json', OUT / f'assets/lobby/sprites/{key}.webp', f'sprite:{key}')
    gen_flat_placeholder(OUT / 'assets/lobby/sprites/avatar.webp', (88, 88), 'avatar88')
    gen_flat_placeholder(OUT / 'assets/lobby/sprites/kaizhan.webp', (1043, 1043), 'kaizhan')
    gen_flat_placeholder(OUT / 'assets/lobby/sprites/taixu.webp', (124, 286), 'taixu')
    for name, size in [('identity', (950, 555)), ('doudizhu', (1070, 660)), ('versus', (950, 555)), ('shilian', (869, 321))]:
        gen_flat_placeholder(OUT / f'assets/lobby/modeb/{name}.webp', size, f'modeb_{name}')
    print('== 4/5 silent audio ==')
    gen_silent_mp3s(OUT / 'assets/lobby/audio', ['outgame', 'MidButton', 'Enter', 'TinyButton', 'Menu', 'PopUp', 'QuickStart'])
    print('== 4b/5 demo shell ==')
    write_shell()
    print('== 5/5 compliance: NOT bundling skins-index.json / assets/skins/ / image/ / official UI ==')
    residue = [p for p in OUT.rglob('*') if p.is_file() and ('skins' in p.name or 'skins-index' in str(p.relative_to(OUT)))]
    print(f'  skin residue check: {"CLEAN" if not residue else residue}')
    total = sum(p.stat().st_size for p in OUT.rglob('*') if p.is_file())
    print(f'== done: {OUT}, total {total/1024/1024:.1f} MiB ==')


if __name__ == '__main__':
    main()
