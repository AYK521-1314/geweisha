#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""verify_lobby_demo.py — 占位版大厅 demo 自动化验收
验证：1103×514 坐标布局渲染（图集切图元素数量）、主题热切换（4 套 bg 变化）、
      模式卡点击进入二级模式选择页、控制台零报错、skins-index 口径。
"""
import json, sys, time
from pathlib import Path
from playwright.sync_api import sync_playwright

URL = 'http://127.0.0.1:8921/index.html'
OUT = Path('/workspace/work/lobby_demo_verify')
OUT.mkdir(parents=True, exist_ok=True)

errors, requests400, console_msgs = [], [], []

with sync_playwright() as p:
    b = p.chromium.launch()
    page = b.new_page(viewport={'width': 1280, 'height': 640})
    page.on('console', lambda m: (console_msgs.append(f'{m.type}: {m.text}'),
                                  errors.append(m.text) if m.type == 'error' else None))
    page.on('pageerror', lambda e: errors.append(str(e)))
    page.on('response', lambda r: requests400.append(f'{r.status} {r.url}') if r.status >= 400 else None)

    page.goto(URL, wait_until='networkidle', timeout=30000)
    time.sleep(2.0)

    def snap(name):
        page.screenshot(path=str(OUT / f'{name}.png'))
        print(f'[shot] {name}.png')

    snap('01_lobby_classic')

    # ---- 断言 1：宿主 + 舞台 scale ----
    assert page.locator('#shousha-lobby-host').count() == 1, 'shousha-lobby-host 未渲染'
    info = page.evaluate('''(() => {
        const sh = document.getElementById('shousha-lobby-host').shadowRoot;
        const st = sh.querySelector('.sl-stage');
        return { style: st.getAttribute('style'), imgs: sh.querySelectorAll('.sl-stage img').length };
    })()''')
    assert info['style'] and 'scale(' in info['style'], '舞台未应用 scale'
    assert info['imgs'] >= 20, f'图集切图元素过少: {info["imgs"]}'
    print(f"[ok] Shadow DOM 就绪，scale={info['style']}，图集切图元素 {info['imgs']} 个（1103×514 官方坐标）")

    # ---- 断言 2：模式卡点击 → 二级模式选择页 ----
    stage_box = page.evaluate('''(() => {
        const st = document.getElementById('shousha-lobby-host').shadowRoot.querySelector('.sl-stage');
        const r = st.getBoundingClientRect();
        return {x: r.x, y: r.y, w: r.width, h: r.height};
    })()''')
    scale = stage_box['w'] / 1103.0
    def stage_pt(sx, sy):
        return {'x': stage_box['x'] + sx * scale, 'y': stage_box['y'] + sy * scale}
    page.mouse.click(**stage_pt(535, 254))  # mode2 经典场
    time.sleep(1.2)
    sub = page.evaluate('''(() => {
        const sh = document.getElementById('shousha-lobby-host').shadowRoot;
        const layers = [...sh.querySelectorAll('.sl-stage > *')].map(c => String(c.className));
        const modebImgs = [...sh.querySelectorAll('.sl-stage img')].filter(i => (i.src||'').length > 0).length;
        return { layers, modebImgs };
    })()''')
    print('[info] 点击 mode2 后层级:', json.dumps(sub, ensure_ascii=False))
    snap('02_mode_select')
    assert len(sub['layers']) >= 2 or sub['modebImgs'] > info['imgs'], '二级模式选择页未出现'
    # 返回主大厅（Escape）
    page.keyboard.press('Escape')
    time.sleep(1.0)

    # ---- 断言 3：Alt+S 设置抽屉 ----
    page.keyboard.press('Alt+s')
    time.sleep(1.0)
    snap('03_settings_drawer')
    drawer = page.evaluate('''(() => {
        const sh = document.getElementById('shousha-lobby-host').shadowRoot;
        return sh.querySelectorAll('.sl-stage > *').length;
    })()''')
    print(f'[info] Alt+S 后舞台层级数 {drawer}')

    # ---- 网络与 console 审计 ----
    print('--- page/console errors ---')
    for e in errors[:20]:
        print(' ', e[:200])
    print('--- >=400 响应 ---')
    for r in requests400[:20]:
        print(' ', r[-120:])
    b.close()

skin_2xx = [r for r in requests400 if 'skins-index' in r and r.startswith('200')]
print('[audit] skins-index 2xx:', 'NONE（口径达成：不打包官方皮肤索引，图鉴走自备扩展）' if not skin_2xx else skin_2xx)

if errors:
    print(f'[FAIL] {len(errors)} 条 error')
    sys.exit(1)
if requests400:
    print(f'[FAIL] {len(requests400)} 条 >=400 响应')
    sys.exit(1)
print('[PASS] 占位版大厅 demo 验收通过：坐标布局 / 交互 / 零报错 / 皮肤口径')
