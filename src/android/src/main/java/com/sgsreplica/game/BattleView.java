package com.sgsreplica.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.session.MatchSession;
import com.sgsreplica.core.sgs.session.MatchSetup;
import com.sgsreplica.core.sgs.session.MatchSnapshot;
import com.sgsreplica.core.sgs.session.OperationIntent;
import java.util.Collections;
import java.util.List;

/**
 * 真实对局页：core MatchSession 驱动 5 人/4 人身份局，真人出牌 + AI 自动行动。
 *
 * <p>操作路径：点手牌选中 → 点目标座位 → 确定；响应阶段（闪/杀/桃/无懈）点候选牌直接响应；
 * 出牌阶段可「结束出牌」。所有操作只经 {@link MatchSession#submitIntent} 投递意图。
 */
final class BattleView {
    private final AndroidHallGame g;
    private final UiKit ui;
    private final BitmapFont f;

    private MatchSession session;
    private MatchSnapshot snap;
    private String modeName = "经典场";
    private int playerCount = 5;
    private long seed = 20261231L;
    private boolean auto = false;

    BattleView(AndroidHallGame game) {
        this.g = game;
        this.ui = game.ui;
        this.f = game.bodyFont;
    }

    // ================= 生命周期 =================

    boolean start(String mode, int count) {
        stop();
        modeName = mode == null ? "经典场" : mode;
        playerCount = count == 4 ? 4 : 5;
        seed = System.currentTimeMillis() % 999983L;
        try {
            MatchSetup setup = new MatchSetup(playerCount, seed, Collections.emptyList(), 0, true);
            session = new MatchSession(setup);
            session.setAutoPlay(false);
            auto = false;
            session.startAsync();
            snap = session.getSnapshot();
            return true;
        } catch (Throwable t) {
            Gdx.app.error("Geweisha", "battle start failed", t);
            session = null;
            snap = null;
            return false;
        }
    }

    void stop() {
        if (session != null) {
            try {
                session.close();
            } catch (RuntimeException ignored) {
                // 关闭失败不影响返回大厅
            }
            session = null;
        }
        snap = null;
        auto = false;
    }

    void step(float dt) {
        if (session != null) {
            snap = session.getSnapshot();
        }
    }

    boolean setAuto(boolean value) {
        auto = value;
        if (session != null) {
            session.setAutoPlay(value);
            return true;
        }
        return false;
    }

    // ================= 绘制 =================

    void draw() {
        if (!ui.drawCover("hall_orig/art/panel_battle.png", 0, 0, 1920, 1080)) {
            ui.rect(0, 0, 1920, 1080, UiKit.INK);
        }
        ui.rect(0, 0, 1920, 1080, new Color(0.02f, 0.015f, 0.01f, 0.62f));
        if (snap == null) {
            ui.textC(f, 0.8f, UiKit.GOLD_HI, 960, 560, "正在进入对局…");
            return;
        }
        drawTopBar();
        drawSeats();
        drawCenter();
        drawPlayerArea();
        if (snap.gameOver) drawGameOver();
    }

    private void drawTopBar() {
        ui.rect(0, 1080 - 64, 1920, 64, new Color(0.03f, 0.02f, 0.015f, 0.9f));
        ui.sepLine(0, 64, 1920, new Color(0.784f, 0.643f, 0.361f, 0.25f));
        ui.panelTop(ui.buttonNp, 18, 10, 128, 44);
        ui.textC(f, 0.36f, UiKit.GOLD_HI, 82, 1080 - 39, "‹ 返回大厅");
        ui.text(f, 0.56f, UiKit.GOLD_HI, 170, 1080 - 42, modeName + " · " + playerCount + " 人身份局");
        ui.text(f, 0.34f, UiKit.SAND, 560, 1080 - 40, "第 " + snap.round + " 轮 · " + MatchSnapshot.phaseLabel(snap.phase));
        ui.text(f, 0.34f, UiKit.SAND, 900, 1080 - 40, "牌堆 " + snap.drawCount + " · 弃牌 " + snap.discardCount);
        boolean myTurn = snap.prompt != null && snap.prompt.active && snap.prompt.seatId == snap.viewerSeatId;
        ui.text(f, 0.34f, myTurn ? UiKit.GOLD_HI : UiKit.MUTED, 1180, 1080 - 40, myTurn ? "轮到你行动" : "等待其他玩家…");
        if (auto) {
            ui.panelTop(ui.buttonOnNp, 1400, 12, 160, 40);
            ui.textC(f, 0.32f, new Color(0x2b1a0bff), 1480, 1080 - 39, "托管中");
        }
        ui.panelTop(ui.buttonNp, 1580, 10, 150, 44);
        ui.textC(f, 0.34f, UiKit.CREAM, 1655, 1080 - 39, auto ? "取消托管" : "托管演示");
        ui.panelTop(ui.buttonNp, 1746, 10, 150, 44);
        ui.textC(f, 0.34f, UiKit.CREAM, 1821, 1080 - 39, "返回大厅");
    }

    private void drawSeats() {
        List<MatchSnapshot.SeatView> seats = snap.seats;
        int oppCount = 0;
        for (MatchSnapshot.SeatView s : seats) if (s.seatId != snap.viewerSeatId) oppCount++;
        if (oppCount == 0) return;
        float w = 340, h = 150, gap = 40;
        float total = oppCount * w + (oppCount - 1) * gap;
        float x = (1920 - total) / 2f, dy = 86;
        int idx = 0;
        for (MatchSnapshot.SeatView s : seats) {
            if (s.seatId == snap.viewerSeatId) continue;
            float sx = x + idx * (w + gap);
            idx++;
            boolean current = snap.currentSeatId == s.seatId && !snap.gameOver;
            boolean target = snap.selectedTargetSeatIds != null && snap.selectedTargetSeatIds.contains(s.seatId);
            ui.panelTop(current || target ? ui.panelHiNp : ui.panelNp, sx, dy, w, h);
            if (current) ui.rectTop(sx, dy, w, 4, UiKit.GOLD_HI);
            if (target) ui.rectTop(sx, dy + h - 4, w, 4, UiKit.JADE);
            if (s.dead) {
                ui.rectTop(sx, dy, w, h, new Color(0f, 0f, 0f, 0.62f));
            }
            // 印章头像
            float cx = sx + 62, cy = 1080 - dy - 70;
            ui.diamond(cx, cy, 76, new Color(0.784f, 0.643f, 0.361f, 0.6f));
            ui.diamond(cx, cy, 70, new Color(0.10f, 0.07f, 0.05f, 0.95f));
            String gn = s.generalName == null || s.generalName.isEmpty() ? "将" : s.generalName.substring(0, 1);
            ui.textC(f, 0.82f, UiKit.GOLD_HI, cx, cy + 15, gn);
            // 文本
            ui.text(f, 0.52f, s.dead ? UiKit.MUTED : UiKit.CREAM, sx + 112, 1080 - dy - 36, s.generalName);
            String idt = s.identityText();
            Color idc = s.identityHidden ? UiKit.MUTED : new Color(0xd8b476ff);
            ui.text(f, 0.30f, idc, sx + 112, 1080 - dy - 66, (s.identityHidden ? "身份 " : "身份 ") + (idt == null ? "?" : idt));
            Color hpc = s.hp <= 1 ? UiKit.RED_ALERT : UiKit.GOLD_HI;
            ui.text(f, 0.38f, hpc, sx + 112, 1080 - dy - 98, "体力 " + Math.max(0, s.hp) + " / " + s.maxHp);
            ui.text(f, 0.30f, UiKit.SAND, sx + 112, 1080 - dy - 128, "手牌 " + s.handCount + (s.dead ? " · 阵亡" : ""));
            if (current) {
                ui.textR(f, 0.28f, UiKit.JADE, sx + w - 16, 1080 - dy - 34, "行动中");
            }
        }
    }

    private void drawCenter() {
        // 提示
        ui.panelTop(ui.panelNp, 300, 268, 1320, 128);
        String title = snap.prompt != null && snap.prompt.title != null && !snap.prompt.title.isEmpty()
                ? snap.prompt.title : "对局进行中…";
        ui.textC(f, 0.50f, UiKit.GOLD_HI, 960, 1080 - 320, ui.fit(f, 0.50f, title, 1240));
        String notice = snap.notice == null ? "" : snap.notice;
        if (!notice.isEmpty()) {
            ui.textC(f, 0.34f, UiKit.JADE, 960, 1080 - 366, ui.fit(f, 0.34f, notice, 1240));
        } else if (snap.prompt != null && snap.prompt.active) {
            String rt = snap.prompt.requestType == null ? "" : snap.prompt.requestType;
            String hint = "PLAY".equals(rt) ? "点击手牌选择，再点目标座位，最后按「确定」；也可直接「结束出牌」"
                    : "CHOOSE_CARDS".equals(rt) ? "按提示选择 " + snap.prompt.minCount + "~" + snap.prompt.maxCount + " 张牌后按「确定」"
                    : "CONFIRM".equals(rt) ? "是否发动/确认？请按「确定」或「取消」"
                    : "请选择一张响应牌（点击即出牌），或按「取消」放弃";
            ui.textC(f, 0.32f, UiKit.SAND, 960, 1080 - 366, ui.fit(f, 0.32f, hint, 1240));
        }
        // 日志
        ui.panelTop(ui.panelNp, 300, 408, 780, 220);
        ui.text(f, 0.36f, UiKit.GOLD, 322, 1080 - 438, "战报");
        ui.sepLine(322, 452, 736, new Color(0.784f, 0.643f, 0.361f, 0.22f));
        List<String> logs = snap.logLines;
        if (logs != null) {
            int from = Math.max(0, logs.size() - 5);
            for (int i = 0; i < 5 && from + i < logs.size(); i++) {
                String line = ui.fit(f, 0.34f, logs.get(from + i), 736);
                ui.text(f, 0.34f, i == logs.size() - from - 1 ? UiKit.CREAM : UiKit.SAND, 322, 1080 - 482 - i * 32, line);
            }
        }
        // 弃牌堆顶牌
        ui.panelTop(ui.panelNp, 1100, 408, 520, 220);
        ui.text(f, 0.30f, UiKit.GOLD, 1122, 1080 - 438, "弃牌堆");
        if (snap.topDiscard != null) {
            drawMiniCard(snap.topDiscard, 1150, 470, 96, 128, false, false, true);
            ui.text(f, 0.34f, UiKit.CREAM, 1280, 1080 - 520, snap.topDiscard.name);
            ui.text(f, 0.28f, UiKit.SAND, 1280, 1080 - 556, "点数 " + snap.topDiscard.cornerText());
        } else {
            ui.text(f, 0.30f, UiKit.MUTED, 1150, 1080 - 500, "暂无弃牌");
        }
    }

    private void drawPlayerArea() {
        MatchSnapshot.SeatView me = null;
        for (MatchSnapshot.SeatView s : snap.seats) if (s.seatId == snap.viewerSeatId) me = s;
        ui.panelTop(ui.panelHiNp, 24, 648, 1872, 414);
        if (me == null) return;
        // 左侧武将信息
        float cx = 104, cy = 1080 - 720;
        ui.diamond(cx, cy, 96, new Color(0.784f, 0.643f, 0.361f, 0.62f));
        ui.diamond(cx, cy, 88, new Color(0.10f, 0.07f, 0.05f, 0.95f));
        String gn = me.generalName == null || me.generalName.isEmpty() ? "将" : me.generalName.substring(0, 1);
        ui.textC(f, 1.05f, UiKit.GOLD_HI, cx, cy + 18, gn);
        ui.text(f, 0.62f, UiKit.GOLD_HI, 170, 1080 - 700, me.generalName);
        ui.text(f, 0.34f, UiKit.SAND, 170, 1080 - 736, "身份 " + (me.identityText() == null ? "?" : me.identityText()));
        Color hpc = me.hp <= 1 ? UiKit.RED_ALERT : UiKit.GOLD_HI;
        ui.text(f, 0.44f, hpc, 170, 1080 - 778, "体力 " + Math.max(0, me.hp) + " / " + me.maxHp);
        String[] skills = CodexView.skillsOf(me.generalId);
        if (skills != null && skills.length > 0) {
            StringBuilder sb = new StringBuilder("技能：");
            for (int i = 0; i < skills.length; i++) {
                if (i > 0) sb.append(" · ");
                sb.append(skills[i]);
            }
            ui.text(f, 0.30f, UiKit.JADE, 78, 1080 - 830, ui.fit(f, 0.30f, sb.toString(), 330));
        }
        ui.text(f, 0.28f, UiKit.MUTED, 78, 1080 - 870, me.handCount + " 张手牌" + (snap.autoPlay ? " · 托管中" : ""));

        // 手牌区
        List<MatchSnapshot.CardView> hand = me.handCards;
        float areaX = 430, areaW = 1100;
        if (hand != null && !hand.isEmpty()) {
            int n = hand.size();
            float cardW = n <= 9 ? 110 : 100;
            float cardH = cardW * 1.40f;
            float gap = n <= 9 ? 10 : 4;
            float total = n * cardW + (n - 1) * gap;
            if (total > areaW) {
                cardW = (areaW - (n - 1) * gap) / n;
                cardH = cardW * 1.40f;
                total = areaW;
            }
            float startX = areaX + (areaW - total) / 2f;
            float baseDy = 1080 - (cardH + 20) - 80; // 卡牌底边距离底部 80
            boolean viewerPrompt = snap.prompt != null && snap.prompt.active && snap.prompt.seatId == snap.viewerSeatId;
            boolean hasCandidates = viewerPrompt && snap.prompt.candidateCardUids != null && !snap.prompt.candidateCardUids.isEmpty();
            for (int i = 0; i < n; i++) {
                MatchSnapshot.CardView c = hand.get(i);
                boolean selected = snap.selectedCardUids != null && snap.selectedCardUids.contains(c.uid);
                boolean candidate = !hasCandidates || snap.prompt.candidateCardUids.contains(c.uid);
                float x = startX + i * (cardW + gap);
                float dy = baseDy - (selected ? 24 : 0);
                drawCard(c, x, dy, cardW, cardH, selected, candidate, viewerPrompt);
            }
        } else {
            ui.textC(f, 0.36f, UiKit.MUTED, areaX + areaW / 2, 1080 - 880, "暂无手牌");
        }

        // 右侧按钮列
        float bx = 1570, bw = 290, bh = 56;
        boolean viewerPrompt = snap.prompt != null && snap.prompt.active && snap.prompt.seatId == snap.viewerSeatId;
        String rt = snap.prompt == null || snap.prompt.requestType == null ? "" : snap.prompt.requestType;
        boolean canConfirm = viewerPrompt && !"SHAN".equals(rt) && !"SHA".equals(rt) && !"PEACH".equals(rt) && !"NULLIFICATION".equals(rt);
        drawButton("确定", bx, 672, bw, bh, canConfirm, true);
        drawButton("取消", bx, 740, bw, bh, viewerPrompt, false);
        drawButton("结束出牌", bx, 808, bw, bh, viewerPrompt && "PLAY".equals(rt), false);
        drawButton("返回大厅", bx, 900, bw, bh, true, false);
        ui.textC(f, 0.28f, UiKit.SAND, bx + bw / 2, 1080 - 990, snap.gameOver ? "对局已结束" : "点击手牌 / 目标座位进行操作");
    }

    private void drawButton(String label, float x, float dy, float w, float h, boolean active, boolean primary) {
        boolean hi = active && primary;
        ui.panelTop(hi ? ui.buttonOnNp : ui.buttonNp, x, dy, w, h);
        ui.textC(f, 0.42f, hi ? new Color(0x2b1a0bff) : (active ? UiKit.GOLD_HI : UiKit.MUTED),
                x + w / 2, 1080 - dy - 37, label);
    }

    private void drawCard(MatchSnapshot.CardView c, float x, float dy, float w, float h, boolean selected, boolean candidate, boolean active) {
        float y = 1080 - dy - h;
        if (selected) {
            ui.panelTop(ui.buttonOnNp, x - 4, dy - 4, w + 8, h + 8);
        } else if (candidate && active) {
            ui.panelTop(ui.buttonNp, x - 2, dy - 2, w + 4, h + 4);
        }
        ui.draw9(ui.cardNp, x, y, w, h);
        if (!candidate) {
            ui.rect(x, y, w, h, new Color(0.04f, 0.03f, 0.02f, 0.55f));
        }
        Color suit = c.red ? new Color(0xa3241cff) : new Color(0x1b1b1bff);
        // 左上角点数花色
        ui.text(f, 0.36f, suit, x + 8, y + h - 10, c.cornerText());
        // 牌名（居中，自动缩小）
        String name = c.name == null ? "?" : c.name;
        float scale = 0.56f;
        if (ui.textW(f, scale, name) > w - 14) scale = 0.42f;
        if (ui.textW(f, scale, name) > w - 14) scale = 0.34f;
        // 竖排单字更适合长牌名
        if (name.length() >= 3 && ui.textW(f, scale, name) > w - 14) {
            float ty = y + h - 44;
            for (int i = 0; i < name.length() && i < 4; i++) {
                ui.textC(f, 0.40f, new Color(0x2a1c10ff), x + w / 2, ty - i * 26, name.substring(i, i + 1));
            }
        } else {
            ui.textC(f, scale, new Color(0x2a1c10ff), x + w / 2, y + h / 2f + 8, name);
        }
        if (selected) {
            ui.rectTop(x, dy + h - 1, w, 3, UiKit.GOLD_HI);
        }
    }

    private void drawMiniCard(MatchSnapshot.CardView c, float dx, float dy, float w, float h, boolean selected, boolean candidate, boolean active) {
        float y = 1080 - dy - h;
        ui.draw9(ui.cardNp, dx, y, w, h);
        Color suit = c.red ? new Color(0xa3241cff) : new Color(0x1b1b1bff);
        ui.text(f, 0.30f, suit, dx + 6, y + h - 8, c.cornerText());
        ui.textC(f, 0.44f, new Color(0x2a1c10ff), dx + w / 2, y + h / 2f, c.name);
    }

    private void drawGameOver() {
        ui.rect(0, 0, 1920, 1080, new Color(0f, 0f, 0f, 0.72f));
        ui.panelTop(ui.panelHiNp, 520, 250, 880, 520);
        ui.textC(f, 0.60f, UiKit.GOLD_HI, 960, 1080 - 320, "对局结束");
        String result = viewerWon() ? "胜利" : "失败";
        Color rc = viewerWon() ? UiKit.GOLD_HI : new Color(0xb86a5eff);
        ui.textC(g.titleFont, 0.86f, rc, 960, 1080 - 460, result);
        String camp = snap.winnerCamp == null ? "" : snap.winnerCamp;
        ui.textC(f, 0.42f, UiKit.CREAM, 960, 1080 - 520, "胜方：" + (camp.isEmpty() ? "—" : camp));
        String reason = snap.gameOverReason == null ? "" : snap.gameOverReason;
        if (!reason.isEmpty()) {
            ui.textC(f, 0.32f, UiKit.SAND, 960, 1080 - 566, ui.fit(f, 0.32f, "原因：" + reason, 800));
        }
        // 揭示身份
        StringBuilder sb = new StringBuilder();
        for (MatchSnapshot.SeatView s : snap.seats) {
            if (sb.length() > 0) sb.append("  ");
            sb.append(s.seatId + "号[").append(s.generalName).append("·").append(s.identityText() == null ? "?" : s.identityText()).append("]");
        }
        ui.textC(f, 0.28f, UiKit.MUTED, 960, 1080 - 606, ui.fit(f, 0.28f, sb.toString(), 820));
        ui.panelTop(ui.buttonOnNp, 600, 650, 320, 64);
        ui.textC(f, 0.44f, new Color(0x2b1a0bff), 760, 1080 - 692, "再来一局");
        ui.panelTop(ui.buttonNp, 1000, 650, 320, 64);
        ui.textC(f, 0.44f, UiKit.CREAM, 1160, 1080 - 692, "返回大厅");
    }

    /** 玩家所在阵营与胜方一致即胜利（gameOver 时 identity 全部揭示）。 */
    private boolean viewerWon() {
        Identity mine = null;
        for (MatchSnapshot.SeatView s : snap.seats) {
            if (s.seatId == snap.viewerSeatId) mine = s.identity;
        }
        if (mine == null || snap.winner == null) return false;
        if (snap.winner == mine) return true;
        boolean winnerIsLordSide = snap.winner == Identity.LORD;
        boolean mineIsLordSide = mine == Identity.LORD || mine == Identity.LOYALIST;
        boolean winnerIsRebelSide = snap.winner == Identity.REBEL;
        boolean mineIsRebelSide = mine == Identity.REBEL;
        return (winnerIsLordSide && mineIsLordSide) || (winnerIsRebelSide && mineIsRebelSide);
    }

    // ================= 输入 =================

    boolean tap(float tx, float ty) {
        if (snap == null || session == null) return false;
        // 顶栏按钮
        if (ui.hit(tx, ty, 18, 8, 134, 48)) {
            stop();
            g.go(AndroidHallGame.Page.HALL);
            return true;
        }
        if (ui.hit(tx, ty, 1580, 8, 154, 48)) {
            auto = !auto;
            session.setAutoPlay(auto);
            g.showToast(auto ? "已开启托管演示：由 AI 代打本局" : "已取消托管");
            return true;
        }
        if (ui.hit(tx, ty, 1746, 8, 154, 48)) {
            stop();
            g.go(AndroidHallGame.Page.HALL);
            return true;
        }
        // 结束面板按钮
        if (snap.gameOver) {
            if (ui.hit(tx, ty, 600, 650, 320, 64)) {
                start(modeName, playerCount);
                return true;
            }
            if (ui.hit(tx, ty, 1000, 650, 320, 64)) {
                stop();
                g.go(AndroidHallGame.Page.HALL);
                return true;
            }
            return true;
        }
        // 底部按钮
        if (ui.hit(tx, ty, 1570, 672, 290, 56)) { doConfirm(); return true; }
        if (ui.hit(tx, ty, 1570, 740, 290, 56)) { doCancel(); return true; }
        if (ui.hit(tx, ty, 1570, 808, 290, 56)) { doEndTurn(); return true; }
        if (ui.hit(tx, ty, 1570, 900, 290, 56)) {
            stop();
            g.go(AndroidHallGame.Page.HALL);
            return true;
        }
        // 手牌
        int cardIdx = cardAt(tx, ty);
        if (cardIdx >= 0) {
            tapCard(cardIdx);
            return true;
        }
        // 对手座位
        int seatIdx = seatAt(tx, ty);
        if (seatIdx >= 0) {
            tapSeat(seatIdx);
            return true;
        }
        return true;
    }

    private int cardAt(float tx, float ty) {
        MatchSnapshot.SeatView me = null;
        for (MatchSnapshot.SeatView s : snap.seats) if (s.seatId == snap.viewerSeatId) me = s;
        if (me == null || me.handCards == null || me.handCards.isEmpty()) return -1;
        int n = me.handCards.size();
        float cardW = n <= 9 ? 110 : 100;
        float gap = n <= 9 ? 10 : 4;
        float total = n * cardW + (n - 1) * gap;
        if (total > 1100) {
            cardW = (1100 - (n - 1) * gap) / n;
            total = 1100;
        }
        float cardH = cardW * 1.40f;
        float startX = 430 + (1100 - total) / 2f;
        float baseDy = 1080 - (cardH + 20) - 80;
        for (int i = 0; i < n; i++) {
            float x = startX + i * (cardW + gap);
            float dy = baseDy - (snap.selectedCardUids != null && snap.selectedCardUids.contains(me.handCards.get(i).uid) ? 24 : 0);
            if (ui.hit(tx, ty, x - 4, dy - 4, cardW + 8, cardH + 8)) return i;
        }
        return -1;
    }

    private int seatAt(float tx, float ty) {
        List<MatchSnapshot.SeatView> seats = snap.seats;
        int oppCount = 0;
        for (MatchSnapshot.SeatView s : seats) if (s.seatId != snap.viewerSeatId) oppCount++;
        if (oppCount == 0) return -1;
        float w = 340, h = 150, gap = 40;
        float total = oppCount * w + (oppCount - 1) * gap;
        float x = (1920 - total) / 2f, dy = 86;
        int idx = 0;
        for (MatchSnapshot.SeatView s : seats) {
            if (s.seatId == snap.viewerSeatId) continue;
            float sx = x + idx * (w + gap);
            idx++;
            if (ui.hit(tx, ty, sx, dy, w, h)) return s.seatId;
        }
        return -1;
    }

    private boolean viewerPrompt() {
        return snap != null && snap.prompt != null && snap.prompt.active
                && snap.prompt.seatId == snap.viewerSeatId;
    }

    void tapCard(int index) {
        if (snap == null || session == null) return;
        if (snap.gameOver || !viewerPrompt()) {
            if (!snap.gameOver) g.showToast("等待其他玩家行动…");
            return;
        }
        MatchSnapshot.SeatView me = null;
        for (MatchSnapshot.SeatView s : snap.seats) if (s.seatId == snap.viewerSeatId) me = s;
        if (me == null || me.handCards == null || index < 0 || index >= me.handCards.size()) return;
        MatchSnapshot.CardView c = me.handCards.get(index);
        String rt = snap.prompt.requestType == null ? "" : snap.prompt.requestType;
        if ("PLAY".equals(rt) || "CHOOSE_CARDS".equals(rt)) {
            session.submitIntent(OperationIntent.selectCard(c.uid));
        } else if ("SHAN".equals(rt) || "SHA".equals(rt) || "PEACH".equals(rt) || "NULLIFICATION".equals(rt)) {
            session.submitIntent(OperationIntent.respondCard(c.uid));
        } else {
            g.showToast("当前需要确认或取消，请使用右侧按钮");
        }
    }

    void tapSeat(int seatId) {
        if (snap == null || session == null || snap.gameOver) return;
        if (!viewerPrompt()) {
            g.showToast("等待其他玩家行动…");
            return;
        }
        session.submitIntent(OperationIntent.selectTarget(seatId));
    }

    void debugConfirm() { doConfirm(); }
    void debugCancel() { doCancel(); }
    void debugEndTurn() { doEndTurn(); }
    void debugTapCard(int i) { tapCard(i); }
    void debugTapSeat(int seatId) { tapSeat(seatId); }

    void doConfirm() {
        if (session == null || snap == null) return;
        if (snap.gameOver) return;
        if (!viewerPrompt()) { g.showToast("当前无需确认"); return; }
        session.submitIntent(OperationIntent.confirm());
    }

    void doCancel() {
        if (session == null || snap == null) return;
        if (snap.gameOver) return;
        if (!viewerPrompt()) return;
        session.submitIntent(OperationIntent.cancel());
    }

    void doEndTurn() {
        if (session == null || snap == null) return;
        if (snap.gameOver) return;
        if (!viewerPrompt()) return;
        String rt = snap.prompt.requestType == null ? "" : snap.prompt.requestType;
        if (!"PLAY".equals(rt)) return;
        session.submitIntent(OperationIntent.endPhase());
    }

    /** 自动化测试：输出对局状态摘要。 */
    String statusLine() {
        if (snap == null) return "NO_SESSION";
        boolean vp = viewerPrompt();
        String rt = snap.prompt == null || snap.prompt.requestType == null ? "" : snap.prompt.requestType;
        int hand = 0;
        for (MatchSnapshot.SeatView s : snap.seats) if (s.seatId == snap.viewerSeatId) hand = s.handCount;
        return "round=" + snap.round + " phase=" + snap.phase + " over=" + snap.gameOver
                + " viewerPrompt=" + vp + " req=" + rt + " hand=" + hand
                + " roundOk=" + snap.seats.size();
    }

    boolean isGameOver() {
        return snap != null && snap.gameOver;
    }

    void dispose() {
        stop();
    }
}
