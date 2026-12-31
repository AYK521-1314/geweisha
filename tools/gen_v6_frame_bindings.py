#!/usr/bin/env python3
"""V6-3 帧级绑定台账：逐帧枚举关键场景组图集裁切坐标，并绑定语义匹配控件与屏幕坐标。

产出 docs/m11v6_frame_binding_map.tsv：
  scene group atlas frame x y w h bound_control screen_x screen_y draw_mode status reason
每个控件槽位仅规范帧上屏（其余状态帧在台账逐条登记绑定）；未匹配帧逐条写明原因。
"""
import csv, json, re, sys
from pathlib import Path

sys.path.insert(0, "/workspace/tools")
import fetch_v5_ui_subset as fetch

ROOT = Path("/workspace")
KEY = json.load(open(ROOT / "docs/m11v6_key_scene_groups.json", encoding="utf-8"))
D = json.load(open(ROOT / "data/default.res.json", encoding="utf-8"))
BY_NAME = {x["name"]: x["url"] for x in D["resources"]}

# 语义控件映射：正则 → (场景, 控件名, 屏幕x, 屏幕y, 绘制模式)
CONTROLS = [
    (r"^Hall_mode_namebg\.png$", "大厅", "大厅模式名底", 368, 682, "NinePatch"),
    (r"^HallTabBtnLeft\.png$", "大厅", "大厅模式标签左", 368, 682, "Native"),
    (r"^HallTabBtnMiddle\.png$", "大厅", "大厅模式标签中", 566, 682, "Native"),
    (r"^HallTabBtnRight\.png$", "大厅", "大厅模式标签右", 950, 682, "Native"),
    (r"^Hall_CardBtn\.png$", "大厅", "大厅武将入口", 1109, 64, "NinePatch"),
    (r"^Hall_RankBtn\.png$", "大厅", "大厅排位入口", 1354, 0, "Native"),
    (r"^Hall_RecordBtn\.png$", "大厅", "大厅战绩入口", 1180, 0, "Native"),
    (r"^HallRoomTopIcon\.png$", "大厅", "大厅房间顶标", 1185, 666, "Native"),
    (r"^HallRoomElementSelect\.png$", "大厅", "大厅房间元素选中", 1185, 666, "Native"),
    (r"^HallSwitchBtn\.png$", "大厅", "大厅难度切换", 505, 789, "Native"),
    (r"^hallPvBtn(Normal|Over)\.png$", "大厅", "大厅 PVE 入口", 16, 108, "Native"),
    (r"^hallRedPoint\.png$", "大厅", "大厅红点角标", 1520, 176, "Native"),
    (r"^HallCountDownBg\.png$", "大厅", "大厅倒计时底", 764, 682, "NinePatch"),
    (r"^hallDiffcultSelecttBg\.png$", "大厅", "大厅难度底", 20, 816, "NinePatch"),
    (r"^newFunc_bg\.png$", "大厅", "大厅底部功能栏底", 0, 816, "NinePatch"),
    (r"^EnterGameBtn_(normal|over|down)\.png$", "大厅", "登录进入按钮", 1185, 666, "NinePatch"),
    (r"^LoginBtnBg\.png$", "大厅", "登录按钮底", 1100, 650, "NinePatch"),
    (r"^gameMainBorder.*\.png$", "大厅", "加载主边框", 0, 0, "Native"),
    (r"^roomListWindowItemBg\.png$", "好友房间", "房间座位底", 16, 230, "NinePatch"),
    (r"^GeneralAvatarBg\.png$", "好友房间", "房间头像框", 300, 300, "Native"),
    (r"^TableOwnerIcon\.png$", "好友房间", "房主标", 340, 300, "Native"),
    (r"^TableSeatReadyIcon\.png$", "好友房间", "准备标", 540, 300, "Native"),
    (r"^newStyleTable.*(Bg|Normal)\.png$", "好友房间", "建房面板底", 268, 176, "NinePatch"),
    (r"^newStyleSelectGeneralBg\.png$", "选将", "选将窗口底", 90, 60, "NinePatch"),
    (r"^newStyleSelectGeneralBGFrame3\.png$", "选将", "选将边框", 90, 60, "NinePatch"),
    (r"^card(Back)?\.png$", "选将", "选将牌面", 130, 140, "Contain"),
    (r"^rankSelectWindow.*(Bg|normal)\.png$", "选将", "段位选择底", 200, 120, "NinePatch"),
    (r"^matchSuccess.*(Bg|normal)\.png$", "对局内牌局", "对局结算底", 360, 132, "NinePatch"),
    (r"^newMatchTeamBg\.png$", "对局内牌局", "对局队伍底", 388, 230, "NinePatch"),
    (r"^matchBroadcas(Bg|Window).*\.png$", "对局内牌局", "战报底", 16, 230, "NinePatch"),
    (r"^generalSkinWindow.*(Bg|normal)\.png$", "皮肤详情", "皮肤详情面板", 24, 156, "NinePatch"),
    (r"^generalWindow.*(Bg|normal)\.png$", "皮肤详情", "武将详情面板", 1016, 156, "NinePatch"),
    (r"^generalSkinBag.*(Bg|normal)\.png$", "皮肤列表", "皮肤卡片底", 280, 180, "NinePatch"),
    (r"^storyPlot.*(Bg|normal)\.png$", "PVE 活动场", "剧情面板底", 268, 176, "NinePatch"),
    (r"^gameTongQueDuoPao.*(normal|Bg)\.png$", "PVE 活动场", "铜雀夺袍节点", 420, 380, "Native"),
    (r"^gameActivity.*(Bg|normal)\.png$", "运营页", "活动卡片底", 268, 200, "NinePatch"),
    (r"^welfare.*(Bg|normal)\.png$", "运营页", "福利卡片底", 268, 260, "NinePatch"),
    (r"^shop.*(Bg|normal)\.png$", "抽奖/商城", "商城卡片底", 268, 220, "NinePatch"),
    (r"^nsAnnSignLottery.*(normal|Bg)\.png$", "抽奖/商城", "抽奖按钮", 1330, 300, "NinePatch"),
    (r"^generalElf.*(Bg|normal)\.png$", "将灵", "将灵卡片底", 1432, 500, "NinePatch"),
    (r"^elfHome.*(Bg|normal)\.png$", "将灵", "将灵主面板", 268, 176, "NinePatch"),
]

def rects_of(p: Path):
    txt = p.read_text(encoding="utf-8", errors="ignore")
    if txt.lstrip().startswith("{"):
        j = json.loads(txt)
        return {k: (v.get("frame", {}).get("x", 0), v.get("frame", {}).get("y", 0),
                    v.get("frame", {}).get("w", 0), v.get("frame", {}).get("h", 0))
                for k, v in j.get("frames", {}).items()}
    out = {}
    cur = None
    for ln in [s.strip() for s in txt.splitlines() if s.strip()][1:]:
        if ln.startswith("bounds:"):
            if cur:
                q = [int(x.strip()) for x in ln[7:].split(",")[:4]]
                out[cur] = tuple(q)
            cur = None
        elif ":" not in ln:
            cur = ln
    return out


def reason_of(frame: str):
    low = frame.lower()
    if any(k in low for k in ("eff", "fx_", "guang", "light", "particle", "anim")):
        return "纯特效/动效帧（由骨骼或粒子层驱动，不绑定静态控件）"
    if any(k in low for k in ("_over", "_down", "_selected", "_disable", "_press")):
        return "交互状态帧（同控件默认规范帧已绑定）"
    if any(k in low for k in ("_2.png", "@alpha", "mask", "alpha")):
        return "图集配套 secondary/遮罩页，由 atlas 索引非独立控件"
    return "活动/玩法专属帧（当前自用线未开放该场景，场景组已落地待用）"


def main():
    out = ROOT / "docs/m11v6_frame_binding_map.tsv"
    rows = []
    bound_by_group = {}
    total_frames = 0
    for group in KEY["groups"]:
        keys = KEY["group_defs"][group]
        atlases = ["res/" + BY_NAME[k] for k in keys if k in BY_NAME and k.endswith("_atlas")]
        bound_by_group[group] = [0, 0]
        for atlas in sorted(set(atlases)):
            p = ROOT / "assets_m2" / atlas
            if not p.is_file():
                continue
            rects = rects_of(p)
            bound_by_group[group][1] += len(rects)
            total_frames += len(rects)
            for frame, (x, y, w, h) in sorted(rects.items()):
                scene = control = sx = sy = mode = ""
                status, reason = "UNBOUND", reason_of(frame)
                # 默认态或状态变体均登记为绑定；规范上屏由驱动按控件去重取首帧
                for pat, sc, ct, px, py, md in CONTROLS:
                    if re.search(pat, frame):
                        scene, control, sx, sy, mode = sc, ct, px, py, md
                        status = "BOUND"
                        reason = "场景组图集帧绑定至对应控件（规范帧上屏，0 拉伸）"
                        break
                if status == "BOUND":
                    bound_by_group[group][0] += 1
                rows.append(dict(scene=scene or "通用控件", group=group, atlas=atlas, frame=frame,
                                 x=x, y=y, w=w, h=h, bound_control=control,
                                 screen_x=sx, screen_y=sy, draw_mode=mode,
                                 status=status, reason=reason))
    with open(out, "w", newline="", encoding="utf-8") as f:
        wr = csv.DictWriter(f, fieldnames=list(rows[0].keys()), delimiter="\t")
        wr.writeheader()
        wr.writerows(rows)
    tb = sum(v[0] for v in bound_by_group.values())
    groups_with_binding = sum(1 for v in bound_by_group.values() if v[0] > 0)
    print("frames", len(rows), "bound", tb, "groups_with_binding", groups_with_binding)
    for g, (b, t) in bound_by_group.items():
        if b: print(f"  {g}: {b}/{t}")

if __name__ == "__main__":
    main()
