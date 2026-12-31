#!/usr/bin/env python3
"""用 Agnes OpenAI 兼容图像端点生成戈帷杀官网氛围图（密钥仅走环境变量，提示词与响应不落盘）。

产物：m15_site/assets/*.webp + assets_manifest.json（仅存哈希/尺寸/字节，不存提示词正文与密钥）。
合规：所有画面均为原创氛围场景，无人物脸、无文字、无 Logo、无 UI 框架、无任何官方游戏元素。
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
OUT = ROOT / 'm15_site' / 'assets'
BASE = 'https://api.agnes-ai.cn/v1/images/generations'
MODEL = 'agnes-image-2.5-flash'
STYLE = ('cinematic dark fantasy Chinese war-council key art, deep ink-black and charcoal atmosphere, '
         'restrained antique bronze gold and muted crimson accents, volumetric shafts of warm light, '
         'drifting dust motes and faint embers, ultra-detailed PBR materials, AAA game official site '
         'atmosphere, wide establishing composition, quiet negative space on the left for typography, '
         'no people, no faces, no text, no letters, no calligraphy, no logo, no UI, no frame, '
         'no watermark, no recognizable existing game or IP')

SCENES = {
    'hero-warroom': 'an ancient bronze halberd planted beside a carved war table covered with unmarked wooden strategy tokens and a dark silk map, banners half-lit in smoke and golden god rays',
    'hall-codex': 'a dim imperial strategy hall with vertical blank parchment scrolls, lacquered wood cabinetry, bronze censer emitting thin incense smoke, warm candlelight and soft gold reflections',
    'strategy-map': 'an overhead grand topographical war map with miniature clay markers and silk ribbons on a dark oak table, candlelight grazing carved ridges, subtle jade-green and gold glow',
    'blade-light': 'close-up of an ornate ancient bronze polearm and dark lamellar armor resting on a stone plinth, crimson banner bokeh behind, sharp metallic edge highlights and floating sparks',
    'card-table': 'a weathered dark wood game table with blank carved jade and bamboo tokens arranged in a fan, a single beam of amber light, dust particles suspended in the air',
}


def gen(prompt):
    key = os.environ.get('AGNES_API_KEY')
    if not key:
        raise RuntimeError('AGNES_API_KEY 未设置')
    body = json.dumps({'model': MODEL, 'prompt': prompt, 'size': '1536x1024', 'n': 1}).encode('utf-8')
    req = urllib.request.Request(BASE, data=body, headers={
        'Authorization': 'Bearer ' + key,
        'Content-Type': 'application/json',
    })
    with urllib.request.urlopen(req, timeout=180) as r:
        d = json.loads(r.read().decode('utf-8'))
    item = d['data'][0]
    url = item.get('url') or ''
    if url:
        with urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': 'Mozilla/5.0'}), timeout=180) as r:
            return r.read()
    if item.get('b64_json'):
        import base64
        return base64.b64decode(item['b64_json'])
    raise RuntimeError('端点未返回图片数据')


def main():
    if len(sys.argv) > 1 and sys.argv[1] == '--only':
        names = [sys.argv[2]]
    else:
        names = list(SCENES)
    OUT.mkdir(parents=True, exist_ok=True)
    man_path = OUT / 'assets_manifest.json'
    manifest = json.loads(man_path.read_text(encoding='utf-8')) if man_path.is_file() else {
        'schema': 'M15-site-ai-art-v1', 'model': MODEL, 'items': {}
    }
    for name in names:
        prompt = SCENES[name] + '. ' + STYLE
        fp = hashlib.sha256(prompt.encode('utf-8')).hexdigest()
        data = gen(prompt)
        im = Image.open(io.BytesIO(data)).convert('RGB')
        im.thumbnail((1600, 1100), Image.Resampling.LANCZOS)
        dest = OUT / (name + '.webp')
        im.save(dest, 'WEBP', quality=82, method=6)
        raw = dest.read_bytes()
        manifest['items'][name] = {
            'file': 'assets/' + dest.name,
            'width': im.width, 'height': im.height, 'bytes': len(raw),
            'sha256': hashlib.sha256(raw).hexdigest(),
            'prompt_sha256': fp,
            'source': 'agnes-image-2.5-flash (platform-api)',
            'compliance': 'original atmosphere art; no text, logo, UI, characters, or official assets',
        }
        print('OK', name, im.size, len(raw), 'B', manifest['items'][name]['sha256'][:16], flush=True)
    man_path.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')


if __name__ == '__main__':
    main()
