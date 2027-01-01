#!/usr/bin/env python3
"""M24 A' 类替换图台账登记：登记公开位占位图/AI 重绘图的 SHA256、尺寸与来源。

用法：
  python3 tools/register_redraws.py                     # 扫描公开位，登记未登记或已变更的文件（默认 A'-placeholder）
  python3 tools/register_redraws.py --model agnes-image-2.5-flash   # 标记新登记项为 A'-ai-redraw
  python3 tools/register_redraws.py --only assets/lobby/sprites/mode.webp --model ...
"""
import argparse
import hashlib
import json
import sys
from datetime import datetime, timezone
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
PUBLIC = ROOT / 'src/android-build/hall_assets/shousha_lobby'
INTERNAL = ROOT / 'work/产区/shousha_lobby_内测完整版'
MANIFEST = ROOT / 'docs/shousha_audit/redraw_manifest.json'
BANNED_EXT = {'.webp', '.jpg', '.jpeg', '.png', '.mp3', '.ogg', '.wav',
              '.ttf', '.otf', '.woff', '.woff2'}


def sha(p: Path) -> str:
    return hashlib.sha256(p.read_bytes()).hexdigest()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--model', default='', help='重绘模型名；给出则登记为 A\'-ai-redraw，否则 A\'-placeholder')
    ap.add_argument('--only', default='', help='仅登记指定相对路径')
    args = ap.parse_args()

    official = {sha(p) for p in INTERNAL.rglob('*')
                if p.is_file() and p.suffix.lower() in BANNED_EXT} if INTERNAL.is_dir() else set()

    man = json.loads(MANIFEST.read_text(encoding='utf-8')) if MANIFEST.is_file() else {
        'schema': 'geweisha-m24-redraw-v1',
        'note': 'A\' 类替换图台账：同名同坐标替换，字节与官方原生不同；来源标注「AI重绘/原创占位，非官方素材」',
        'items': {},
    }
    items = man['items']
    added = updated = 0
    for p in sorted(PUBLIC.rglob('*')):
        if not p.is_file() or p.suffix.lower() not in BANNED_EXT:
            continue
        rel = p.relative_to(PUBLIC).as_posix()
        if args.only and rel != args.only:
            continue
        h = sha(p)
        if h in official:
            print('REFUSE 官方原生指纹，禁止登记为 A\' 类:', rel, file=sys.stderr)
            return 1
        old = items.get(rel)
        if old and old.get('sha256') == h:
            continue
        info = {
            'file': 'src/android-build/hall_assets/shousha_lobby/' + rel,
            'sha256': h,
            'bytes': p.stat().st_size,
            'category': "A'-ai-redraw" if args.model or (old and old.get('category') == "A'-ai-redraw") else "A'-placeholder",
            'source': ('AI 重绘（参考图：官方 UI），非官方素材' if (args.model or (old and old.get('category') == "A'-ai-redraw"))
                       else '原创占位图/静音音频，非官方素材'),
            'model': args.model or (old.get('model', '') if old else ''),
            'registered_at': datetime.now(timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ'),
        }
        if p.suffix.lower() not in {'.mp3', '.ogg', '.wav'}:
            try:
                info['width'], info['height'] = Image.open(p).size
            except Exception:
                pass
        items[rel] = info
        if old:
            updated += 1
        else:
            added += 1

    MANIFEST.parent.mkdir(parents=True, exist_ok=True)
    MANIFEST.write_text(json.dumps(man, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print(f'[A\' 台账] 新增 {added} / 更新 {updated} / 合计 {len(items)} -> {MANIFEST}')
    return 0


if __name__ == '__main__':
    sys.exit(main())
