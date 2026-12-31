package com.sgsreplica.game;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.sgsreplica.core.extpack.M11UiTheme;
import com.sgsreplica.core.model.Workspace;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.session.MatchSnapshot;
import com.sgsreplica.core.sgs.session.OperationIntent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 对局界面视图（纯展示 + 输入映射）：不持有 GameEngine / MatchSession 引用。
 *
 * <p>键盘与鼠标只映射为 {@link OperationIntent} 交给 {@code intentSink}；界面状态全部从 {@link MatchSnapshot} 读取。
 * 顶左坐标系 1600×900（与 M2Draw 一致）。
 */
public final class MatchTableView {
    private static final Color CARD_BG = new Color(0.95f, 0.91f, 0.82f, 1f);
    private static final Color RED_SUIT = new Color(0.80f, 0.13f, 0.13f, 1f);
    private static final Color BLACK_SUIT = new Color(0.12f, 0.12f, 0.18f, 1f);

    private final Batch batch;
    private final TextureRegion white;
    private final MatchFontSet fonts;
    private final MatchAssets assets;
    private final RealAssetPack pack = new RealAssetPack(Workspace.detect());
    private final OfficialUiPack ui = new OfficialUiPack(Workspace.detect());
    private final Consumer<OperationIntent> intentSink;
    private final Runnable onRestart;
    private final Runnable onBackHall;

    private static final class HitBox {
        float x, y, w, h;
        OperationIntent intent;
    }

    private static final class NavBox {
        float x, y, w, h;
        Runnable action;
    }

    private final List<HitBox> hitBoxes = new ArrayList<>();
    private final List<NavBox> navBoxes = new ArrayList<>();
    private MatchSnapshot lastSnapshot;

    public MatchTableView(Batch batch, TextureRegion white, MatchFontSet fonts, MatchAssets assets,
                          Consumer<OperationIntent> intentSink, Runnable onRestart, Runnable onBackHall) {
        this.batch = batch;
        this.white = white;
        this.fonts = fonts;
        this.assets = assets;
        this.intentSink = intentSink;
        this.onRestart = onRestart;
        this.onBackHall = onBackHall;
    }

    public void render(MatchSnapshot snap) {
        pack.nextFrame();
        this.lastSnapshot = snap;
        hitBoxes.clear();
        navBoxes.clear();
        // V7 官网逐控件复刻：官方 gameBg 全屏底图（0 自绘底）
        ui.drawPngCover(batch, "res/assets/gameBg.png", 0, 0, 1600, 900);
        drawTopBanner(snap);
        drawOtherSeats(snap);
        drawMiddleRow(snap);
        drawSelfPanel(snap);
        drawHandArea(snap);
        if (isEndScreen(snap)) {
            drawSettlement(snap);
        }
        drawBattleEffects(snap);
    }

    /** 真实出牌箭头、判定/伤害/濒死特效与结算背景装饰。 */
    private void drawBattleEffects(MatchSnapshot s) {
        TextureRegion bg = pack.region("res/assets/runtime/homebg/pc/SF_zhujiemian_eff_sunrulukang2.png");
        if (bg != null && isEndScreen(s)) {
            batch.setColor(0.55f, 0.55f, 0.55f, 0.55f);
            batch.draw(bg, 320, M2Draw.H - 180 - 540, 960, 540);
            batch.setColor(Color.WHITE);
        }
        TextureRegion crystal = pack.dynamicCrystal();
        boolean hasJudge = s.seats.stream().anyMatch(x -> !x.judgeCards.isEmpty());
        if (crystal != null && hasJudge) {
            M2Draw.image(batch, crystal, 744, 350, 56, 56);
        }
        for (MatchSnapshot.SeatView seat : s.seats) {
            if (!seat.dead && seat.hp > 0 && seat.hp <= 1) {
                            }
        }
        if (!isEndScreen(s) && s.currentSeatId > 0) {
            float sx = 800f, sy = 440f;
            float tx = 800f + ((s.currentSeatId % 2 == 0) ? 260f : -260f);
            float ty = 620f;
            M11ThemeWidgets.arrowBeam(batch, white, sx, sy, tx, ty,
                    (System.nanoTime() % 6_000_000_000L) / 1_000_000_000f);
        }
    }

    private static boolean isEndScreen(MatchSnapshot s) {
        return s.gameOver || s.finishNote.startsWith("MAX_");
    }

    private void drawTopBanner(MatchSnapshot s) {
        // V6-3：场景资源组逐帧裁切绑定驱动
        SceneResourceDriver.get(com.sgsreplica.core.model.Workspace.detect()).drawGroup(batch, "teamMatch", ui);
        SceneResourceDriver.get(com.sgsreplica.core.model.Workspace.detect()).drawGroup(batch, "newMatch", ui);
        ui.drawFrameNative(batch, "res/assets/baseUI/functionBtn.atlas",
                "TopFunctionBarBG2.png", 0, 0, 1f);
        String who = s.currentSeatId > 0 ? ("座位 " + s.currentSeatId) : "-";
        MatchSnapshot.SeatView cur = s.seatById(s.currentSeatId);
        if (cur != null) {
            who += "（" + cur.generalName + "）";
        }
        M2Draw.text(batch, fonts.body, "第 " + s.round + " 轮 · 阶段：" + MatchSnapshot.phaseLabel(s.phase)
                + " · 当前行动：" + who, 16, 13, M2Draw.GOLD);
        String tip = s.prompt.title.length() > 34 ? s.prompt.title.substring(0, 34) : s.prompt.title;
        M2Draw.textScaled(batch, fonts.small, tip, 740, 16, M2Draw.TEXT, 0.95f);
        addNav("返回大厅", 1470, 8, 116, 32, onBackHall);
    }

    private void drawOtherSeats(MatchSnapshot s) {
        List<MatchSnapshot.SeatView> others = new ArrayList<>();
        for (MatchSnapshot.SeatView seat : s.seats) {
            if (seat.seatId != s.viewerSeatId) {
                others.add(seat);
            }
        }
        int n = Math.max(1, others.size());
        float w = Math.min(365f, (1568f - (n - 1) * 12f) / n);
        float totalW = w * n + (n - 1) * 12f;
        float startX = (1600f - totalW) / 2f;
        for (int i = 0; i < others.size(); i++) {
            drawSeatCard(others.get(i), startX + i * (w + 12f), 56, w, 164, false, s);
        }
    }

    private void drawSeatCard(MatchSnapshot.SeatView seat, float x, float y, float w, float h,
                              boolean selfCard, MatchSnapshot s) {
        boolean activeTurn = seat.seatId == s.currentSeatId && !s.gameOver;
        Color bg = seat.dead ? new Color(0.20f, 0.19f, 0.20f, 0.98f)
                : new Color(0x30 / 255f, 0x22 / 255f, 0x15 / 255f, 0.99f);
        Color border = activeTurn ? M2Draw.GOLD : (selfCard ? M2Draw.GOLD : M2Draw.GOLD_DIM);
        ui.drawFrameNinePatch(batch, "res/assets/newStyleWindow/roomListWindow/roomListWindow.atlas",
                "roomListWindowItemBg.png", x, y, w, h, 64, 12);
        M2Draw.rect(batch, white, x, y, w, h, new Color(0.13f, 0.09f, 0.06f, 0.62f));
        M2Draw.border(batch, white, x, y, w, h, border, activeTurn ? 2.4f : 1.2f);
        if (activeTurn) {
            M2Draw.border(batch, white, x, y, w, h, M2Draw.GOLD, 2.6f);
        }

        float size = selfCard ? 148f : 104f;
        float px = x + 10f, py = y + 10f;
        TextureRegion portrait = pack.seatPortrait(seat.generalId);
        if (portrait == null) portrait = assets.portrait(seat.generalId);
        TextureRegion bgArt = pack.skinPortrait(seat.generalId);
        if (bgArt != null && !seat.dead) {
            batch.setColor(0.34f, 0.34f, 0.34f, 0.30f);
            M2Draw.image(batch, bgArt, x + size + 20f, y + 8f, w - size - 30f, h - 16f);
            batch.setColor(Color.WHITE);
        }
        boolean dedicated = pack.hasDedicatedPortrait(seat.generalId);
        boolean gray = seat.dead || !dedicated;
        String tag = seat.dead ? "阵亡" : dedicated ? (selfCard ? "主将" : "已上阵") : "灰度头像";
        ui.drawFrameContain(batch, "res/assets/baseUI/baseComp.atlas", "GeneralAvatarBg.png",
                px - 3, py - 2, size + 6, size + 4, 2f);
        M11ThemeWidgets.tonedAvatar(ui, batch, white, portrait, fonts.small, px, py, size, tag, gray);
        if (seat.seatId == s.viewerSeatId || activeTurn) {
            ui.drawFrameNative(batch, "res/assets/newStyleBaseUI/newStyleSeat.atlas",
                    "TableOwnerIcon.png", px + size - 22, py - 4, 0.38f);
        }

        float tx = x + size + 24f;
        M2Draw.text(batch, selfCard ? fonts.title : fonts.body, seat.generalName, tx, y + 8, M2Draw.TEXT);
        ui.drawTag(batch, fonts.small, seat.countryText(),
                tx + Math.min(180f, seat.generalName.length() * 22f + 12f), y + 6, 56f, 22f, true);
        M2Draw.textScaled(batch, fonts.small, "势力：" + seat.countryText()
                + "   体力 " + seat.hp + "/" + seat.maxHp, tx, y + (selfCard ? 42 : 36), M2Draw.MUTED, 1f);
        // 体力条
        float barW = Math.max(80f, w - size - 56f);
        float ratio = seat.maxHp > 0 ? Math.max(0f, Math.min(1f, (float) seat.hp / seat.maxHp)) : 0f;
        float by = y + (selfCard ? 70 : 58);
        M2Draw.rect(batch, white, tx, by, barW, 8, new Color(0.2f, 0.2f, 0.25f, 1f));
        M2Draw.rect(batch, white, tx, by, barW * ratio, 8, seat.hp <= 2 ? M2Draw.RED : M2Draw.GREEN);

        // 身份标签：只使用 SeatView.identityText()（非自身在未结算前恒为“暗置”）
        Color idColor = seat.identityHidden ? M2Draw.MUTED : M2Draw.GOLD;
        ui.drawTag(batch, fonts.small, (selfCard ? "你的身份：" : "身份：") + seat.identityText(),
                tx, y + (selfCard ? 88 : 74), Math.min(190f, barW), 24f, !seat.identityHidden);

        if (!selfCard) {
            M2Draw.textScaled(batch, fonts.small, "手牌 " + seat.handCount + " 张"
                    + (seat.chained ? " · 横置" : "") + (seat.dead ? " · 阵亡" : ""), tx, y + 104, M2Draw.MUTED, 0.95f);
            drawEquipMiniRow(seat, x + 8, y + 128, w - 16, s);
            drawJudgeMiniRow(seat, x + 8, y + 152, w - 16, s);
        } else {
            M2Draw.textScaled(batch, fonts.body, "手牌：" + seat.handCount + " 张"
                    + (seat.chained ? " · 已横置" : "") + (seat.dead ? " · 已阵亡" : ""), tx, y + 122, M2Draw.TEXT, 1f);
            StringBuilder sk = new StringBuilder("技能：");
            for (int id : seat.skillIds) {
                if (sk.length() > 4) {
                    sk.append(" · ");
                }
                sk.append(assets.skillName(id));
            }
            M2Draw.textScaled(batch, fonts.small, sk.toString(), tx, y + 150, M2Draw.GOLD, 1f);
            drawSelfEquipAndJudge(seat, x + size + 24f, y + 176, w - size - 36f, s);
        }
    }

    private void drawEquipMiniRow(MatchSnapshot.SeatView seat, float x, float y, float w, MatchSnapshot s) {
        String[] labels = {"武", "防", "+1", "-1", "宝"};
        EquipSlot[] slots = {EquipSlot.WEAPON, EquipSlot.ARMOR, EquipSlot.HORSE_PLUS,
                EquipSlot.HORSE_MINUS, EquipSlot.TREASURE};
        float cw = (w - 4) / 5f;
        for (int i = 0; i < 5; i++) {
            MatchSnapshot.CardView eq = seat.equips.get(slots[i]);
            float cx = x + i * cw;
            boolean canPick = eq != null && isCardCandidate(eq.uid, s);
            ui.drawFrameNinePatch(batch, "res/assets/baseUI/baseComp.atlas", "itemUIBg2.png",
                    cx, y, cw - 3, 22, 10, 8);
            if (canPick) {
                addHit(cx, y, cw - 3, 22, OperationIntent.selectCard(eq.uid));
            }
            String label = labels[i] + (eq != null ? "·" + eq.name.substring(0, 1) : "·空");
            M2Draw.textScaled(batch, fonts.small, label, cx + 3, y + 3,
                    canPick ? BLACK_SUIT : M2Draw.TEXT, 0.76f);
        }
    }

    private void drawJudgeMiniRow(MatchSnapshot.SeatView seat, float x, float y, float w, MatchSnapshot s) {
        ui.drawFrameNative(batch, "res/assets/baseUI/baseComp.atlas", "GeneralGradeFrame1.png", x, y, 0.52f);
        float cx = x + 26;
        if (seat.judgeCards.isEmpty()) {
            ui.drawTag(batch, fonts.small, "判定区：空", cx, y, Math.min(160f, w - 30f), 22f, false);
            return;
        }
        for (MatchSnapshot.CardView jc : seat.judgeCards) {
            float cw = 82;
            if (cx + cw > x + w) {
                break;
            }
            boolean canPick = isCardCandidate(jc.uid, s);
            ui.drawTag(batch, fonts.small, jc.name, cx, y, cw - 4, 22f, canPick);
            if (canPick) {
                addHit(cx, y, cw - 4, 22, OperationIntent.selectCard(jc.uid));
            }
            cx += cw;
        }
    }

    private void drawSelfEquipAndJudge(MatchSnapshot.SeatView seat, float x, float y, float w, MatchSnapshot s) {
        String[] labels = {"武器", "防具", "+1马", "-1马", "宝物"};
        EquipSlot[] slots = {EquipSlot.WEAPON, EquipSlot.ARMOR, EquipSlot.HORSE_PLUS,
                EquipSlot.HORSE_MINUS, EquipSlot.TREASURE};
        float cw = Math.min(82f, w / 5f - 4f);
        for (int i = 0; i < 5; i++) {
            MatchSnapshot.CardView eq = seat.equips.get(slots[i]);
            float cx = x + i * (cw + 5f);
            boolean canPick = eq != null && isCardCandidate(eq.uid, s);
            ui.drawFrameNinePatch(batch, "res/assets/baseUI/baseComp.atlas", "itemUIBg2.png",
                    cx, y, cw, 38, 10, 10);
            if (canPick) {
                addHit(cx, y, cw, 38, OperationIntent.selectCard(eq.uid));
            }
            M2Draw.textScaled(batch, fonts.small, labels[i], cx + 4, y + 2, canPick ? BLACK_SUIT : M2Draw.MUTED, 0.78f);
            String nm = eq == null ? "空" : (eq.name.length() > 3 ? eq.name.substring(0, 3) : eq.name);
            M2Draw.textScaled(batch, fonts.small, nm, cx + 4, y + 19, canPick ? BLACK_SUIT : M2Draw.TEXT, 0.78f);
        }
        float jx = x + 5 * (cw + 5f) + 8;
        ui.drawFrameNative(batch, "res/assets/baseUI/baseComp.atlas", "GeneralGradeFrame1.png", jx, y + 2, 0.66f);
        jx += 32;
        if (seat.judgeCards.isEmpty()) {
            ui.drawTag(batch, fonts.small, "判定空", jx, y + 8, Math.min(90f, x + w - jx), 22f, false);
        }
        for (MatchSnapshot.CardView jc : seat.judgeCards) {
            if (jx + 62 > x + w) {
                break;
            }
            boolean canPick = isCardCandidate(jc.uid, s);
            ui.drawTag(batch, fonts.small, jc.name.length() > 3 ? jc.name.substring(0, 3) : jc.name,
                    jx, y + 8, 58, 22f, canPick);
            if (canPick) {
                addHit(jx, y + 8, 58, 22, OperationIntent.selectCard(jc.uid));
            }
            jx += 62;
        }
    }

    private boolean isCardCandidate(int uid, MatchSnapshot s) {
        return s.prompt.active && s.prompt.candidateCardUids.contains(uid);
    }

    private void drawMiddleRow(MatchSnapshot s) {
        // 左：战报日志
        ui.drawFrameNinePatch(batch, "res/assets/baseUI/baseComp.atlas", "RankWindowBg1.png", 16, 230, 360, 280, 40, 60);
        ui.drawPanel(batch, 16, 230, 360, 280);
        M2Draw.textScaled(batch, fonts.body, "战报日志", 28, 237, M2Draw.GOLD, 0.9f);
        List<String> logs = s.logLines;
        int from = Math.max(0, logs.size() - 10);
        float ly = 268;
        for (int i = from; i < logs.size(); i++) {
            String line = logs.get(i);
            if (line.length() > 18) {
                line = line.substring(0, 18) + "…";
            }
            M2Draw.textScaled(batch, fonts.small, line, 28, ly, M2Draw.TEXT, 0.84f);
            ly += 20f;
        }

        // 中央：结算预览与选中状态
        ui.drawFrameNinePatch(batch, "res/assets/baseUI/baseComp.atlas", "RankWindowBg1.png", 388, 230, 396, 280, 40, 60);
        ui.drawPanel(batch, 388, 230, 396, 280);
        M2Draw.textScaled(batch, fonts.body, "出牌与结算预览", 400, 237, M2Draw.GOLD, 0.9f);
        MatchSnapshot.CardView preview = null;
        MatchSnapshot.SeatView me = s.viewerSeat();
        if (!s.selectedCardUids.isEmpty() && me != null) {
            for (MatchSnapshot.CardView c : me.handCards) {
                if (c.uid == s.selectedCardUids.get(0)) {
                    preview = c;
                    break;
                }
            }
        }
        if (preview == null) {
            preview = s.topDiscard;
        }
        if (preview != null) {
            drawCardFace(preview, 404, 272, 108, 148, s.selectedCardUids.contains(preview.uid), s, false);
        } else {
            M2Draw.rect(batch, white, 404, 272, 108, 148, new Color(0.18f, 0.22f, 0.30f, 1f));
            M2Draw.textScaled(batch, fonts.small, "暂无出牌", 424, 336, M2Draw.MUTED, 0.9f);
        }
        StringBuilder st = new StringBuilder();
        st.append("已选牌：").append(s.selectedCardUids.size()).append(" 张\n");
        st.append("目标座位：").append(s.selectedTargetSeatIds.isEmpty() ? "未选" : s.selectedTargetSeatIds);
        String[] lines = st.toString().split("\n");
        M2Draw.textScaled(batch, fonts.small, lines[0], 528, 280, M2Draw.TEXT, 0.95f);
        M2Draw.textScaled(batch, fonts.small, lines[1], 528, 306, M2Draw.TEXT, 0.95f);
        String title = s.prompt.title;
        M2Draw.wrapped(batch, fonts.small, title, 528, 340, 244, 4, M2Draw.GOLD, 0.92f);
        M2Draw.textScaled(batch, fonts.small, "AI 非法应答：" + s.illegalAiAttempts, 528, 448,
                s.illegalAiAttempts == 0 ? M2Draw.GREEN : M2Draw.RED, 0.95f);

        // 右：牌堆、弃牌堆与资源/快捷键
        drawPileBox(s, 796, 230, false);
        drawPileBox(s, 994, 230, true);
        ui.drawFrameNinePatch(batch, "res/assets/baseUI/baseComp.atlas", "RankWindowBg1.png", 1192, 230, 392, 280, 40, 60);
        ui.drawPanel(batch, 1192, 230, 392, 280);
        M2Draw.textScaled(batch, fonts.body, "资源回退与快捷键", 1204, 237, M2Draw.GOLD, 0.9f);
        M2Draw.wrapped(batch, fonts.small, assets.summaryText(), 1204, 270, 368, 3, M2Draw.TEXT, 0.88f);
        M2Draw.textScaled(batch, fonts.small, "立绘来源（示例座位）：" + firstSeatPortraitSource(s),
                1204, 338, M2Draw.MUTED, 0.88f);
        String guide = "左键：选牌/点座位选目标（点装备/判定区可选卡）\n"
                + "右键手牌：快捷响应出牌（响应出牌意图）\n"
                + "1-9/0：选第 1-10 张手牌 · Enter/空格：确定\n"
                + "Esc：取消 · E：结束阶段 · 点击上方各动作按钮亦可";
        String[] gl = guide.split("\n");
        for (int i = 0; i < gl.length; i++) {
            M2Draw.textScaled(batch, fonts.small, gl[i], 1204, 366 + i * 24, M2Draw.MUTED, 0.9f);
        }
    }

    private String firstSeatPortraitSource(MatchSnapshot s) {
        if (s.seats.isEmpty()) {
            return "-";
        }
        return s.seats.get(0).generalName + "→" + assets.portraitDirOf(s.seats.get(0).generalId);
    }

    private void drawPileBox(MatchSnapshot s, float x, float y, boolean discard) {
        ui.drawFrameNinePatch(batch, "res/assets/baseUI/baseComp.atlas", "RankWindowBg1.png", x, y, 188, 280, 40, 60);
        ui.drawPanel(batch, x, y, 188, 280);
        M2Draw.textScaled(batch, fonts.body, discard ? "弃牌堆" : "牌堆", x + 16, y + 8, M2Draw.GOLD, 0.9f);
        if (discard) {
            if (s.topDiscard != null) {
                drawCardFace(s.topDiscard, x + 42, y + 46, 104, 144, false, s, false);
            } else {
                M2Draw.rect(batch, white, x + 42, y + 46, 104, 144, M2Draw.PANEL2);
                M2Draw.textScaled(batch, fonts.small, "空", x + 86, y + 108, M2Draw.MUTED, 1f);
            }
            M2Draw.textScaled(batch, fonts.small, "共 " + s.discardCount + " 张", x + 54, y + 204, M2Draw.TEXT, 1f);
        } else {
            M2Draw.rect(batch, white, x + 42, y + 46, 104, 144, new Color(0.38f, 0.14f, 0.10f, 1f));
            TextureRegion back = pack.cardBackFrame();
            if (back != null) {
                M2Draw.image(batch, back, x + 42, y + 46, 104, 144);
            }
            M2Draw.border(batch, white, x + 42, y + 46, 104, 144, M2Draw.GOLD, 2.6f);
            M2Draw.textScaled(batch, fonts.title, "牌", x + 80, y + 98, M2Draw.GOLD, 1f);
            M2Draw.textScaled(batch, fonts.small, "剩余 " + s.drawCount + " 张", x + 46, y + 204, M2Draw.TEXT, 1f);
        }
    }

    private void drawSelfPanel(MatchSnapshot s) {
        MatchSnapshot.SeatView me = s.viewerSeat();
        if (me == null) {
            return;
        }
        drawSeatCard(me, 16, 518, 784, 222, true, s);
    }

    private void drawHandArea(MatchSnapshot s) {
        // 操作按钮区：x=812..1584, y=518..740
        ui.drawFrameNinePatch(batch, "res/assets/baseUI/baseComp.atlas", "RankWindowBg1.png", 812, 518, 772, 222, 40, 60);
        ui.drawPanel(batch, 812, 518, 772, 222);
        String label1 = s.prompt.active && s.prompt.requestType.equals("PLAY") ? "出牌" : "确定";
        addIntentButton(label1, 824, 528, 180, 44, OperationIntent.confirm(), true);
        int respUid = pickResponseCardUid(s);
        addIntentButton("响应出牌", 1014, 528, 180, 44, respUid > 0
                ? OperationIntent.respondCard(respUid) : OperationIntent.confirm(), respUid > 0 || s.prompt.active);
        addIntentButton("取消", 1204, 528, 180, 44, OperationIntent.cancel(), true);
        addIntentButton("结束阶段", 1394, 528, 180, 44, OperationIntent.endPhase(), true);

        // 上下文选项/主动技动作按钮（全部预生成 OperationIntent）
        float bx = 824;
        float by = 582;
        Map<String, String> attrs = s.prompt.attrs;
        if (s.prompt.active) {
            if ("fanjian_suit".equals(s.prompt.purpose)) {
                addCtx("黑桃", "SPADE", bx, by);
                addCtx("红桃", "HEART", bx + 186, by);
                addCtx("梅花", "CLUB", bx + 372, by);
                addCtx("方块", "DIAMOND", bx + 558, by);
            } else if ("yaoWu_choice".equals(s.prompt.purpose)) {
                addCtx("回血 1 点", "heal", bx, by);
                addCtx("摸 1 张牌", "draw", bx + 186, by);
            } else if (s.prompt.requestType.equals("PLAY")) {
                MatchSnapshot.SeatView me = s.viewerSeat();
                List<Integer> skills = me != null ? me.skillIds : List.of();
                float cx = bx;
                if ("true".equals(attrs.get("canZhiHeng"))) {
                    cx = placeActionBtn("制衡", "zhiHeng", cx, by);
                }
                if (!attrs.getOrDefault("qiXiUids", "").isEmpty()) {
                    cx = placeActionBtn("奇袭拆", "convertGuohe", cx, by);
                }
                if (!attrs.getOrDefault("guoSeUids", "").isEmpty()) {
                    cx = placeActionBtn("国色乐", "convertLebu", cx, by);
                }
                if (skills.contains(33)) {
                    cx = placeActionBtn("武圣杀", "convert", cx, by);
                }
                if ("true".equals(attrs.get("canJieYin"))) {
                    cx = placeActionBtn("结姻", "jieYin", cx, by);
                }
                if ("true".equals(attrs.get("canFanJian"))) {
                    cx = placeActionBtn("反间", "fanJian", cx, by);
                }
                if ("true".equals(attrs.get("canQingNang"))) {
                    cx = placeActionBtn("青囊", "qingNang", cx, by);
                }
                if ("true".equals(attrs.get("canLiJian"))) {
                    cx = placeActionBtn("离间", "liJian", cx, by);
                }
                if ("true".equals(attrs.get("canKuRou"))) {
                    cx = placeActionBtn("苦肉", "kuRou", cx, by);
                }
                if ("true".equals(attrs.get("canJiJiangPlay"))) {
                    placeActionBtn("激将杀", "jiJiangSha", cx, by);
                }
            }
        }

        String notice = s.notice;
        if (notice != null && !notice.isEmpty()) {
            M2Draw.wrapped(batch, fonts.small, "提示：" + notice, 824, 644, 744, 2, M2Draw.RED, 0.95f);
        } else {
            M2Draw.wrapped(batch, fonts.small, s.prompt.title, 824, 644, 744, 2, M2Draw.GOLD, 0.95f);
        }

        // 手牌区
        ui.drawFrameNinePatch(batch, "res/assets/baseUI/baseComp.atlas", "RankWindowBg1.png", 8, 748, 1584, 148, 40, 60);
        ui.drawPanel(batch, 8, 748, 1584, 148);
        MatchSnapshot.SeatView me = s.viewerSeat();
        List<MatchSnapshot.CardView> hand = me != null ? me.handCards : List.of();
        if (hand.isEmpty()) {
            M2Draw.textScaled(batch, fonts.body, "（当前手牌为空）", 740, 810, M2Draw.MUTED, 1f);
            return;
        }
        int n = hand.size();
        float cw = Math.min(112f, (1552f - (n - 1) * 8f) / n);
        float totalW = cw * n + (n - 1) * 8f;
        float x = (1600f - totalW) / 2f;
        for (int i = 0; i < n; i++) {
            MatchSnapshot.CardView c = hand.get(i);
            boolean sel = s.selectedCardUids.contains(c.uid);
            float cy = sel ? 750 : 764;
            drawCardFace(c, x + i * (cw + 8f), cy, cw, 126, sel, s, true);
        }
    }

    private void addCtx(String label, String option, float x, float y) {
        addIntentButton(label, x, y, 178, 40, OperationIntent.confirmOption(option), true);
    }

    private float placeActionBtn(String label, String action, float x, float y) {
        float w = 88;
        if (x + w > 1580) {
            x = 824;
            y = 626;
        }
        addIntentButton(label, x, y, w, 40, OperationIntent.confirmOption(action), true);
        return x + w + 8;
    }

    private int pickResponseCardUid(MatchSnapshot s) {
        if (!s.selectedCardUids.isEmpty()) {
            return s.selectedCardUids.get(0);
        }
        if (s.prompt.active) {
            MatchSnapshot.SeatView me = s.viewerSeat();
            if (me != null) {
                for (MatchSnapshot.CardView c : me.handCards) {
                    if (s.prompt.candidateCardUids.contains(c.uid)) {
                        return c.uid;
                    }
                }
            }
            for (Integer uid : s.prompt.candidateCardUids) {
                if (uid != null) {
                    return uid;
                }
            }
        }
        return -1;
    }

    private void drawCardFace(MatchSnapshot.CardView c, float x, float y, float w, float h,
                              boolean selected, MatchSnapshot s, boolean handCard) {
        ui.drawFrameNinePatch(batch, "res/assets/baseUI/baseUI.atlas", "DressShowBg.png", x, y, w, h, 20, 20);
        TextureRegion face = pack.cardFaceFrame();
        if (face != null) {
            batch.setColor(0.92f, 0.88f, 0.78f, 0.13f);
            M2Draw.image(batch, face, x + 2, y + 2, w - 4, h - 4);
            batch.setColor(Color.WHITE);
        }
        Color border = selected ? M2Draw.GOLD : new Color(0.55f, 0.40f, 0.22f, 1f);
        M2Draw.border(batch, white, x, y, w, h, border, selected ? 2.8f : 1.4f);
        Color suitColor = c.red ? RED_SUIT : BLACK_SUIT;
        String corner = c.suitSymbol + (c.number > 0 ? String.valueOf(c.number) : "");
        M2Draw.textScaled(batch, fonts.body, corner, x + 5, y + 6, suitColor, 1.05f);
        M2Draw.textScaled(batch, fonts.small, c.suitSymbol, x + w - 22, y + h - 26, suitColor, 0.9f);
        String nm = c.name;
        if (nm.length() <= 2) {
            M2Draw.textScaled(batch, fonts.body, nm, x + Math.max(6, w * 0.22f), y + h * 0.42f, suitColor, 1f);
        } else {
            String line1 = nm.substring(0, 2);
            String line2 = nm.length() > 4 ? nm.substring(2, 4) : nm.substring(2);
            M2Draw.textScaled(batch, fonts.small, line1, x + Math.max(6, w * 0.24f), y + h * 0.34f, suitColor, 1f);
            M2Draw.textScaled(batch, fonts.small, line2, x + Math.max(6, w * 0.24f), y + h * 0.54f, suitColor, 1f);
        }
        if (handCard) {
            int idx = s.viewerSeat() != null ? s.viewerSeat().handCards.indexOf(c) : -1;
            M2Draw.textScaled(batch, fonts.small, "[" + ((idx % 10 + 1) % 10 == 0 ? 0 : (idx % 10 + 1)) + "]",
                    x + w - 28, y + 4, new Color(0.3f, 0.3f, 0.3f, 1f), 0.8f);
        }
        // 响应类提示下非候选手牌加半透明暗罩，提示当前不可用
        if (handCard && s.prompt.active && !"PLAY".equals(s.prompt.requestType)
                && !s.prompt.candidateCardUids.contains(c.uid)) {
            batch.setColor(0.05f, 0.05f, 0.08f, 0.52f);
            batch.draw(white, x, 900 - y - h, w, h);
            batch.setColor(Color.WHITE);
        }
        addHit(x, y, w, h, OperationIntent.selectCard(c.uid));
        // 手牌卡区域叠加右键意图由 handleRightClick 处理
    }

    private void addIntentButton(String label, float x, float y, float w, float h,
                                 OperationIntent intent, boolean enabled) {
        Color bg = enabled ? new Color(0.30f, 0.23f, 0.16f, 1f) : new Color(0.2f, 0.2f, 0.22f, 1f);
        ui.drawFrameNinePatch(batch, "res/assets/baseUI/baseUI.atlas",
                enabled ? "window_btn_normal.png" : "window_cancel_btn_normal.png", x, y, w, h, 32, 10);
        M2Draw.textScaled(batch, fonts.body, label, x + Math.max(8, (w - label.length() * 19) / 2f),
                y + (h - 20) / 2f - 2, enabled ? M2Draw.TEXT : M2Draw.MUTED, 0.95f);
        if (enabled && intent != null) {
            addHit(x, y, w, h, intent);
        }
    }

    private void addHit(float x, float y, float w, float h, OperationIntent intent) {
        HitBox b = new HitBox();
        b.x = x;
        b.y = y;
        b.w = w;
        b.h = h;
        b.intent = intent;
        hitBoxes.add(b);
    }

    private void addNav(String label, float x, float y, float w, float h, Runnable action) {
        M2Draw.rect(batch, white, x, y, w, h, new Color(0.22f, 0.25f, 0.32f, 1f));
        M2Draw.border(batch, white, x, y, w, h, M2Draw.GOLD_DIM, 1.2f);
        M2Draw.textScaled(batch, fonts.small, label, x + 14, y + 8, M2Draw.TEXT, 1f);
        if (action != null) {
            NavBox nb = new NavBox();
            nb.x = x;
            nb.y = y;
            nb.w = w;
            nb.h = h;
            nb.action = action;
            navBoxes.add(nb);
        }
    }

    private void drawSettlement(MatchSnapshot s) {
        hitBoxes.clear();
        M2Draw.rect(batch, white, 0, 0, 1600, 900, new Color(0.04f, 0.05f, 0.09f, 0.88f));
        ui.drawFrameNinePatch(batch, "res/assets/baseUI/baseComp.atlas", "RankWindowBg1.png", 360, 132, 880, 632, 40, 60);
        ui.drawPanel(batch, 360, 132, 880, 632);
        M2Draw.border(batch, white, 360, 132, 880, 632, M2Draw.GOLD, 3f);
        String head = s.gameOver ? s.winnerCamp : "对局保护结束（" + s.finishNote + "）";
        M2Draw.text(batch, fonts.title, head, 420, 160, M2Draw.GOLD);
        String meId = s.viewerSeat() != null ? s.viewerSeat().identityText() : "-";
        M2Draw.textScaled(batch, fonts.body, "你的身份：" + meId + " · 回合数 " + s.round
                + " · AI 非法应答 " + s.illegalAiAttempts, 420, 212, M2Draw.TEXT, 1f);
        M2Draw.textScaled(batch, fonts.small, s.gameOver ? ("胜负判定：" + s.gameOverReason) : "未分胜负对局已自动停止，可返回大厅或再来一局",
                420, 248, M2Draw.MUTED, 1f);
        M2Draw.rect(batch, white, 420, 284, 760, 2, M2Draw.GOLD_DIM);
        M2Draw.textScaled(batch, fonts.body, "身份揭示（座位 · 武将 · 势力 · 真实身份）", 420, 298, M2Draw.GOLD, 0.95f);

        float ry = 338;
        for (MatchSnapshot.SeatView seat : s.seats) {
            String row = "座位 " + seat.seatId + "：" + seat.generalName + "（" + seat.countryText()
                    + "势力） —— 身份：" + seat.identityText() + (seat.dead ? " · 已阵亡" : " · 存活");
            Color c = seat.seatId == s.viewerSeatId ? M2Draw.GOLD : M2Draw.TEXT;
            M2Draw.textScaled(batch, fonts.body, row, 436, ry, c, 0.98f);
            ry += 34f;
        }
        // 身份揭示完成后所有 identityHidden 应为 false（正常 gameOver 路径）
        addNav("再来一局", 480, 696, 220, 52, onRestart);
        addNav("返回大厅", 760, 696, 220, 52, onBackHall);
    }

    /** 鼠标左键（顶左坐标，已做 viewport 换算）：命中导航按钮或操作意图按钮，只派发意图/导航回调。 */
    public boolean handleLeftDown(float topLeftX, float topLeftY) {
        for (int i = navBoxes.size() - 1; i >= 0; i--) {
            NavBox nb = navBoxes.get(i);
            if (inside(nb.x, nb.y, nb.w, nb.h, topLeftX, topLeftY)) {
                nb.action.run();
                return true;
            }
        }
        for (int i = hitBoxes.size() - 1; i >= 0; i--) {
            HitBox hb = hitBoxes.get(i);
            if (inside(hb.x, hb.y, hb.w, hb.h, topLeftX, topLeftY)) {
                if (intentSink != null && hb.intent != null) {
                    intentSink.accept(hb.intent);
                }
                return true;
            }
        }
        return false;
    }

    /** 鼠标右键手牌 -> 快捷“响应出牌”意图（立即打出该手牌响应）。 */
    public boolean handleRightDown(float topLeftX, float topLeftY) {
        if (lastSnapshot == null) {
            return false;
        }
        MatchSnapshot.SeatView me = lastSnapshot.viewerSeat();
        if (me == null) {
            return false;
        }
        int n = me.handCards.size();
        if (n == 0) {
            return false;
        }
        float cw = Math.min(112f, (1552f - (n - 1) * 8f) / n);
        float totalW = cw * n + (n - 1) * 8f;
        float startX = (1600f - totalW) / 2f;
        for (int i = 0; i < n; i++) {
            MatchSnapshot.CardView c = me.handCards.get(i);
            boolean sel = lastSnapshot.selectedCardUids.contains(c.uid);
            float cy = sel ? 750 : 764;
            if (inside(startX + i * (cw + 8f), cy, cw, 126, topLeftX, topLeftY)) {
                intentSink.accept(OperationIntent.respondCard(c.uid));
                return true;
            }
        }
        return false;
    }

    /** 键盘输入 -> 全部映射为操作意图或导航意图（不在此处直接触碰规则）。 */
    public boolean handleKey(int keycode, int keyEsc, int keyEnter, int keySpace, int keyE, int keyR) {
        if (lastSnapshot != null && isEndScreen(lastSnapshot)) {
            if (keycode == keyR) {
                if (onRestart != null) {
                    onRestart.run();
                }
                return true;
            }
            if (keycode == keyEsc) {
                if (onBackHall != null) {
                    onBackHall.run();
                }
                return true;
            }
        }
        if (keycode == keyEsc) {
            intentSink.accept(OperationIntent.cancel());
            return true;
        }
        if (keycode == keyEnter || keycode == keySpace) {
            intentSink.accept(OperationIntent.confirm());
            return true;
        }
        if (keycode == keyE) {
            intentSink.accept(OperationIntent.endPhase());
            return true;
        }
        // libGDX NUM_0=7..NUM_9=16；主键盘数字与符号键区一致由 keycode 计算
        if (keycode >= 7 && keycode <= 16) {
            int idx = keycode == 7 ? 9 : (keycode - 8);
            MatchSnapshot.SeatView me = lastSnapshot != null ? lastSnapshot.viewerSeat() : null;
            if (me != null && idx >= 0 && idx < me.handCards.size()) {
                intentSink.accept(OperationIntent.selectCard(me.handCards.get(idx).uid));
            }
            return true;
        }
        return false;
    }

    private static boolean inside(float bx, float by, float bw, float bh, float px, float py) {
        return px >= bx && px <= bx + bw && py >= by && py <= by + bh;
    }
}
