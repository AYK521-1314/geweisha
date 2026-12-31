#!/usr/bin/env python3
"""M18 原创国风大厅主视觉生成（Agnes 免费模型，密钥仅走环境变量，提示词与响应不落盘）。

产物：src/android-build/hall_assets/hall_orig/art/*.webp + assets_manifest.json
清单仅记来源 URL、许可证、作者、SHA256、尺寸与提示词指纹，不记提示词正文与密钥。
合规：玄墨/朱砂红漆/青铜鎏金/玉青，戈戟·帷幕·竹简·云雷回纹；0 官方角色/卡面/LOGO/字体/文字。
"""
import hashlib
import io
import json
import os
import sys
import urllib.request
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / 'src' / 'android-build' / 'hall_assets' / 'hall_orig' / 'art'
BASE = 'https://api.agnes-ai.cn/v1/images/generations'
MODEL = 'agnes-image-2.5-flash'
SOURCE_URL = 'https://api.agnes-ai.cn/v1/images/generations (Agnes free tier)'
AUTHOR = 'Geweisha original art (generated via Agnes free model, project-commissioned, no third-party IP)'
LICENSE = 'Original work / CC0-1.0 dedication by project author'

STYLE = (
    'original Chinese ancient war-council interior key art, deep ink-black lacquer ground, '
    'cinnabar red lacquer drapery, antique bronze gilded accents, restrained celadon jade highlights, '
    'subtle cloud-and-thunder meander pattern, bamboo slip scroll motifs, bronze ge-halberd silhouettes, '
    'volumetric warm candle light with drifting dust motes, quiet museum-grade PBR material detail, '
    'cinematic wide composition, no people, no faces, no human figures, no text, no calligraphy, '
    'no letters, no logo, no emblem of any existing game, no UI, no frame, no watermark'
)

SCENES = {
    'hall_main': 'grand 16:9 war-council hall establishing view, half-drawn cinnabar silk curtains framing a dark lacquer war table with unmarked bamboo strategy slips, a tall bronze halberd in shadow, bronze censer smoke, generous dark negative space on the left for title overlay',
    'hall_curtain': 'close-up of layered cinnabar red lacquer silk curtain folds with fine gilded cloud-and-thunder border embroidery, soft volumetric side light, deep ink-black background',
    'hall_bamboo': 'arranged ancient blank bamboo slips bound with dark cord on a black lacquer tray, bronze corner fittings with celadon jade inlay, warm low-key light',
    'hall_halberd': 'close-up of an ornate ancient bronze ge-halberd blade and shaft resting diagonally against a dark painted screen, gilded geometric inlay, faint ember sparks',
    'ops_recruit': 'wide dark lacquer alcove with blank hanging parchment scrolls and a carved bronze sword rack, crimson silk banner blurred in background, no figures',
    'ops_event': 'dark ceremonial table with bronze lantern, celadon jade pendant and incense smoke, warm amber rim light, deep ink backdrop',
    'ops_rank': 'ancient bronze mirror and tiered stone steps fading into ink mist, subtle jade-green and gold glow, monumental quiet atmosphere',
    'ops_gift': 'lacquered wooden chest with bronze clasps and blank red silk ribbons on dark stone, candlelit, minimal composition',
    'panel_battle': 'dark war map table surface with unmarked wooden tokens and faint grid inlay, cinematic top-down angle, bronze and jade highlights',
    'panel_codex': 'rows of blank vertical scrolls in dark wooden cabinetry, bronze bookends, soft golden shaft of light through dust',
    'panel_download': 'bronze astrolabe-like circular relic and carved stone tablets on a dark table, subtle jade glow, quiet negative space',
    'bg_ink_mountain': 'minimal ink-wash mountain silhouette at night with faint bronze-gold horizon glow and drifting mist, wide panoramic negative space',
    'ornament_cloud': 'macro detail of antique bronze gilded cloud-and-thunder meander border on dark red lacquer, symmetrical corner motif, no text',
}


def gen(prompt, size):
    key = os.environ.get('AGNES_API_KEY')
    if not key:
        raise RuntimeError('AGNES_API_KEY 未设置')
    body = json.dumps({'model': MODEL, 'prompt': prompt, 'size': size, 'n': 1}).encode('utf-8')
    req = urllib.request.Request(BASE, data=body, headers={
        'Authorization': 'Bearer ' + key,
        'Content-Type': 'application/json',
    })
    with urllib.request.urlopen(req, timeout=240) as r:
        d = json.loads(r.read().decode('utf-8'))
    item = d['data'][0]
    url = item.get('url') or ''
    if url:
        with urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': 'Mozilla/5.0'}), timeout=240) as r:
            return r.read()
    if item.get('b64_json'):
        import base64
        return base64.b64decode(item['b64_json'])
    raise RuntimeError('端点未返回图片数据')


def main():
    names = [sys.argv[2]] if len(sys.argv) > 2 and sys.argv[1] == '--only' else list(SCENES)
    OUT.mkdir(parents=True, exist_ok=True)
    man_path = OUT / 'assets_manifest.json'
    manifest = json.loads(man_path.read_text(encoding='utf-8')) if man_path.is_file() else {
        'schema': 'M18-hall-orig-art-v1', 'model': MODEL, 'source_url': SOURCE_URL,
        'author': AUTHOR, 'license': LICENSE, 'items': {}
    }
    for name in names:
        scene = SCENES[name].replace('竹策略 slips', 'blank bamboo strategy slips')
        prompt = scene + '. ' + STYLE
        fp = hashlib.sha256(prompt.encode('utf-8')).hexdigest()
        data = gen(prompt, '1536x1024')
        im = Image.open(io.BytesIO(data)).convert('RGB')
        # 统一裁为 16:9 以适配横屏大厅
        target_ratio = 16 / 9
        w, h = im.size
        if w / h > target_ratio:
            nw = int(h * target_ratio)
            im = im.crop(((w - nw) // 2, 0, (w + nw) // 2, h))
        else:
            nh = int(w / target_ratio)
            im = im.crop((0, (h - nh) // 2, w, (h + nh) // 2))
        im = im.resize((1280, 720), Image.Resampling.LANCZOS)
        dest = OUT / (name + '.png')
        im.save(dest, 'PNG', optimize=True)
        raw = dest.read_bytes()
        manifest['items'][name] = {
            'file': 'hall_orig/art/' + dest.name,
            'source_url': SOURCE_URL, 'license': LICENSE, 'author': AUTHOR,
            'width': im.width, 'height': im.height, 'bytes': len(raw),
            'sha256': hashlib.sha256(raw).hexdigest(), 'prompt_sha256': fp,
            'compliance': 'original atmosphere art; no people, text, logo, UI or official assets',
        }
        print('OK', name, im.size, len(raw), 'B', manifest['items'][name]['sha256'][:16], flush=True)
    man_path.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')


if __name__ == '__main__':
    main()
