# M11-V4 新号恢复与试玩验收报告（2026-12-30）

- **下载**：分享页 `dl/sgs-replica-handover-20261230.zip?sharecode=UBJLU7O3ZA`，1,120,445,807 字节；SHA-256 `6049b5e18c53b46c7fc10aa32be439e63504504a40317d6e6fa92664734a0b20`，与公布值一致。
- **解压与核验**：`unzip -q` 后 `bash verify.sh` → **PASS (rc=0)**，MANIFEST 14,030/14,030；`sha256sum -c checksums.sha256` → **14,028 OK (rc=0)**。（首次 verify 因下载 zip 留在扫描根目录多 1 文件失败，移出后复跑 PASS。）
- **基线核对**：四锚点、`SettingsPage.java`(0cb7a45e…24c2f)、V6 `M652SyncPatch.java`(33b18a2a…3ac4b3d) 哈希全等；1692 单测、379 池 2500 局双跑 5/5、`b2Pack1TraceSha256`=`056b2e37…a9256e1`、基线 6/6 MAD=0、M11-V 70/70 CRC32 与 6/6 Spine 均见验收登记（本轮未重跑长测）；无残留 java/Xvfb/Gradle 进程；`ROADMAP_NEXT.md` 已写明先核对 V3+V4 不盲目重做、验收通过后冻结自用线转 M14→M15→M16。
- **V4 落盘核对**：`docs/m11v4_control_map.tsv` 32 帧 CRC32 32/32 OK、纵横比变形 0.00%、官方 `.atlas`＋`meta.image` PNG＋帧名配对 32/32；旧拉伸接口 `drawFrame/drawPngStretch` 与 `M11ThemeWidgets` 自绘外壳调用点均为 0；V4 报告实测 `stretchCount=0`、`missing=0`；未回退 V3 或自绘壳。
- **真实游戏界面截图 11 张**（`docs/shots/m11v4_accept/`，全部由 Xvfb+SwiftShader 启动 jar 实跑捕获，非演示页）：`01_hall.png` 大厅、`02_room.png` 好友房间、`03_draft.png` 选将 8×6 379 池、`04_match.png` 对局内牌局、`05_skin_list.png` 皮肤列表、`06_skin_detail.png` 皮肤详情、`07_pve.png` PVE 铜雀夺袍、`08_ops.png` 运营/抽奖、`09_spirit.png` 将灵、`10_activity.png` 活动中心、`11_skin_detail_blank_case.png` 皮肤详情空立绘复现。
- **一致性正向结论**：大厅红黑神赵云 Spine 与顶栏/模式条/8 功能入口、房间官方头像框、选将 8×6 大格、对局牌局、皮肤卡片、PVE 六枚官方菱形任务徽章与 V4 参考及官方 6.5.1 布局同构；0 拉伸、0 调试态上屏、0 账号 token/凭据写入。

**试玩验收结论：未达标（须定点修正后复验）**，具体差异：
1. **账号数据抄录（硬红线）**：`HallVisualOverlay.java:171` 硬编码 `"佳怡姐 Lv.53"`，与官方 6.5.1 截图 `00_hall.png` 昵称完全相同；须改本地仿真默认新号昵称/等级，并复核顶栏数值是否为参考截图抄录。
2. **皮肤详情空框**：自动选中 `63240200:骁勇金衔` 时中央立绘区空白（静态图 `632402.png` 未落地，见 `11_skin_detail_blank_case.png`）；切换至已落地皮肤后正常显示，需补资源或加合规占位。
3. **缺字与文字重叠**：抽奖/将灵页右下角出现 `♦♦♦♦` 缺字占位；PVE 页「铜雀夺袍 胜利结算」浮层与节点缩略图重叠；V4 参考截图同样存在，非本轮新增。
4. **已披露性能与资源缺口**：非大厅页首帧多为 0.87–2.10s；`skin`/`collect`/`m10` 自动流程 `ok=false` 源于纯 `.sk` 无 `.skel` 回退、80×80 套装图标 404 等资源缺口，非官方 UI 帧变形问题。
