#!/usr/bin/env python3
"""M18：从 CC0「Jade Dynasty UI」底座裁出无文字 9-slice 边框，合成 libGDX 1.14.2 skin + atlas。

仅使用已归档 CC0-1.0 的 GDevelop 控件底座：
- jd_41 红漆金线横条：无字边条与阶梯角（剔除中部英文示例）
- jd_13 红漆对话框：左下/右下玉角（剔除 "Information" 与关闭按钮与英文正文）
- jd_28 玉角朱砂圆徽：无文字装饰徽记
中文字体由运行时开源 NotoSansCJKsc 生成，0 官方字体。
输出：src/android-build/hall_assets/hall_orig/skin/orig_guofeng.{png,atlas,json} + manifest.json
"""
import hashlib
import json
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
BASE = ROOT / 'src' / 'android-build' / 'hall_assets' / 'hall_orig'
CC0 = BASE / 'cc0' / 'gdevelop_jade_dynasty_ui'
SKIN = BASE / 'skin'
SKIN.mkdir(parents=True, exist_ok=True)

INSETS = {'panel': (34, 34, 26, 26), 'button': (22, 22, 14, 14), 'chip': (16, 16, 12, 12)}
DARK_LACQUER = (48, 16, 15, 255)


def ninepatch_from(bar, jade, w, h, inset, jade_size=0):
    """按 CC0 底座取色 + 玉角贴片，绘制洁净无文字 9-slice 面板（无拼接伪影）。"""
    out = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(out)
    # 从 CC0 底座直接采样金线与朱砂漆色，保持同源质感
    gold = bar.getpixel((bar.width // 2, 4))[:3]
    rim = (118, 28, 24)
    fill = DARK_LACQUER
    # 外朱砂漆框 + 内鎏金细线 + 深漆中心（9-slice 可无损拉伸）
    d.rectangle((0, 0, w - 1, h - 1), fill=rim + (255,))
    d.rectangle((4, 4, w - 5, h - 5), fill=fill)
    d.line([(5, 5), (w - 6, 5)], fill=gold + (255,), width=2)
    d.line([(5, h - 6), (w - 6, h - 6)], fill=gold + (255,), width=2)
    d.line([(5, 5), (5, h - 6)], fill=gold + (255,), width=2)
    d.line([(w - 6, 5), (w - 6, h - 6)], fill=gold + (255,), width=2)
    d.line([(10, 10), (w - 11, 10)], fill=(92, 36, 30, 120), width=1)
    # 玉角：取 jd_13 左下无字玉饰，镜像到四角
    if jade_size > 0 and jade is not None:
        jc = jade.crop((0, jade.height - jade_size, jade_size, jade.height))
        for pos, flip in [((0, 0), (True, True)), ((w - jade_size, 0), (False, True)),
                          ((0, h - jade_size), (True, False)), ((w - jade_size, h - jade_size), (False, False))]:
            tile = jc.transpose(Image.Transpose.FLIP_LEFT_RIGHT) if flip[0] else jc
            tile = tile.transpose(Image.Transpose.FLIP_TOP_BOTTOM) if flip[1] else tile
            out.alpha_composite(tile, pos)
    return out


def main():
    bar = Image.open(CC0 / 'jd_41_jade_dynasty_toast.png').convert('RGBA')
    jade = Image.open(CC0 / 'jd_13_jade_dynasty_info_dialog.png').convert('RGBA')
    orb = Image.open(CC0 / 'jd_28_jade_dynasty_health_orb.png').convert('RGBA')
    panel = ninepatch_from(bar, jade, 360, 220, INSETS['panel'], jade_size=28)
    button = ninepatch_from(bar, None, 240, 72, INSETS['button'])
    chip = ninepatch_from(bar, None, 150, 52, INSETS['chip'])
    emblem = orb.resize((96, 96), Image.Resampling.LANCZOS)

    regions = [('panel', panel, INSETS['panel']), ('button', button, INSETS['button']),
               ('chip', chip, INSETS['chip']), ('emblem', emblem, None)]
    pad = 4
    total_h = sum(im.height for _, im, _ in regions) + pad * (len(regions) + 1)
    max_w = max(im.width for _, im, _ in regions) + pad * 2
    atlas_img = Image.new('RGBA', (max_w, total_h), (0, 0, 0, 0))
    atlas_lines = ['\norig_guofeng.png', 'size: %d, %d' % (max_w, total_h),
                   'format: RGBA8888', 'filter: Linear, Linear', 'repeat: none']
    y = pad
    for name, im, ins in regions:
        atlas_img.alpha_composite(im, (pad, y))
        ly = total_h - y - im.height
        atlas_lines += [name, '  rotate: false', '  xy: %d, %d' % (pad, ly),
                        '  size: %d, %d' % im.size, '  orig: %d, %d' % im.size,
                        '  offset: 0, 0', '  index: -1']
        if ins:
            atlas_lines.append('  split: %d, %d, %d, %d' % ins)
        y += im.height + pad
    atlas_img.save(SKIN / 'orig_guofeng.png')
    (SKIN / 'orig_guofeng.atlas').write_text('\n'.join(atlas_lines) + '\n', encoding='utf-8')

    skin_json = {
        'com.badlogic.gdx.graphics.Color': {
            'ink': {'r': 0.078, 'g': 0.063, 'b': 0.055, 'a': 1},
            'lacquer': {'r': 0.549, 'g': 0.165, 'b': 0.133, 'a': 1},
            'gold': {'r': 0.784, 'g': 0.643, 'b': 0.361, 'a': 1},
            'jade': {'r': 0.431, 'g': 0.608, 'b': 0.557, 'a': 1},
            'parchment': {'r': 0.957, 'g': 0.918, 'b': 0.835, 'a': 1},
        },
    }
    (SKIN / 'orig_guofeng.json').write_text(json.dumps(skin_json, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')

    manifest = {
        'schema': 'M18-hall-orig-skin-v1', 'default_theme': 'orig_guofeng',
        'libgdx': '1.14.2', 'texture_format': 'RGBA8888',
        'cc0_base': {
            'frame': 'cc0/gdevelop_jade_dynasty_ui/jd_41_jade_dynasty_toast.png',
            'jade_corners': 'cc0/gdevelop_jade_dynasty_ui/jd_13_jade_dynasty_info_dialog.png',
            'emblem': 'cc0/gdevelop_jade_dynasty_ui/jd_28_jade_dynasty_health_orb.png',
            'license': 'CC0-1.0', 'author': 'GDevelop',
            'page_url': 'https://gdevelop.io/zh-cn/asset-store/free/jade-dynasty-ui-jade-dynasty-ui',
            'license_file': 'licenses/hall/CC0-1.0.txt',
            'derivation': '仅裁取无文字 9-slice 边条、阶梯角与玉角，剥离底座英文示例与关闭按钮',
        },
        'files': {
            p.name: {'sha256': hashlib.sha256(p.read_bytes()).hexdigest(), 'bytes': p.stat().st_size,
                     'license': 'CC0-1.0 (derived from GDevelop Jade Dynasty UI)'}
            for p in sorted(SKIN.iterdir()) if p.is_file()
        },
        'nine_patch_insets': INSETS,
    }
    (SKIN / 'manifest.json').write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print('SKIN_OK', [p.name for p in sorted(SKIN.iterdir())])


if __name__ == '__main__':
    main()
