# shousha 仓逐文件授权审计表（M24 版：公开/内测双线分离）

> 审计对象：[tangyeyu/shousha-ui-wumingsha](https://github.com/tangyeyu/shousha-ui-wumingsha)（GPL-3.0，v2.7.0，5258 文件）
> **M24 判定口径**：公开仓库与分发包中，凡承载三国杀官方版权内容（大厅图集/主题图/modeb/按钮音/图鉴 UI/商用字体）或来源查不清的素材一律 B 类——**0 进公开仓库、0 进公开分发包**；仅 GPL-3.0 代码与 TexturePacker 坐标 JSON（纯数据无图像）留 A。
> **双线分离**：内测线完整真实大厅保留在产区目录（不公开、不挂链接），用于体验与全链路验收；公开线用原创占位图集（同坐标）保证 CI 构建可跑、布局坐标不变。M22 纠偏版曾把大厅 UI 判 A 进公开仓库，M24 撤销该口径。

## 汇总

| 类别 | 文件数 | 体积 | 处置 |
|---|---:|---:|---|
| **A 类（公开仓库保留）** | 279 | 3.79 MiB | GPL-3.0 代码 + 坐标 JSON，署名 tangyeyu |
| **B 类（公开线 0 进包）** | 4979 | 191.82 MiB | 官方还原素材/商用字体/来源不明 → 88 仓授权池替换；完整版仅存产区内测目录 |

## 目录级分流

| 目录 | 文件数 | A | B | 体积 |
|---|---:|---:|---:|---:|
| ui/assets | 1025 | 0 | 1025 | 46.73 MiB |
| image/card-skins | 1744 | 0 | 1744 | 35.93 MiB |
| assets/dynamic | 64 | 0 | 64 | 26.04 MiB |
| assets/skins | 728 | 0 | 728 | 25.86 MiB |
| assets/animation | 310 | 1 | 309 | 14.74 MiB |
| assets/lobby | 42 | 10 | 32 | 14.21 MiB |
| audio/caidan | 226 | 0 | 226 | 9.50 MiB |
| image/ui | 207 | 0 | 207 | 8.86 MiB |
| image/styles | 368 | 0 | 368 | 4.92 MiB |
| assets/mvp | 111 | 0 | 111 | 2.98 MiB |
| src/libs | 2 | 2 | 0 | 1.13 MiB |
| assets/chat | 82 | 0 | 82 | 0.68 MiB |
| assets/highlights | 11 | 0 | 11 | 0.60 MiB |
| assets/emoji | 39 | 0 | 39 | 0.51 MiB |
| src/shousha | 20 | 20 | 0 | 0.51 MiB |
| ui/styles | 32 | 32 | 0 | 0.34 MiB |
| src/styles | 18 | 18 | 0 | 0.33 MiB |
| src/ui | 22 | 22 | 0 | 0.19 MiB |
| src/overrides | 33 | 33 | 0 | 0.18 MiB |
| ui/lbtn | 14 | 14 | 0 | 0.17 MiB |
| ui/character | 11 | 11 | 0 | 0.12 MiB |
| ui/skill | 12 | 12 | 0 | 0.12 MiB |
| src/core | 21 | 21 | 0 | 0.09 MiB |
| src/animation | 14 | 14 | 0 | 0.08 MiB |
| assets/choose | 10 | 0 | 10 | 0.07 MiB |
| src/features | 11 | 11 | 0 | 0.06 MiB |
| src/config | 13 | 13 | 0 | 0.06 MiB |
| audio/kill_effect_sound.mp3 | 1 | 0 | 1 | 0.06 MiB |
| src/audio | 8 | 8 | 0 | 0.05 MiB |
| src/skills | 9 | 9 | 0 | 0.04 MiB |
| audio/hpLossSund.mp3 | 1 | 0 | 1 | 0.04 MiB |
| audio/game_start.mp3 | 1 | 0 | 1 | 0.04 MiB |
| LICENSE | 1 | 1 | 0 | 0.03 MiB |
| pnpm-lock.yaml | 1 | 1 | 0 | 0.03 MiB |
| audio/game_start_shousha.mp3 | 1 | 0 | 1 | 0.03 MiB |
| assets/gallery | 6 | 0 | 6 | 0.03 MiB |
| assets/skins-index.json | 1 | 0 | 1 | 0.03 MiB |
| audio/XianxianEnter.mp3 | 1 | 0 | 1 | 0.03 MiB |
| audio/hajimi | 1 | 0 | 1 | 0.03 MiB |
| src/effects | 7 | 7 | 0 | 0.02 MiB |
| audio/seatRoundState_start.mp3 | 1 | 0 | 1 | 0.02 MiB |
| README.md | 1 | 1 | 0 | 0.02 MiB |
| src/utils | 5 | 5 | 0 | 0.01 MiB |
| audio/Gamepress.mp3 | 1 | 0 | 1 | 0.01 MiB |
| audio/gxbtn.mp3 | 1 | 0 | 1 | 0.01 MiB |
| audio/card_click.mp3 | 1 | 0 | 1 | 0.01 MiB |
| audio/GameShowCard.mp3 | 1 | 0 | 1 | 0.01 MiB |
| audio/SkillBtn.mp3 | 1 | 0 | 1 | 0.01 MiB |
| audio/BtnSure.mp3 | 1 | 0 | 1 | 0.01 MiB |
| src/content.js | 1 | 1 | 0 | 0.01 MiB |
| ui/utils.js | 1 | 1 | 0 | 0.01 MiB |
| ui/constants.js | 1 | 1 | 0 | 0.00 MiB |
| src/constants.js | 1 | 1 | 0 | 0.00 MiB |
| vite.config.ts | 1 | 1 | 0 | 0.00 MiB |
| src/precontent.js | 1 | 1 | 0 | 0.00 MiB |
| extension.js | 1 | 1 | 0 | 0.00 MiB |
| info.json | 1 | 1 | 0 | 0.00 MiB |
| src/skins | 1 | 1 | 0 | 0.00 MiB |
| package.json | 1 | 1 | 0 | 0.00 MiB |
| src/package.js | 1 | 1 | 0 | 0.00 MiB |
| src/config.js | 1 | 1 | 0 | 0.00 MiB |
| .gitignore | 1 | 1 | 0 | 0.00 MiB |
| image/character | 3 | 0 | 3 | 0.00 MiB |

## A 类进包依据（按目录汇总；逐文件见 audit_table.tsv）

- 188 文件：GPL-3.0 代码（大厅/图鉴/禁用/音频/LLM 模块）
- 37 文件：GPL-3.0 UI 逻辑代码
- 32 文件：GPL-3.0 界面样式表
- 11 文件：TexturePacker 坐标数据（纯数据无图像，保证 1103×514 布局坐标不变）
- 2 文件：GPL-3.0 构建配置
- 2 文件：GPL-3.0 代码
- 1 文件：版本控制配置
- 1 文件：GPL-3.0 许可证全文
- 1 文件：GPL-3.0 项目文档
- 1 文件：GPL-3.0 扩展入口
- 1 文件：GPL-3.0 扩展元数据（作者：自制整合）
- 1 文件：构建依赖清单
- 1 文件：MIT 第三方库 eruda v3.4.3

## B 类替换清单（三国杀官方版权素材，0 进包，换 88 仓 15.9 GiB 授权池）

| B 类目录 | 官方内容 | 替换来源（88 仓授权池） |
|---|---|---|
| assets/skins/ + skins-index.json | 官方 728 款皮肤 | 池内静态皮肤 + 本体内置武将立绘（官网包 400–500 MB / 镜像全量 4–5 G 已含） |
| assets/dynamic/ + image/character/ | 官方静态/动态武将立绘 | 本体内置立绘 + 池内动态皮肤 |
| image/card-skins/ | 官方卡面（shousha/gold/caise/decade/online） | 池内开源卡面系列 |
| assets/animation/ + assets/mvp/ | 官方技能/结算动画 | 池内开源动画；缺项自绘 |
| ui/assets/（fonts 除外）+ image/ui/ + assets/choose/ | 官方 UI 图集/选将图 | 池内开源 UI 素材按 1103×514 坐标适配；缺项自绘 |
| audio/ + assets/highlights/ + assets/chat/audio/ | 官方菜单/高播/聊天音效 | 池内音效 / CC0 音效 |
| src/libs/spine.js | Spine Runtimes（授权链不清） | 池内开源动画方案 |

## 验收要点

- 大厅原样可用：tools/build_lobby_real.py 生成真实大厅（38.45 MiB），Playwright 验证主大厅 + 排位二级页零报错零 404；
- B 类 0 进包：不打包 skins-index.json / assets/skins/，四重零残留照跑；
- 逐仓署名：tangyeyu/shousha-ui-wumingsha（GPL-3.0）→ 官网致谢区 + 游戏内首启弹窗 + licenses/INDEX.tsv。
