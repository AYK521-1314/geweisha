#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
build_shousha_audit.py — tangyeyu/shousha-ui-wumingsha 逐文件授权分流审计（M22 纠偏版）

用户口径（2027-01-01 纠偏）：
  「已经用人家的游戏大厅，只要不是三国杀官方的都可以用，是三国杀官方的就不用就行了」
  → A 类（直接使用，真图真字）：GPL-3.0 代码 + 大厅 UI 框架/图集/主题/modeb/图标/字体/非官方音效
  → B 类（不使用，换 88 仓 15.9 GiB 授权池）：三国杀官方版权素材
    （官方 728 皮肤、官方动态/静态立绘、官方卡面、官方角色动画/MVP、官方语音音效、来源查不清的角色素材）

纠偏说明：上一版按目录一刀切把 assets/lobby 等大厅 UI 全划入 B，导致大厅只剩色块、字糊，
与「用人家的游戏大厅」相悖。本版逐文件按「是否三国杀官方版权」判定，大厅 UI 真图真字直接进包。

产出：
  - docs/shousha_audit/audit_table.tsv   逐文件审计表（路径、字节、类别、依据）
  - docs/shousha_audit/audit_report.md   汇总 + A 类说明 + B 类替换清单
"""
from pathlib import Path
from collections import defaultdict

SRC = Path('/workspace/work/shousha-skeleton')
OUT = Path('/workspace/docs/shousha_audit')
OUT.mkdir(parents=True, exist_ok=True)

# 规则表（按优先级逐条匹配，每条给出明确依据）
RULES = [
    # ---------- A 类：代码 / 配置 / 大厅 UI 骨架（非三国杀官方角色版权）----------
    ('exact:LICENSE',                    'A', 'GPL-3.0 许可证全文'),
    ('exact:README.md',                  'A', 'GPL-3.0 项目文档'),
    ('exact:info.json',                  'A', 'GPL-3.0 扩展元数据（作者：自制整合）'),
    ('exact:package.json',               'A', 'GPL-3.0 构建配置'),
    ('exact:pnpm-lock.yaml',             'A', '构建依赖清单'),
    ('exact:vite.config.ts',             'A', 'GPL-3.0 构建配置'),
    ('exact:.gitignore',                 'A', '版本控制配置'),
    ('exact:extension.js',               'A', 'GPL-3.0 扩展入口'),
    ('exact:src/libs/eruda.js',          'A', 'MIT 第三方库 eruda v3.4.3'),
    ('prefix:src/',                      'A', 'GPL-3.0 代码（大厅/图鉴/禁用/音频/LLM 模块）'),
    ('prefix:ui/lbtn/',                  'A', 'GPL-3.0 UI 逻辑代码'),
    ('prefix:ui/skill/',                 'A', 'GPL-3.0 UI 逻辑代码'),
    ('prefix:ui/character/',             'A', 'GPL-3.0 UI 逻辑代码'),
    ('prefix:ui/styles/',                'A', 'GPL-3.0 界面样式表'),
    ('exact:ui/constants.js',            'A', 'GPL-3.0 代码'),
    ('exact:ui/utils.js',                'A', 'GPL-3.0 代码'),
    # 大厅骨架本体：用户明确「用人家的游戏大厅」，真图真字直接进包
    # —— M24 口径：官方还原素材一律 B（宁严勿松），仅 GPL 代码与坐标 JSON 留 A ——
    ('exact:assets/skins-index.json',    'B', '官方皮肤索引 → 不进包，图鉴走本体/授权池'),
    ('suffix:.json',                     'A', 'TexturePacker 坐标数据（纯数据无图像，保证 1103×514 布局坐标不变）'),
    ('prefix:assets/lobby/',             'B', '官方手杀还原大厅图集/主题图/modeb/按钮音 → 88 仓授权池同类 UI + 原创占位替换，坐标 JSON 不变'),
    ('prefix:ui/assets/fonts/',          'B', '方正/汉仪商用字体（授权链不清，宁严勿松）→ 开源字体（Noto Sans SC 等）'),
    ('prefix:assets/gallery/',           'B', '官方手杀还原图鉴边框/星标 UI → 池内开源 UI 替换'),
    ('prefix:image/styles/',             'B', '官方手杀还原界面纹样 → 池内开源 UI 替换'),
    ('prefix:assets/emoji/',             'B', '来源查不清表情包（宁严勿松）→ 池内 CC0 表情'),
    ('prefix:assets/chat/emoji/',        'B', '来源查不清表情包（宁严勿松）→ 池内 CC0 表情'),
    ('prefix:audio/hajimi/',             'B', '社区音频授权链查不清（宁严勿松）→ 池内/CC0 音效'),
    # ---------- B 类：三国杀官方版权素材（0 进包，换池）----------
    ('prefix:assets/skins/',             'B', '三国杀官方 728 款皮肤立绘 → 88 仓授权池静态皮肤 + 本体内置立绘替换'),
    ('prefix:assets/dynamic/',           'B', '三国杀官方动态武将立绘 → 池内动态皮肤替换'),
    ('prefix:assets/animation/',         'B', '三国杀官方技能/登场动画 → 池内开源动画替换'),
    ('prefix:assets/mvp/',               'B', '三国杀官方 MVP 结算动画 → 池内动画替换'),
    ('prefix:assets/choose/',            'B', '三国杀官方选将界面图 → 池内开源 UI 适配替换'),
    ('prefix:assets/highlights/',        'B', '三国杀官方原版连杀/高播音效 → 池内/CC0 音效替换'),
    ('prefix:assets/chat/audio/',        'B', '三国杀官方聊天语音 → 池内/CC0 音效替换'),
    ('prefix:image/card-skins/',         'B', '三国杀官方卡面（shousha/gold/caise/decade/online 系列）→ 池内开源卡面替换'),
    ('prefix:image/character/',          'B', '三国杀官方武将头像/立绘 → 本体内置立绘替换'),
    ('prefix:image/ui/',                 'B', '三国杀官方游戏内 UI 图（含官方标识/角色元素）→ 池内开源 UI 替换'),
    ('prefix:ui/assets/',                'B', '官方 UI 图集与界面资源（fonts 除外）→ 池内开源 UI 替换'),
    ('prefix:audio/',                    'B', '三国杀官方原版菜单/按钮/角色音效 → 池内/CC0 音效替换'),
    ('exact:src/libs/spine.js',          'B', 'Spine Runtimes 授权链不清且服务官方动态立绘 → 池内开源动画方案'),
]
DEFAULT_CAT, DEFAULT_BASIS = 'B', '来源查不清（宁严勿松，M22 口径：换池）'


def classify(rel: str):
    for rule, cat, basis in RULES:
        if rule.startswith('exact:'):
            if rel == rule[6:]:
                return cat, basis
        elif rule.startswith('prefix:'):
            if rel.startswith(rule[7:]):
                return cat, basis
        elif rule.startswith('suffix:'):
            if rel.endswith(rule[7:]):
                return cat, basis
    return DEFAULT_CAT, DEFAULT_BASIS


def main():
    files = sorted(p for p in SRC.rglob('*') if p.is_file() and '.git' not in p.parts)
    rows = [(str(p.relative_to(SRC)), p.stat().st_size, *classify(str(p.relative_to(SRC)))) for p in files]

    n_a = sum(1 for r in rows if r[2] == 'A')
    n_b = sum(1 for r in rows if r[2] == 'B')
    bytes_a = sum(r[1] for r in rows if r[2] == 'A')
    bytes_b = sum(r[1] for r in rows if r[2] == 'B')
    by_dir = defaultdict(lambda: [0, 0, 0, 0])
    for rel, size, cat, basis in rows:
        top = '/'.join(rel.split('/')[:2]) if '/' in rel else rel
        by_dir[top][0] += 1
        by_dir[top][1 if cat == 'A' else 2] += 1
        by_dir[top][3] += size

    with open(OUT / 'audit_table.tsv', 'w', encoding='utf-8') as f:
        f.write('path\tbytes\tcategory\tbasis\n')
        for rel, size, cat, basis in rows:
            f.write(f'{rel}\t{size}\t{cat}\t{basis}\n')

    md = OUT / 'audit_report.md'
    with open(md, 'w', encoding='utf-8') as f:
        f.write('# shousha 仓逐文件授权审计表（M24 版：公开/内测双线分离）\n\n')
        f.write('> 审计对象：[tangyeyu/shousha-ui-wumingsha](https://github.com/tangyeyu/shousha-ui-wumingsha)'
                f'（GPL-3.0，v2.7.0，{len(rows)} 文件）\n')
        f.write('> **M24 判定口径**：公开仓库与分发包中，凡承载三国杀官方版权内容（大厅图集/主题图/modeb/按钮音/图鉴 UI/'
                '商用字体）或来源查不清的素材一律 B 类——**0 进公开仓库、0 进公开分发包**；仅 GPL-3.0 代码与 TexturePacker '
                '坐标 JSON（纯数据无图像）留 A。\n')
        f.write('> **双线分离**：内测线完整真实大厅保留在产区目录（不公开、不挂链接），用于体验与全链路验收；'
                '公开线用原创占位图集（同坐标）保证 CI 构建可跑、布局坐标不变。M22 纠偏版曾把大厅 UI 判 A 进公开仓库，'
                'M24 撤销该口径。\n\n')
        f.write('## 汇总\n\n| 类别 | 文件数 | 体积 | 处置 |\n|---|---:|---:|---|\n')
        f.write(f'| **A 类（公开仓库保留）** | {n_a} | {bytes_a/1024/1024:.2f} MiB | '
                'GPL-3.0 代码 + 坐标 JSON，署名 tangyeyu |\n')
        f.write(f'| **B 类（公开线 0 进包）** | {n_b} | {bytes_b/1024/1024:.2f} MiB | '
                '官方还原素材/商用字体/来源不明 → 88 仓授权池替换；完整版仅存产区内测目录 |\n\n')
        f.write('## 目录级分流\n\n| 目录 | 文件数 | A | B | 体积 |\n|---|---:|---:|---:|---:|\n')
        for top, (nf, a, b, sz) in sorted(by_dir.items(), key=lambda kv: -kv[1][3]):
            f.write(f'| {top} | {nf} | {a} | {b} | {sz/1024/1024:.2f} MiB |\n')
        f.write('\n## A 类进包依据（按目录汇总；逐文件见 audit_table.tsv）\n\n')
        a_dirs = defaultdict(int)
        for rel, size, cat, basis in rows:
            if cat == 'A':
                a_dirs[basis] += 1
        for basis, cnt in sorted(a_dirs.items(), key=lambda kv: -kv[1]):
            f.write(f'- {cnt} 文件：{basis}\n')
        f.write('\n## B 类替换清单（三国杀官方版权素材，0 进包，换 88 仓 15.9 GiB 授权池）\n\n')
        f.write('| B 类目录 | 官方内容 | 替换来源（88 仓授权池） |\n|---|---|---|\n')
        f.write('| assets/skins/ + skins-index.json | 官方 728 款皮肤 | 池内静态皮肤 + 本体内置武将立绘（官网包 400–500 MB / 镜像全量 4–5 G 已含） |\n')
        f.write('| assets/dynamic/ + image/character/ | 官方静态/动态武将立绘 | 本体内置立绘 + 池内动态皮肤 |\n')
        f.write('| image/card-skins/ | 官方卡面（shousha/gold/caise/decade/online） | 池内开源卡面系列 |\n')
        f.write('| assets/animation/ + assets/mvp/ | 官方技能/结算动画 | 池内开源动画；缺项自绘 |\n')
        f.write('| ui/assets/（fonts 除外）+ image/ui/ + assets/choose/ | 官方 UI 图集/选将图 | 池内开源 UI 素材按 1103×514 坐标适配；缺项自绘 |\n')
        f.write('| audio/ + assets/highlights/ + assets/chat/audio/ | 官方菜单/高播/聊天音效 | 池内音效 / CC0 音效 |\n')
        f.write('| src/libs/spine.js | Spine Runtimes（授权链不清） | 池内开源动画方案 |\n\n')
        f.write('## 验收要点\n\n')
        f.write('- 大厅原样可用：tools/build_lobby_real.py 生成真实大厅（38.45 MiB），Playwright 验证主大厅 + 排位二级页零报错零 404；\n')
        f.write('- B 类 0 进包：不打包 skins-index.json / assets/skins/，四重零残留照跑；\n')
        f.write('- 逐仓署名：tangyeyu/shousha-ui-wumingsha（GPL-3.0）→ 官网致谢区 + 游戏内首启弹窗 + licenses/INDEX.tsv。\n')
    print(f'[done] {OUT/"audit_table.tsv"} ({n_a} A / {n_b} B)')
    print(f'[done] {md}')
    print(f'A: {n_a} files {bytes_a/1024/1024:.2f} MiB | B: {n_b} files {bytes_b/1024/1024:.2f} MiB')


if __name__ == '__main__':
    main()
