#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
build_shousha_audit.py — tangyeyu/shousha-ui-wumingsha 逐文件授权分流审计（M22）

口径（M22 再修正版指示词）：
  A 类＝直接使用：GPL-3.0 代码（大厅框架/布局/二级页/段位/将池开关/主题/图鉴框架）
        + 仓库内非官方素材（作者自制/社区授权/CC0）
  B 类＝不使用，换成 88 仓 15.9 GiB 授权池：官方手杀素材（图集/728 皮肤/立绘/字体/音效）
        + 来源查不清的文件（查不清一律 B，宁严勿松）
依据：
  - 仓库 README.md L68 自述「100% 原版手杀素材全面还原」→ 素材目录默认官方还原 → B
  - info.json author「自制整合」指代码自制整合，非素材自制
  - 字体为方正/汉仪等商用授权字体 → B
  - 代码文件（js/ts/css/构建配置）为 GPL-3.0 项目文件 → A
产出：
  - docs/shousha_audit/audit_table.tsv   逐文件审计表（路径、字节、类别、依据）
  - docs/shousha_audit/audit_report.md   审计报告（汇总 + A 类清单 + B 类替换清单）
"""
import hashlib
import subprocess
from pathlib import Path
from collections import defaultdict

SRC = Path('/workspace/work/shousha-skeleton')
OUT = Path('/workspace/docs/shousha_audit')
OUT.mkdir(parents=True, exist_ok=True)

# ---- 规则表：按优先级从上到下匹配（目录前缀 / 精确文件名）----
RULES = [
    # (matcher, category, basis)
    ('exact:LICENSE',                       'A', 'GPL-3.0 许可证全文（仓库自带）'),
    ('exact:README.md',                     'A', 'GPL-3.0 项目文档'),
    ('exact:info.json',                     'A', 'GPL-3.0 扩展元数据（作者声明：自制整合）'),
    ('exact:package.json',                  'A', 'GPL-3.0 构建配置'),
    ('exact:pnpm-lock.yaml',                'A', '构建依赖清单'),
    ('exact:vite.config.ts',                'A', 'GPL-3.0 构建配置（noname external alias）'),
    ('exact:.gitignore',                    'A', '版本控制配置'),
    ('exact:extension.js',                  'A', 'GPL-3.0 扩展入口代码'),
    ('exact:src/libs/eruda.js',             'A', '第三方库 eruda v3.4.3（MIT License，头部声明可查）'),
    ('exact:src/libs/spine.js',             'B', 'Spine Runtimes（Esoteric Software）运行时，授权链不清（需 Spine 编辑器授权），且其服务的动态立绘资产已全量 B 类——宁严勿松，改用池内开源动画方案'),
    ('prefix:src/',                         'A', 'GPL-3.0 代码（大厅/图鉴/禁用管理/音频/LLM 模块）'),
    ('prefix:ui/lbtn/',                     'A', 'GPL-3.0 代码（左键 UI 逻辑）'),
    ('prefix:ui/skill/',                    'A', 'GPL-3.0 代码（技能 UI 逻辑）'),
    ('prefix:ui/character/',                'A', 'GPL-3.0 代码（武将 UI 逻辑）'),
    ('prefix:ui/styles/',                   'A', 'GPL-3.0 样式表（CSS）'),
    ('exact:ui/constants.js',               'A', 'GPL-3.0 代码'),
    ('exact:ui/utils.js',                   'A', 'GPL-3.0 代码'),
    # ---- B 类：官方手杀素材（README 自述 100% 原版还原）----
    ('prefix:assets/skins/',                'B', '官方手杀 728 款皮肤（README「100% 原版手杀素材还原」）→ 88 仓授权池静态皮肤替换'),
    ('exact:assets/skins-index.json',       'B', '官方皮肤索引 → 不进包（图鉴走本体/授权池）'),
    ('prefix:assets/lobby/',                'B', '官方手杀大厅图集还原（1103×514 坐标 JSON 为派生坐标数据，随素材一并替换）→ 88 仓开源 UI + 原创占位图集'),
    ('prefix:assets/mvp/',                  'B', '官方手杀 MVP 结算动画'),
    ('prefix:assets/animation/',            'B', '官方手杀技能/登场动画'),
    ('prefix:assets/dynamic/',              'B', '官方动态立绘（Spine/动态皮肤）'),
    ('prefix:assets/highlights/',           'B', '官方原版连杀/高播音效（README v2.7「11 段原版音效」）'),
    ('prefix:assets/choose/',               'B', '官方选将界面图'),
    ('prefix:assets/emoji/',                'B', '官方手杀表情包（来源未声明自制，宁严勿松）'),
    ('prefix:assets/chat/',                 'B', '官方手杀聊天表情/音频'),
    ('prefix:assets/gallery/',              'B', '官方皮肤典藏界面框图（skin_frm_*）'),
    ('prefix:image/',                       'B', '官方 UI 图/卡牌皮肤/武将立绘（card-skins: shousha/gold/caise/decade/online 官方卡面系列）'),
    ('prefix:ui/assets/',                   'B', '官方 UI 图集 + 商用授权字体（方正/汉仪 WOFF2）'),
    ('prefix:audio/',                       'B', '原版菜单/按钮音效（hajimi 来源查不清，按 B 宁严勿松）'),
    ('suffix:.woff2',                       'B', '商用授权字体（方正兰亭黑/汉仪雪君体等）→ 开源字体替换'),
    ('suffix:.ttf',                         'B', '商用授权字体 → 开源字体替换'),
    ('suffix:.otf',                         'B', '商用授权字体 → 开源字体替换'),
]
DEFAULT_CAT, DEFAULT_BASIS = 'B', '来源查不清（宁严勿松，M22 口径）'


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


def sha256(p: Path, limit=None):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        while True:
            chunk = f.read(1 << 20)
            if not chunk:
                break
            h.update(chunk)
    return h.hexdigest()


def main():
    files = sorted(p for p in SRC.rglob('*') if p.is_file() and '.git' not in p.parts)
    rows = []
    for p in files:
        rel = str(p.relative_to(SRC))
        cat, basis = classify(rel)
        rows.append((rel, p.stat().st_size, cat, basis))

    # ---- TSV ----
    tsv = OUT / 'audit_table.tsv'
    with open(tsv, 'w', encoding='utf-8') as f:
        f.write('path\tbytes\tcategory\tbasis\n')
        for rel, size, cat, basis in rows:
            f.write(f'{rel}\t{size}\t{cat}\t{basis}\n')

    # ---- 汇总 ----
    n_a = sum(1 for r in rows if r[2] == 'A')
    n_b = sum(1 for r in rows if r[2] == 'B')
    bytes_a = sum(r[1] for r in rows if r[2] == 'A')
    bytes_b = sum(r[1] for r in rows if r[2] == 'B')
    by_dir = defaultdict(lambda: [0, 0, 0, 0])  # files, a, b, bytes
    for rel, size, cat, basis in rows:
        top = '/'.join(rel.split('/')[:2]) if '/' in rel else rel
        by_dir[top][0] += 1
        by_dir[top][1 if cat == 'A' else 2] += 1
        by_dir[top][3] += size

    a_files = [r for r in rows if r[2] == 'A']
    b_files = [r for r in rows if r[2] == 'B']

    md = OUT / 'audit_report.md'
    with open(md, 'w', encoding='utf-8') as f:
        f.write('# shousha 仓逐文件授权审计表（M22 逐文件分流）\n\n')
        f.write('> 审计对象：[tangyeyu/shousha-ui-wumingsha](https://github.com/tangyeyu/shousha-ui-wumingsha)（GPL-3.0，v2.7.0，'
                f'审计快照 {len(rows)} 文件）\n')
        f.write('> 口径：A 类＝直接使用（GPL-3.0 代码 + 授权清晰素材）；B 类＝不使用、换 88 仓 15.9 GiB 授权池'
                '（官方手杀素材 + 来源查不清文件，宁严勿松）。\n')
        f.write('> 判定依据：仓库 README 自述「100% 原版手杀素材全面还原」；info.json 作者「自制整合」指代码；'
                '字体为方正/汉仪商用授权款。\n\n')
        f.write('## 汇总\n\n')
        f.write('| 类别 | 文件数 | 体积 | 处置 |\n|---|---:|---:|---|\n')
        f.write(f'| A 类（直接使用） | {n_a} | {bytes_a/1024/1024:.2f} MiB | 打 A 类清单进包，逐仓署名 tangyeyu（GPL-3.0 传染合规） |\n')
        f.write(f'| B 类（不使用） | {n_b} | {bytes_b/1024/1024:.2f} MiB | 0 进包；按替换清单映射 88 仓授权池 |\n\n')
        f.write('## 目录级分流\n\n| 目录 | 文件数 | A | B | 体积 |\n|---|---:|---:|---:|---:|\n')
        for top, (nf, a, b, sz) in sorted(by_dir.items(), key=lambda kv: -kv[1][3]):
            f.write(f'| {top} | {nf} | {a} | {b} | {sz/1024/1024:.2f} MiB |\n')
        f.write('\n## A 类进包清单（全部文件，100% 有授权依据）\n\n```tsv\npath\tbytes\t依据\n')
        for rel, size, _, basis in a_files:
            f.write(f'{rel}\t{size}\t{basis}\n')
        f.write('```\n\n## B 类替换清单（0 进包，映射 88 仓 15.9 GiB 授权池）\n\n')
        f.write('| B 类目录 | 内容 | 替换来源（88 仓授权池） |\n|---|---|---|\n')
        f.write('| assets/skins/ + skins-index.json | 官方 728 皮肤 | 池内静态皮肤包 + 本体内置武将立绘（官网包 400–500 MB / 镜像全量 4–5 G 已含） |\n')
        f.write('| assets/lobby/ | 手杀大厅图集（ui/mode/vip/light/btn/menu + 主题 bg） | 池内开源 UI 素材按 1103×514 坐标适配；过渡期用原创灰块占位图集（已验证：tools/build_lobby_placeholder.py） |\n')
        f.write('| ui/assets/ | 官方 UI 图集 | 池内开源 UI 素材同类型替换；缺项自绘补齐 |\n')
        f.write('| image/card-skins/ | 官方卡面（shousha/gold/caise/decade/online） | 池内开源卡面系列 |\n')
        f.write('| image/character/ + assets/dynamic/ | 官方立绘/动态皮肤 | 本体内置立绘 + 池内动态皮肤 |\n')
        f.write('| ui/assets/fonts/ | 方正/汉仪商用 WOFF2 | 88 仓已授权字体或开源字体（Noto Sans SC 等） |\n')
        f.write('| audio/ + assets/highlights/ | 原版音效 | 授权池音效 / CC0 音效 |\n')
        f.write('| assets/emoji/ + assets/chat/ | 手杀表情/聊天贴图 | 池内开源表情或 CC0 表情包 |\n')
        f.write('| assets/mvp/ + assets/animation/ | MVP/技能动画 | 池内开源动画；缺项自绘补齐 |\n\n')
        f.write('## 四重零残留校验入口\n\n')
        f.write('- B 类文件在分发物中必须 0 存在：tools/public_zero_residue_scan.py 照常跑；\n')
        f.write('- 皮肤典藏口径：不打包 skins-index.json 与 assets/skins/，loadSkinsIndex() 404 自动兜底（已在占位版 demo 验证）；\n')
        f.write('- 逐仓署名：tangyeyu/shousha-ui-wumingsha（GPL-3.0）写入官网致谢区 + 游戏内首启弹窗 + licenses/INDEX.tsv。\n')
    print(f'[done] {tsv} ({n_a} A / {n_b} B)')
    print(f'[done] {md}')
    print(f'A: {n_a} files {bytes_a/1024/1024:.2f} MiB | B: {n_b} files {bytes_b/1024/1024:.2f} MiB')


if __name__ == '__main__':
    main()
