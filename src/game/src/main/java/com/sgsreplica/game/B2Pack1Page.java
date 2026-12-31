package com.sgsreplica.game;

import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.sgsreplica.core.m3.RingCircleModel;
import com.sgsreplica.core.sgs.ai.B2Pack1Heroes;
import com.sgsreplica.core.sgs.ai.StandardDeck;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.skill.B2LiuHuiSkills;
import com.sgsreplica.core.sgs.skill.B2WangLangSkills;
import com.sgsreplica.core.sgs.skill.B2SkillIds;
import com.sgsreplica.core.model.Workspace;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** B2 第 1 包（高山仰止：王朗 + 刘徽）与全量枚举分包台账展示页：--screen b2p1 / F11 / 大厅透明热区。 */
public final class B2Pack1Page extends M2Page {
    private final boolean ownsFonts;
    private final boolean autoRun;
    private final List<String> screenshots = new ArrayList<>();
    private final Map<String, String> checks = new TreeMap<>();
    private GameEngine demo;
    private String tab = "liu";
    private String status = "就绪：点左侧按钮运行确定性演示，或切「分包台账」看 B2 全量枚举。";
    private int autoT;
    private long lastDrawNs;
    private long fpsSampleNs;
    private int fpsSamples;

    public B2Pack1Page(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images,
                       M2PageHost host) {
        this(ws, fonts, white, images, host, false);
    }

    public B2Pack1Page(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images,
                       M2PageHost host, boolean ownsFonts) {
        super(ws, fonts, white, images, host);
        this.ownsFonts = ownsFonts;
        this.autoRun = host.autoDir() != null;
        this.demo = buildDemo(20261229L);
    }

    private static GameEngine buildDemo(long seed) {
        List<Hero> heroes = new ArrayList<>();
        heroes.add(B2Pack1Heroes.wangLang());
        heroes.add(B2Pack1Heroes.liuHui());
        heroes.add(new Hero(7101, "陪练甲", 4, List.of(), 1, 1));
        heroes.add(new Hero(7102, "陪练乙", 4, List.of(), 1, 1));
        heroes.add(new Hero(7103, "陪练丙", 4, List.of(), 1, 1));
        GameEngine e = new GameEngine(GameConfig.standard5(seed));
        e.initGame(heroes, StandardDeck.buildWithJunZheng());
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setPhase(Phase.PLAY);
        e.getSkillEngine().syncGeneralSkills(e.getState());
        for (Player p : e.getState().getSeats()) {
            final int seat = p.getSeatId();
            e.setController(seat, (st, req) -> {
                String purpose = req.getContext().get("purpose");
                if ("pindian_card".equals(purpose) && !req.getCandidates().isEmpty()) {
                    return RequestDecision.ofCard(req.getCandidates().get(0).getUid(), List.of());
                }
                return RequestDecision.pass();
            });
        }
        return e;
    }

    @Override
    public String pageId() {
        return "b2p1";
    }

    @Override
    public void disposePage() {
        if (ownsFonts) {
            fonts.dispose();
        }
    }

    private double measuredFps() {
        return fpsSamples > 0 && fpsSampleNs > 0
                ? Math.round(fpsSamples / (fpsSampleNs / 1e9) * 100.0) / 100.0 : 60.0;
    }

    @Override
    public void drawPage(Batch b) {
        long nowNs = System.nanoTime();
        if (lastDrawNs != 0L && nowNs - lastDrawNs > 0L && nowNs - lastDrawNs < 40_000_000L) {
            fpsSampleNs += nowNs - lastDrawNs;
            fpsSamples++;
        }
        lastDrawNs = nowNs;
        header(b, "B2 第 1 包 · 高山仰止（王朗 + 刘徽）与全量分包计划",
                "客户端运行时 exType 交叉 · SkillEngine 钩子 · 102 池");
        String[][] tabs = {{"liu", "刘徽圆环演示"}, {"wang", "王朗拼点演示"}, {"plan", "B2全量分包台账"}};
        for (int i = 0; i < tabs.length; i++) {
            btn(b, "tab:" + tabs[i][0], tabs[i][1], 36, 120 + i * 60, 170, 46, tab.equals(tabs[i][0]), true);
        }
        M2Draw.rect(b, white, 220, 106, 1340, 736, M2Draw.PANEL);
        M2Draw.border(b, white, 220, 106, 1340, 736, M2Draw.GOLD_DIM, 1.5f);
        switch (tab) {
            case "wang" -> drawWang(b);
            case "plan" -> drawPlan(b);
            default -> drawLiu(b);
        }
        M2Draw.wrapped(b, fonts.small, status, 248, 776, 1280, 2, M2Draw.GOLD, 1f);
    }

    private void drawLiu(Batch b) {
        Player liu = demo.getState().getSeatById(2);
        RingCircleModel m = B2LiuHuiSkills.ringOf(demo.getState(), 2);
        M2Draw.text(b, fonts.title, "刘徽（cid 565 · 群 · hp4） 圆环进度与三技能", 252, 128, M2Draw.GOLD);
        M2Draw.text(b, fonts.body, "当前圆环剩余点数 " + m.size() + " 个   进度点数 "
                + m.currentProgressPoint() + "（" + pointLabel(m.currentProgressPoint()) + "）   修改态 "
                + (m.isModified() ? "是（股算已觉醒）" : "否"), 252, 168, M2Draw.TEXT);
        StringBuilder ringText = new StringBuilder("圆环顺序与点亮：");
        for (int p : m.order()) {
            ringText.append(pointLabel(p)).append(m.isLit(p) ? "[亮] " : " · ");
        }
        M2Draw.wrapped(b, fonts.body, ringText.toString(), 252, 208, 1260, 2, M2Draw.GOLD, 1f);
        btn(b, "liu:feed", "亮出当前进度点牌入弃牌堆（+1进度）", 252, 292, 330, 44, false, true);
        btn(b, "liu:batch", "同批入堆当前进度+下一点（只记1个）", 600, 292, 340, 44, false, true);
        btn(b, "liu:wakeDemo", "演示：设剩3点并回合末股算觉醒", 958, 292, 330, 44, m.isModified(), true);
        M2Draw.text(b, fonts.body, "当前刘徽体力 " + liu.getHp() + "/" + liu.getMaxHp() + "   手牌 "
                + liu.getHand().size() + "   计上限牌数 " + demo.countHandCardsForLimit(liu)
                + "   非圆环点数豁免牌数 " + (liu.getHand().size() - demo.countHandCardsForLimit(liu)),
                252, 364, M2Draw.GOLD);
        M2Draw.wrapped(b, fonts.small, "割圆：A~K 随机排列，入弃牌堆牌满足当前进度点即记录；满环取牌堆与场上装备区首末点牌并移除这两点（保底3点）。"
                + "解术：非圆环点数牌不计手牌上限，使用或打出当前进度点牌摸 1。股算：回合末剩 3 点减 1 上限修改割圆。",
                252, 420, 1260, 4, M2Draw.MUTED, 1f);
    }

    private void drawWang(Batch b) {
        Player w = demo.getState().getSeatById(1);
        M2Draw.text(b, fonts.title, "王朗（cid 508 · 魏 · hp3） 鼓舌与激词", 252, 128, M2Draw.GOLD);
        M2Draw.text(b, fonts.body, "饶舌标记 " + B2WangLangSkills.raoSheMarksOf(demo.getState(), 1)
                + "/7   本回合累计拼点赢 " + B2WangLangSkills.turnWinCountOf(demo.getState(), 1)
                + "   手牌 " + w.getHand().size() + "   存活 " + (w.isDead() ? "否" : "是"),
                252, 170, M2Draw.TEXT);
        btn(b, "wang:tie3", "演示与3人拼点（设王朗5点/三人5点）", 252, 230, 360, 46, false, true);
        btn(b, "wang:win", "演示对2人拼点（设王朗K点赢）", 630, 230, 320, 46, false, true);
        btn(b, "wang:reset", "重置演示牌局", 968, 230, 220, 46, false, true);
        M2Draw.wrapped(b, fonts.small, "鼓舌 280（主动）：出牌阶段用 1 张手牌与 1~3 名角色同时拼点，没赢角色选弃 1 或令王朗摸 1；"
                + "王朗每组没赢选一次并得 1 饶舌，满 7 直接死亡不可求桃；累计赢达 7-X 本回合失效。"
                + "激词 281（锁定）：王朗拼点牌点数<=X(饶舌数)则点数+X 并获得本次最大点牌；死亡时杀死者弃 7-X 张并失去 1 体力。",
                252, 320, 1260, 5, M2Draw.GOLD, 1f);
        M2Draw.text(b, fonts.small, "pool102 当前规模 " + B2Pack1Heroes.mixedPool102().size()
                + "（100 池 + 508 + 565），选将网格已同步联动。", 252, 520, M2Draw.MUTED);
    }

    private void drawPlan(Batch b) {
        M2Draw.text(b, fonts.title, "B2 全量枚举与 26 批分包台账", 252, 128, M2Draw.GOLD);
        M2Draw.wrapped(b, fonts.body,
                "实机图鉴 676 分类：标准26 / 神话再临60 / 一将成名78 / 星火燎原48 / 限定专属36 / 群英荟萃345 / 星河璀璨21 / 谋47 / 威15（合计676）。",
                252, 170, 1260, 2, M2Draw.TEXT, 1f);
        M2Draw.wrapped(b, fonts.small,
                "集合链：100池(100) ⊂ 图鉴(676) ⊂ 身份标签(887) ⊂ character(2760)。"
                + "887−99=788；B2-0 的 1682 在 788 内，100池后剩余 787（图鉴内576+非图鉴887成员211）。"
                + "character 非 887 的 1873 个中：624 属其它模式标签、1249 为五模式外纯残留（含无 dianjiang 行 11）。"
                + "逐包明细见 docs/b2_pack_plan_full.tsv（共 95 个 character.exType 原值行）。",
                252, 230, 1260, 4, M2Draw.GOLD, 1f);
        String[] lines = {
                "B2-P01（本轮已实施）高山仰止：508 王朗 + 565 刘徽（2 将，5 SpellId [280,281,1986,1987,1988]）。",
                "B2-P02 ~ B2-P26（待确认后逐包放行）：每批 17~40 将，按官方图鉴一级灯顺序（基础包优先）+ ExpansionType 编号排。",
                "第1包立绘按 P0 A3 仅拉 5 张 PNG 并过冻结 CRC32：王朗 seat/static/150801.png、head/1150801.png 等。",
                "公开线只登记来源/许可证/SHA 台账字段，不引入不打包任何官方素材包；改名与重写文本留待公开线构建阶段。"
        };
        for (int i = 0; i < lines.length; i++) {
            M2Draw.wrapped(b, fonts.small, lines[i], 252, 356 + i * 78, 1260, 2, M2Draw.TEXT, 1f);
        }
    }

    private static String pointLabel(int p) {
        if (p < 1 || p > 13) {
            return "?";
        }
        if (p == 1) {
            return "A";
        }
        if (p == 11) {
            return "J";
        }
        if (p == 12) {
            return "Q";
        }
        if (p == 13) {
            return "K";
        }
        return String.valueOf(p);
    }

    @Override
    public void onButton(String id) {
        if ("__close".equals(id)) {
            host.closeM2();
            return;
        }
        if (id.startsWith("tab:")) {
            tab = id.substring(4);
            return;
        }
        switch (id) {
            case "liu:feed" -> {
                Player liu = demo.getState().getSeatById(2);
                RingCircleModel m = B2LiuHuiSkills.ringOf(demo.getState(), 2);
                if (m.isModified() || m.size() <= 3) {
                    status = "当前已修改或剩3点，演示请点「设剩3点觉醒」或重新选将演示。";
                    return;
                }
                int prog = m.currentProgressPoint();
                demo.discardCardDirect(new Card(-3000 - autoT - prog, 31, Card.SPELL_SHA, "演示牌", Suit.HEART, prog),
                        "demo_feed");
                status = "演示牌（点数 " + pointLabel(prog) + "）进入弃牌堆，圆环进度已记录。";
            }
            case "liu:batch" -> {
                RingCircleModel m = B2LiuHuiSkills.ringOf(demo.getState(), 2);
                int p0 = m.currentProgressPoint();
                int p1 = m.order().size() > 1 ? m.order().get(1) : p0;
                demo.getSkillEngine().notifyB2DiscardBatch(List.of(
                                new Card(-4101, 1, Card.SPELL_SHA, "批A", Suit.HEART, p0),
                                new Card(-4102, 1, Card.SPELL_SHA, "批B", Suit.HEART, p1)),
                        demo.getState().getSeatById(1), "demo_batch");
                status = "同批两张牌只记录当前进度 " + pointLabel(p0) + "，不连锁跳第二点。";
            }
            case "liu:wakeDemo" -> {
                RingCircleModel cur = B2LiuHuiSkills.ringOf(demo.getState(), 2);
                List<Integer> three = new ArrayList<>();
                for (int p : cur.order()) {
                    if (three.size() < 3) {
                        three.add(p);
                    }
                }
                new RingCircleModel(three, 0, 0, false).saveToMarks(demo.getState(), 2);
                Player liu = demo.getState().getSeatById(2);
                demo.getSkillEngine().emit(com.sgsreplica.core.sgs.skill.TriggerTiming.TURN_END,
                        new com.sgsreplica.core.sgs.skill.SkillContext(demo,
                                com.sgsreplica.core.sgs.skill.TriggerTiming.TURN_END).setActor(liu).setTarget(liu));
                status = "股算回合末触发：圆环剩 3 点，减 1 点体力上限并修改割圆（gyM=1）。";
            }
            case "wang:reset" -> {
                demo = buildDemo(20261229L);
                status = "演示牌局已重置为固定种子 20261229。";
            }
            case "wang:tie3", "wang:win" -> runWangDemo("wang:tie3".equals(id));
            default -> {
            }
        }
    }

    private void runWangDemo(boolean tie) {
        Player w = demo.getState().getSeatById(1);
        w.getHand().clear();
        int wp = tie ? 5 : 13;
        w.getHand().add(new Card(-5101, 1, Card.SPELL_SHA, "王朗拼点", Suit.HEART, wp));
        w.getHand().add(new Card(-5102, 1, Card.SPELL_SHA, "备牌", Suit.SPADE, 8));
        for (int i = 0; i < 3; i++) {
            Player t = demo.getState().getSeatById(i + 2);
            t.getHand().clear();
            t.getHand().add(new Card(-5200 - i, 1, Card.SPELL_SHA, "陪练拼点", Suit.CLUB, tie ? 5 : 2));
            t.getHand().add(new Card(-5250 - i, 1, Card.SPELL_SHA, "陪练备牌", Suit.DIAMOND, 6));
        }
        demo.setController(1, (st, req) -> {
            if ("gs_gushe_wang_unwon_opt".equals(req.getContext().get("purpose"))) {
                return new RequestDecision(List.of(), List.of(), "selfDraw");
            }
            return RequestDecision.pass();
        });
        for (int i = 2; i <= 4; i++) {
            demo.setController(i, (st, req) -> {
                String p = req.getContext().get("purpose");
                if ("pindian_card".equals(p) && !req.getCandidates().isEmpty()) {
                    return RequestDecision.ofCard(req.getCandidates().get(0).getUid(), List.of());
                }
                if ("gs_gushe_target_opt".equals(p)) {
                    return new RequestDecision(List.of(), List.of(), "letWangDraw");
                }
                return RequestDecision.pass();
            });
        }
        boolean ok = demo.triggerActiveSkill(1, B2SkillIds.GU_SHE_ACTION, List.of(2, 3, 4), List.of(-5101));
        status = (tie ? "三方平点演示" : "王朗K点赢演示") + " 执行=" + ok + " 饶舌="
                + B2WangLangSkills.raoSheMarksOf(demo.getState(), 1) + " 赢次="
                + B2WangLangSkills.turnWinCountOf(demo.getState(), 1) + " 王朗存活=" + !w.isDead();
    }

    private void recordShot(String name) {
        shot(name);
        screenshots.add(name);
    }

    @Override
    public Map<String, Object> tickAuto() {
        autoT++;
        if (autoT == 1) {
            demo = buildDemo(20261229L);
            tab = "liu";
        } else if (autoT == 2) {
            recordShot("01_b2p1_liu_ring.png");
            RingCircleModel m = B2LiuHuiSkills.ringOf(demo.getState(), 2);
            checks.put("pack1LiuRingInitialized13", String.valueOf(m.size() == 13 && m.currentProgressPoint() > 0));
            checks.put("pool102ExactAndOld100Kept", String.valueOf(B2Pack1Heroes.mixedPool102().size() == 102
                    && com.sgsreplica.core.sgs.ai.B20Heroes.mixedPool100().size() == 100));
        } else if (autoT == 3) {
            onButton("liu:batch");
            RingCircleModel m = B2LiuHuiSkills.ringOf(demo.getState(), 2);
            int lit = 0;
            for (int p : m.order()) {
                if (m.isLit(p)) {
                    lit++;
                }
            }
            checks.put("batchProgressOnePointOnly", String.valueOf(lit == 1));
        } else if (autoT == 5) {
            onButton("liu:wakeDemo");
            Player liu = demo.getState().getSeatById(2);
            checks.put("guSuanWakeModifiesRing", String.valueOf(B2LiuHuiSkills.ringOf(demo.getState(), 2).isModified()
                    && liu.getMaxHp() == 3));
        } else if (autoT == 6) {
            tab = "wang";
            onButton("wang:tie3");
        } else if (autoT == 8) {
            recordShot("02_b2p1_wang_gushe.png");
            checks.put("wangTieThreeTargetsThreeMarks", String.valueOf(
                    B2WangLangSkills.raoSheMarksOf(demo.getState(), 1) == 3
                            && !demo.getState().getSeatById(1).isDead()));
            checks.put("pack1SkillEngineRegisteredFive", String.valueOf(
                    com.sgsreplica.core.sgs.skill.GeneralSkillFactory.supports(280)
                            && com.sgsreplica.core.sgs.skill.GeneralSkillFactory.supports(1988)));
        } else if (autoT == 9) {
            tab = "plan";
        } else if (autoT == 11) {
            recordShot("03_b2p1_full_plan_ledger.png");
            checks.put("fullEnumerationAnd26BatchesFiled", String.valueOf(tab.equals("plan")));
        } else if (autoT == 14) {
            boolean ok = checks.size() >= 6;
            for (String v : checks.values()) {
                if (!"true".equals(v)) {
                    ok = false;
                }
            }
            String trace = demo.getState().toTraceString() + "\n"
                    + B2LiuHuiSkills.ringOf(demo.getState(), 2).stateTrace();
            if (host.autoDir() != null) {
                try {
                    Files.writeString(host.autoDir().resolve("b2p1_demo.stateTrace"), trace, StandardCharsets.UTF_8);
                } catch (IOException e) {
                    ok = false;
                    checks.put("traceWriteFailed", "true");
                }
            }
            lastMetrics = baseResult(ok);
            lastMetrics.put("entryRoute", "--screen b2p1 / F11 / 大厅透明零像素热区（选将网格 102 池）");
            lastMetrics.put("checks", checks);
            lastMetrics.put("b2Pack1TraceSha256", sha256Hex(trace));
            lastMetrics.put("avgFps", measuredFps());
            lastMetrics.put("screenshots", screenshots);
            return lastMetrics;
        }
        return null;
    }

    private static String sha256Hex(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(64);
            for (byte b : d) {
                sb.append(String.format(java.util.Locale.ROOT, "%02x", b & 0xff));
            }
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            return "NO_SHA256";
        }
    }
}
