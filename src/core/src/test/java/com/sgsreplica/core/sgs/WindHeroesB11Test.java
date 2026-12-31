package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B1-1 风包 8 将技能单测（每将正向+边界/否定，描述以 datapack 当前 Desc 与 Lua New 版为准）。 */
class WindHeroesB11Test {

    private static GameEngine game(long seed, int[][] skillsByIdx, int[] genders, int[] countries) {
        List<List<Integer>> sk = new java.util.ArrayList<>();
        for (int[] a : skillsByIdx) {
            List<Integer> l = new java.util.ArrayList<>();
            for (int x : a) l.add(x);
            sk.add(l);
        }
        GameEngine e = M32CSupport.game(seed, Phase.PLAY, sk, genders, countries, 8);
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setPhase(Phase.PLAY);
        return e;
    }

    private static void confirmPurpose(GameEngine e, int seatId, String... okPurposes) {
        List<String> ok = List.of(okPurposes);
        e.setController(seatId, (st, req) -> {
            String p = req.getContext().getOrDefault("purpose", "");
            if (req.getType() == RequestType.CONFIRM && ok.contains(p)) {
                return new RequestDecision(List.of(), List.of(), "ok");
            }
            if (req.getType() == RequestType.CHOOSE_CARDS && !req.getCandidates().isEmpty()) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            return RequestDecision.pass();
        });
    }

    // ===== 黄忠（烈弓 297） =====

    @Test
    void lieGongRangeByShaPointAndBothEffectsStack() {
        GameEngine e = game(110001L, new int[][]{{297}, {}, {}, {}, {}}, null, null);
        Player hg = M32CSupport.seat(e, 0);
        Player far = M32CSupport.seat(e, 2); // 基础座位距离 2 > 无武器射程 1
        hg.setHp(3);
        far.setHp(4);
        Card sha = M32CSupport.give(hg, 110011, "杀", Suit.CLUB, 9); // 点数 9 >= 距离 2
        M32CSupport.give(hg, 110012, "闪", Suit.DIAMOND, 2); // 打出杀后手牌 1
        M32CSupport.give(far, 110013, "闪", Suit.HEART, 5);
        M32CSupport.give(far, 110014, "桃", Suit.HEART, 3);
        // far 有 2 手牌? 目标手牌 2 > 黄忠打出杀后 1 -> 条件①不满足；再调整 far 只 1 张手牌满足条件①
        far.getHand().removeIf(c -> c.getUid() == 110014);

        // 目标出闪意愿全开也应因强命不响应
        e.setController(far.getSeatId(), (st, req) -> req.getType() == RequestType.SHAN
                ? RequestDecision.ofCard(req.getCandidates().get(0).getUid()) : RequestDecision.pass());
        e.playCard(sha.getUid(), List.of(far.getSeatId()));
        assertEquals(2, far.getHp(), "目标体力4>=黄忠3 伤害+1（共 2 点），且目标手牌1<=黄忠1 不可出闪");
        assertTrue(far.getHand().stream().anyMatch(c -> c.getUid() == 110013), "目标未出闪");
    }

    @Test
    void lieGongSingleConditionOffCanDodgeAndBlackShaRenWangBlocks() {
        GameEngine e = game(110002L, new int[][]{{297}, {}, {}, {}, {}}, null, null);
        Player hg = M32CSupport.seat(e, 0);
        Player t = M32CSupport.seat(e, 1);
        hg.setHp(5);
        t.setHp(3); // 目标体力 3 < 黄忠 5 不加伤
        M32CSupport.give(hg, 110021, "杀", Suit.CLUB, 7); // 黑杀
        Card cost = M32CSupport.give(hg, 110022, "杀", Suit.CLUB, 4);
        M32CSupport.give(hg, 110023, "桃", Suit.HEART, 5); // 打出杀后黄忠手牌 2
        M32CSupport.give(t, 110024, "闪", Suit.HEART, 2); // 目标手牌 1 <= 2 条件①满足强命? 改为目标 3 手牌使条件①也不满足
        M32CSupport.give(t, 110025, "闪", Suit.DIAMOND, 3);
        M32CSupport.give(t, 110026, "桃", Suit.HEART, 4);
        e.setController(t.getSeatId(), (st, req) -> req.getType() == RequestType.SHAN
                ? RequestDecision.ofCard(req.getCandidates().get(0).getUid()) : RequestDecision.pass());
        e.playCard(110021, List.of(t.getSeatId()));
        assertEquals(3, t.getHp(), "两条件均不满足时正常被闪抵消不掉血");
        assertFalse(t.getHand().contains(cost));

        // 第二幕：装备仁王盾的黑杀目标，即便烈弓条件①强命，仁王盾仍使其无效（FAQ）
        GameEngine e2 = game(110202L, new int[][]{{297}, {}, {}, {}, {}}, null, null);
        Player hg2 = M32CSupport.seat(e2, 0);
        Player t2 = M32CSupport.seat(e2, 1);
        M32CSupport.armor(e2, t2, 110027, "仁王盾", 200, Suit.SPADE);
        Card blackSha = M32CSupport.give(hg2, 110028, "杀", Suit.SPADE, 9);
        M32CSupport.give(hg2, 110029, "闪", Suit.HEART, 5);
        M32CSupport.give(t2, 110030, "闪", Suit.HEART, 2); // 目标手牌 1 <= 黄忠 1
        e2.playCard(blackSha.getUid(), List.of(t2.getSeatId()));
        assertEquals(8, t2.getHp(), "烈弓强命不能绕过仁王盾（FAQ 仁王盾仍发动）");
    }

    // ===== 魏延（狂骨 295、奇谋 296） =====

    @Test
    void kuangGuAdjacentTwoDamageTriggersTwiceDrawsAndFullHpDraw() {
        GameEngine e = game(110003L, new int[][]{{295}, {}, {}, {}, {}}, null, null);
        Player wy = M32CSupport.seat(e, 0);
        Player t = M32CSupport.seat(e, 1);
        M32CSupport.weapon(wy, 110039, "诸葛连弩", 23, 1, Suit.DIAMOND);
        Card jiu = M32CSupport.give(wy, 110031, "酒", Suit.CLUB, 3);
        Card sha = M32CSupport.give(wy, 110032, "杀", Suit.SPADE, 7);
        wy.setHp(5);
        e.setController(wy.getSeatId(), (st, req) -> "kuangGu_choice".equals(req.getContext().get("purpose"))
                ? new RequestDecision(List.of(), List.of(), "draw") : RequestDecision.pass());
        e.playCard(jiu.getUid(), List.of());
        int handBeforeSha = wy.getHand().size();
        e.playCard(sha.getUid(), List.of(t.getSeatId()));
        assertEquals(6, t.getHp(), "酒杀造成 2 点伤害");
        assertEquals(handBeforeSha - 1 + 2, wy.getHand().size(), "酒杀 2 点伤害触发狂骨 2 次摸 2 张牌");

        // 满血狂骨自动摸牌不回血
        wy.setHp(8);
        int hpBefore = wy.getHp();
        e.playCard(M32CSupport.give(wy, 110033, "杀", Suit.CLUB, 8).getUid(), List.of(t.getSeatId()));
        assertEquals(hpBefore, wy.getHp());
    }

    @Test
    void kuangGuFarDistanceNotTriggerAndQiMouLimitedOnceDistanceQuota() {
        GameEngine e = game(110004L, new int[][]{{295, 296}, {}, {}, {}, {}}, null, null);
        Player wy = M32CSupport.seat(e, 0);
        Player far = M32CSupport.seat(e, 2); // 距离 2 > 1
        M32CSupport.weapon(wy, 110041, "贯石斧", 28, 3, Suit.CLUB);
        M32CSupport.give(wy, 110042, "杀", Suit.SPADE, 9);
        long drawsBefore = M32CSupport.countEvent(e, EventType.CARD_DRAW);
        e.playCard(110042, List.of(far.getSeatId()));
        assertEquals(drawsBefore, M32CSupport.countEvent(e, EventType.CARD_DRAW), "距离 2>1 不触发狂骨");

        e.getState().setPhase(Phase.PLAY);
        int hpBefore = wy.getHp();
        assertTrue(e.triggerActiveSkill(wy.getSeatId(), "qiMou", List.of(), null));
        assertEquals(hpBefore - 1, wy.getHp(), "奇谋失去 1 点体力（HP_LOSE）");
        assertFalse(e.triggerActiveSkill(wy.getSeatId(), "qiMou", List.of(), null), "限定技奇谋每局第二次发动被拒");
        assertTrue(e.getState().getGlobalMark("lim:" + wy.getSeatId() + ":296") == 1, "限定标记已进入 trace 状态表");
    }

    // ===== 夏侯渊（神速 363） =====

    @Test
    void shenSuOption1SkipsJudgeAndDrawKeepsJudgeAreaAndFreeShaNotCount() {
        GameEngine e = game(110005L, new int[][]{{363}, {}, {}, {}, {}}, null, null);
        Player xy = M32CSupport.seat(e, 0);
        Player t = M32CSupport.seat(e, 1);
        Card lebu = M32CSupport.give(xy, 110051, "乐不思蜀", Suit.HEART, 6);
        xy.getHand().remove(lebu);
        xy.getJudgeArea().add(lebu);
        M32CSupport.give(xy, 110052, "闪", Suit.HEART, 3);
        confirmPurpose(e, xy.getSeatId(), "shensu_1");
        e.setController(xy.getSeatId(), (st, req) -> {
            String p = req.getContext().getOrDefault("purpose", "");
            if ("shensu_1".equals(p)) return new RequestDecision(List.of(), List.of(), "ok");
            if ("shensu_target".equals(p)) return new RequestDecision(List.of(), List.of(t.getSeatId()),
            String.valueOf(t.getSeatId()));
            if ("shensu_2".equals(p) || "shensu_3".equals(p)) return RequestDecision.pass();
            return RequestDecision.pass();
        });
        e.getState().setPhase(Phase.PREPARE);
        e.step(); // PREPARE -> JUDGE（触发神速1）
        assertTrue(xy.getJudgeArea().contains(lebu), "神速(1)跳过判定后乐不思蜀仍留在判定区未判定（FAQ）");
        assertEquals(0, xy.getTurnFlags().getShaUsed(), "神速虚拟杀不计入出杀次数");
        assertEquals(7, t.getHp(), "神速视为无距离杀对无闪目标造成 1 点伤害");
        assertEquals(Phase.PLAY, e.getState().getPhase(), "跳过判定与摸牌后直接到出牌阶段");
    }

    @Test
    void shenSuOption3SkipDiscardAndFlipToggle() {
        GameEngine e = game(110203L, new int[][]{{363}, {}, {}, {}, {}}, null, null);
        Player xy = M32CSupport.seat(e, 0);
        M32CSupport.give(xy, 110053, "闪", Suit.HEART, 3);
        e.getState().setPhase(Phase.DISCARD);
        // 直接把阶段置为 DISCARD 前一步 PLAY 来触发 PHASE_DISCARD_SKIP
        e.getState().setPhase(Phase.PLAY);
        e.setController(xy.getSeatId(), (st, req) -> {
            String p = req.getContext().getOrDefault("purpose", "");
            if ("shensu_3".equals(p)) return new RequestDecision(List.of(), List.of(), "ok");
            return RequestDecision.pass();
        });
        e.step(); // PLAY -> DISCARD 时触发神速(3)
        assertTrue(xy.isFaceDown(), "神速(3)跳过弃牌阶段并翻面为背面");
        assertEquals(1, xy.getHand().size(), "跳过了弃牌阶段，手牌未因超限弃置");
    }

    // ===== 曹仁（据守 370、解围 371） =====

    @Test
    void juShouFlipDrawsFourDiscardsNonEquipThenSkipsOwnTurnBackFront() {
        GameEngine e = game(110006L, new int[][]{{370}, {}, {}, {}, {}}, null, null);
        Player cr = M32CSupport.seat(e, 0);
        M32CSupport.give(cr, 110061, "杀", Suit.CLUB, 7);
        M32CSupport.weapon(cr, 110062, "青釭剑", 25, 2, Suit.SPADE);
        e.getState().setPhase(Phase.PLAY);
        e.setController(cr.getSeatId(), (st, req) -> {
            String p = req.getContext().getOrDefault("purpose", "");
            if ("jushou".equals(p)) return new RequestDecision(List.of(), List.of(), "ok");
            if ("jushou_option".equals(p)) return new RequestDecision(List.of(), List.of(), "discard");
            if (req.getType() == RequestType.CHOOSE_CARDS && !req.getCandidates().isEmpty()) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            return RequestDecision.pass();
        });
        e.step(); // PLAY -> DISCARD (不触发据守)
        e.step(); // DISCARD -> END (触发据守)
        assertTrue(cr.isFaceDown(), "据守后翻面背面朝上");
        assertEquals(4, cr.getHand().size(), "原 1 手牌据守摸 4 再弃 1 非装备后剩 4 张");
        int nextIdx = e.getState().getCurrentPlayerIndex();
        e.step(); // END -> 下一玩家 PREPARE（轮到曹仁时需再转回）
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setPhase(Phase.PREPARE);
        e.step(); // 曹仁背面回合被整回合跳过并翻回正面
        assertFalse(cr.isFaceDown(), "据守翻面后下一个自己回合被跳过并在回合末翻回正面");
    }

    @Test
    void jieWeiEquipOnlyConvertWuxieAndMoveWeaponOnFlipToFront() {
        GameEngine e = game(110007L, new int[][]{{371}, {}, {}, {}, {}}, null, null);
        Player cr = M32CSupport.seat(e, 0);
        Card weapon = M32CSupport.weapon(cr, 110071, "青釭剑", 25, 2, Suit.SPADE);
        // 手牌有黑色武器牌? 手牌塞一把普通手牌武器测试不可作解围代价
        M32CSupport.handEquip(cr, 110072, "诸葛连弩", 23, 3, Suit.SPADE);
        // 直接验证 CARD_CONVERT 规则只给装备槽武器（手牌不算）
        var rules = e.getSkillEngine().queryConversionRules(cr, Card.SPELL_WUXIE, "wuxie");
        assertFalse(rules.isEmpty(), "装备区有装备时可转化无懈");
        assertEquals(List.of(weapon.getUid()),
                e.queryConvertibleMaterials(cr, Card.SPELL_WUXIE, "wuxie")
                        .stream().map(Card::getUid).toList(), "解围转化材料仅限装备槽装备，手牌中的装备不算");

        // 从背面翻到正面触发解围移动装备
        cr.setFaceDown(true);
        Player ally = M32CSupport.seat(e, 1);
        Player enemy = M32CSupport.seat(e, 3);
        Card enemySword = M32CSupport.weapon(enemy, 110073, "青釭剑", 25, 2, Suit.HEART);
        M32CSupport.give(cr, 110074, "杀", Suit.CLUB, 7);
        e.setController(cr.getSeatId(), (st, req) -> {
            String p = req.getContext().getOrDefault("purpose", "");
            if ("jiewei_flip".equals(p)) return new RequestDecision(List.of(), List.of(), "ok");
            if ("jiewei_cost".equals(p)) {
                return RequestDecision.ofCard(110074);
            }
            if ("jiewei_move_card".equals(p)) {
                return req.getCandidates().isEmpty() ? RequestDecision.pass()
                        : RequestDecision.ofCard(req.getCandidates().get(req.getCandidates().size() - 1).getUid());
            }
            if ("jiewei_move_target".equals(p)) {
                return new RequestDecision(List.of(), List.of(ally.getSeatId()), String.valueOf(ally.getSeatId()));
            }
            return RequestDecision.pass();
        });
        e.flipPlayer(cr, "test_flip_front");
        assertFalse(cr.isFaceDown());
        assertTrue(ally.getEquipment(EquipSlot.WEAPON).isPresent()
                        && ally.getEquipment(EquipSlot.WEAPON).get().getCard().getUid() == enemySword.getUid(),
                "解围翻回正面弃 1 后把敌方武器移动到友方空武器槽");
        assertFalse(cr.getHand().stream().anyMatch(c -> c.getUid() == 110074), "解围代价牌已从手牌移除");
    }

    // ===== 小乔（天香 382、红颜 76） =====

    @Test
    void tianXiangLoseHpOptionSeparatesDamageAndGivesPhysicalSpade() {
        GameEngine e = game(110008L, new int[][]{{382, 76}, {}, {}, {}, {}}, new int[]{2, 1, 1, 1, 1}, null);
        Player xq = M32CSupport.seat(e, 0);
        Player t = M32CSupport.seat(e, 1);
        Player atk = M32CSupport.seat(e, 2);
        Card spade = M32CSupport.give(xq, 110081, "闪", Suit.SPADE, 2);
        e.setController(xq.getSeatId(), (st, req) -> {
            String p = req.getContext().getOrDefault("purpose", "");
            if ("tianxiang".equals(p)) return new RequestDecision(List.of(), List.of(), "ok");
            if ("tianxiang_target".equals(p)) return new RequestDecision(List.of(), List.of(t.getSeatId()),
            String.valueOf(t.getSeatId()));
            if ("tianxiang_option".equals(p)) return new RequestDecision(List.of(), List.of(), "lose");
            if (req.getType() == RequestType.CHOOSE_CARDS) return RequestDecision.ofCard(spade.getUid());
            return RequestDecision.pass();
        });
        long dmgBefore = M32CSupport.countEvent(e, EventType.DAMAGE);
        e.dealDamage(xq, atk, 2, "normal", null);
        assertEquals(8, xq.getHp(), "天香防止小乔受到的 2 点伤害");
        assertEquals(7, t.getHp(), "选项2令目标失去 1 点体力");
        assertEquals(dmgBefore, M32CSupport.countEvent(e, EventType.DAMAGE), "体力流失不是伤害不发 DAMAGE");
        assertTrue(t.getHand().contains(spade), "目标获得小乔弃置的黑桃牌（物理黑桃）");
        assertEquals(Suit.SPADE, spade.getSuit());
    }

    @Test
    void tianXiangDamageOptionSourceAndHongYanSpadeTwoLightningMiss() {
        GameEngine e = game(110009L, new int[][]{{382, 76}, {}, {}, {}, {}}, new int[]{2, 1, 1, 1, 1}, null);
        Player xq = M32CSupport.seat(e, 0);
        Player t = M32CSupport.seat(e, 1);
        Player atk = M32CSupport.seat(e, 2);
        Card heart = M32CSupport.give(xq, 110091, "桃", Suit.HEART, 6);
        t.setHp(4); // 已损 4
        e.setController(xq.getSeatId(), (st, req) -> {
            String p = req.getContext().getOrDefault("purpose", "");
            if ("tianxiang".equals(p)) return new RequestDecision(List.of(), List.of(), "ok");
            if ("tianxiang_target".equals(p)) return new RequestDecision(List.of(), List.of(t.getSeatId()),
            String.valueOf(t.getSeatId()));
            if ("tianxiang_option".equals(p)) return new RequestDecision(List.of(), List.of(), "damage");
            if (req.getType() == RequestType.CHOOSE_CARDS) return RequestDecision.ofCard(heart.getUid());
            return RequestDecision.pass();
        });
        e.dealDamage(xq, atk, 2, "normal", null);
        assertTrue(e.getEventBus().getHistory().stream().anyMatch(ev -> ev.getType() == EventType.DAMAGE
                && ev.getActorSeatId() == atk.getSeatId() && ev.getTargetSeatId() == t.getSeatId()),
                "天香选项1的伤害来源是原伤害来源而非小乔");

        // 红颜：小乔闪电判定黑桃 2 视为红桃 2 不命中
        Card spadeTwo = Card.of(110095, "杀", Suit.SPADE, 2);
        GeneralSkillTestSupport.putJudgeSequence(e, spadeTwo);
        boolean hit = e.runSkillJudge(xq, null, "lightning", (flip, o) -> flip.getNumber() == 2 &&
            flip.getEffectiveSuit() == Suit.SPADE).success();
        assertFalse(hit, "红颜使小乔判定的黑桃牌视为红桃（FAQ 黑桃2闪电不生效）");
    }

    // ===== 周泰（不屈 466、奋激 467） =====

    @Test
    void buQuDistinctPointRecoversToOneWithoutExtraPeachAndHandLimitByChuang() {
        GameEngine e = game(110010L, new int[][]{{466}, {}, {}, {}, {}}, null, null);
        Player zt = M32CSupport.seat(e, 0);
        zt.setHp(1);
        GeneralSkillTestSupport.putJudgeSequence(e, Card.of(110101, "杀", Suit.SPADE, 5));
        AtomicInteger peachAsks = new AtomicInteger();
        e.setController(zt.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.PEACH) peachAsks.incrementAndGet();
            return RequestDecision.pass();
        });
        e.dealDamage(zt, M32CSupport.seat(e, 1), 2, "normal", null);
        assertFalse(zt.isDead(), "不屈点数不重复救回体力 1");
        assertEquals(1, zt.getHp());
        assertEquals(1, zt.getOutsideCards().size(), "武将牌上留 1 张创");
        assertEquals(0, peachAsks.get(), "不屈回复至 1 后不再继续求桃（FAQ）");
        assertEquals(1, e.getHandLimit(zt), "有创时手牌上限等于创的数量");
    }

    @Test
    void buQuDuplicatePointGoesDiscardContinuesDyingAndFenJiOnlyOtherCaused() {
        GameEngine e = game(110210L, new int[][]{{466, 467}, {}, {}, {}, {}}, null, null);
        Player zt = M32CSupport.seat(e, 0);
        zt.getOutsideCards().add(Card.of(110111, "闪", Suit.CLUB, 7));
        zt.setHp(1);
        GeneralSkillTestSupport.putJudgeSequence(e, Card.of(110112, "杀", Suit.HEART, 7));
        e.dealDamage(zt, M32CSupport.seat(e, 1), 2, "normal", null);
        assertTrue(zt.isDead(), "创点数重复入弃牌堆不屈未救回且无人给桃则阵亡");
        assertEquals(1, zt.getOutsideCards().size(), "重复点数的创不入创区");

        // 奋激：别人弃周泰手牌触发，周泰自己弃牌不触发
        GameEngine e2 = game(110211L, new int[][]{{467}, {}, {}, {}, {}}, null, null);
        Player z2 = M32CSupport.seat(e2, 0);
        Player other = M32CSupport.seat(e2, 1);
        M32CSupport.give(z2, 110113, "杀", Suit.SPADE, 4);
        M32CSupport.give(other, 110114, "闪", Suit.HEART, 2);
        confirmPurpose(e2, z2.getSeatId(), "fenji");
        e2.discardHandCardBy(z2, z2.getHand().get(0), other, "other_discard");
        assertEquals(7, z2.getHp(), "他人弃置周泰手牌触发奋激失去 1 点体力");
        assertEquals(2, z2.getHand().size(), "失去手牌的周泰摸 2 张（原被弃 1 张后 0+2=2）");
        assertEquals(1, other.getHand().size(), "操作者 other 手牌不受奋激摸牌影响");
        // 自己正常打出牌不标 causedByOther 不触发
        e2.discardPlayerCard(z2, z2.getHand().get(0), "self_discard");
        assertEquals(7, z2.getHp(), "周泰自己正常弃牌不触发奋激");
    }

    // ===== 张角（雷击 755、鬼道 79、黄天 80） =====

    @Test
    void leiJiSpadeTwoThunderClubHealAndRenWangNoShanNoLeiJi() {
        GameEngine e = game(110011L, new int[][]{{755}, {}, {}, {}, {}}, null, null);
        Player zj = M32CSupport.seat(e, 0);
        Player enemy = M32CSupport.seat(e, 1);
        Card shan = M32CSupport.give(zj, 110121, "闪", Suit.DIAMOND, 2);
        zj.setHp(2);
        GeneralSkillTestSupport.putJudgeSequence(e, Card.of(110122, "杀", Suit.SPADE, 13));
        e.setController(zj.getSeatId(), (st, req) -> {
            String p = req.getContext().getOrDefault("purpose", "");
            if ("leiji".equals(p)) return new RequestDecision(List.of(), List.of(), "ok");
            if ("leiji_target".equals(p)) return new RequestDecision(List.of(), List.of(enemy.getSeatId()),
            String.valueOf(enemy.getSeatId()));
            return RequestDecision.pass();
        });
        e.notifyShanUsedOrPlayed(zj, shan, "test");
        assertEquals(6, enemy.getHp(), "雷击判定黑桃造成 2 点雷电伤害");

        GameEngine e2 = game(110212L, new int[][]{{755}, {}, {}, {}, {}}, null, null);
        Player zj2 = M32CSupport.seat(e2, 0);
        Player en2 = M32CSupport.seat(e2, 1);
        zj2.setHp(2);
        GeneralSkillTestSupport.putJudgeSequence(e2, Card.of(110123, "桃", Suit.CLUB, 8));
        e2.setController(zj2.getSeatId(), (st, req) -> {
            String p = req.getContext().getOrDefault("purpose", "");
            if ("leiji".equals(p)) return new RequestDecision(List.of(), List.of(), "ok");
            if ("leiji_target".equals(p)) return new RequestDecision(List.of(), List.of(en2.getSeatId()),
            String.valueOf(en2.getSeatId()));
            return RequestDecision.pass();
        });
        e2.notifyShanUsedOrPlayed(zj2, null, "bagua");
        assertEquals(3, zj2.getHp(), "雷击梅花回复 1 点体力");
        assertEquals(7, en2.getHp(), "雷击梅花仍造成 1 点雷电伤害");
    }

    @Test
    void guiDaoOldCardGoesToZhangJiaoHandNotDiscardAndHuangTianRules() {
        GameEngine e = game(110212L, new int[][]{{79, 80}, {}, {}, {}, {}}, new int[]{1, 1, 1, 1, 1},
                new int[]{4, 4, 2, 1, 4});
        Player zj = M32CSupport.seat(e, 0);
        M32CSupport.makeLord(e, zj);
        e.getSkillEngine().syncGeneralSkills(e.getState());
        Card blackEquip = M32CSupport.weapon(zj, 110231, "青釭剑", 25, 2, Suit.SPADE);
        Card origFlip = Card.of(110232, "闪", Suit.HEART, 4);
        GeneralSkillTestSupport.putJudgeSequence(e, origFlip);
        e.setController(zj.getSeatId(), (st, req) -> {
            String p = req.getContext().getOrDefault("purpose", "");
            if ("guidao".equals(p)) return new RequestDecision(List.of(), List.of(), "ok");
            if ("guidao_card".equals(p)) return RequestDecision.ofCard(blackEquip.getUid());
            return RequestDecision.pass();
        });
        long flipsBefore = M32CSupport.countEvent(e, EventType.JUDGE_FLIP);
        e.runSkillJudge(zj, null, "test_guidao", (flip, o) -> flip.getSuit() == Suit.SPADE);
        assertEquals(flipsBefore + 1, M32CSupport.countEvent(e, EventType.JUDGE_FLIP), "鬼道不重新翻牌仍只 1 次 JUDGE_FLIP");
        assertTrue(zj.getHand().contains(origFlip), "鬼道换下的原判定牌归张角手牌不入弃牌堆（FAQ）");
        assertFalse(zj.getHand().contains(blackEquip) && blackEquip.getUid() == origFlip.getUid());
        assertEquals(1, e.getState().getDiscardPile().stream().filter(c -> c.getUid() == blackEquip.getUid()).count(),
                "张角打出的黑牌代价作为生效判定牌入弃牌堆一次");
        assertEquals(0, e.getState().getDiscardPile().stream().filter(c -> c.getUid() == origFlip.getUid()).count());

        // 黄天：群势力(座位2 country=4)给张角真闪；同回合第二次被拒；魏势力(座位3 country=2? countries[3]=1 魏)不可
        Player qunMate = M32CSupport.seat(e, 1); // country=4
        Card shan = M32CSupport.give(qunMate, 110233, "闪", Suit.DIAMOND, 4);
        e.getState().setCurrentPlayerIndex(1);
        e.getState().setPhase(Phase.PLAY);
        assertTrue(e.triggerLordSkillAction(qunMate, "huangTian"), "群势力角色出牌阶段可向主公张角发动黄天");
        assertTrue(zj.getHand().contains(shan));
        assertFalse(e.triggerLordSkillAction(qunMate, "huangTian"), "黄天每角色回合限一次第二次被拒");
        Player wei = M32CSupport.seat(e, 3); // country=1 魏
        M32CSupport.give(wei, 110234, "闪", Suit.HEART, 5);
        assertFalse(e.triggerLordSkillAction(wei, "huangTian"), "非群势力角色不能发动黄天");
    }

    // ===== 于吉（蛊惑 469 + 缠怨 470） =====

    private static GameEngine guHuoGame(long seed) {
        GameEngine e = game(seed, new int[][]{{469}, {34}, {}, {}, {}}, new int[]{1, 1, 1, 1, 1}, null);
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setPhase(Phase.PLAY);
        return e;
    }

    @Test
    void guHuoFalseCardVoidedStopsAfterFirstDoubterAndOncePerTurn() {
        GameEngine e = guHuoGame(110013L);
        Player yj = M32CSupport.seat(e, 0);
        Player target = M32CSupport.seat(e, 4);
        Card fake = M32CSupport.give(yj, 110141, "闪", Suit.DIAMOND, 5); // 原牌闪声明杀 -> 假
        AtomicInteger askedCount = new AtomicInteger();
        for (int s = 1; s <= 3; s++) {
            final int idx = s;
            e.setController(M32CSupport.seat(e, idx).getSeatId(), (st, req) -> {
                if ("guhuo_doubt".equals(req.getContext().get("purpose"))) {
                    askedCount.incrementAndGet();
                    // 第 2 个被问到的人（座位 2）率先质疑
                    return idx == 1 ? new RequestDecision(List.of(), List.of(),
            "doubt") : new RequestDecision(List.of(), List.of(), "doubt");
                }
                return RequestDecision.pass();
            });
        }
        // 座位 1 第一个质疑后座位 2/3 不应再被问
        askedCount.set(0);
        boolean[] seat2Asked = {false};
        e.setController(M32CSupport.seat(e, 2).getSeatId(), (st, req) -> {
            if ("guhuo_doubt".equals(req.getContext().get("purpose"))) seat2Asked[0] = true;
            return RequestDecision.pass();
        });
        assertTrue(e.canPlayConvertedCard(Card.SPELL_SHA, List.of(fake.getUid()), List.of(target.getSeatId())));
        e.playConvertedCard(Card.SPELL_SHA, List.of(fake.getUid()), List.of(target.getSeatId()));
        assertEquals(8, target.getHp(), "蛊惑假牌被质疑作废不造成伤害");
        assertFalse(seat2Asked[0], "一旦出现质疑者立即翻开不再询问后续角色（FAQ）");
        assertTrue(askedCount.get() >= 1, "至少询问了首位质疑者");
        assertTrue(e.getState().getDiscardPile().contains(fake) && !fake.hasConvertView(), "作废原牌入弃牌堆并清视图");
        assertFalse(e.canPlayConvertedCard(Card.SPELL_SHA, List.of(M32CSupport.give(yj, 110142, "桃", Suit.HEART,
            5).getUid()),
                List.of(target.getSeatId())), "每名角色回合蛊惑限一次，本回合第二次被拒");
    }

    @Test
    void guHuoTrueCardWorksGivesChanyuanSkipsChanyuanAndHpOneDisablesOtherSkills() {
        GameEngine e = guHuoGame(110213L);
        Player yj = M32CSupport.seat(e, 0);
        Player doubter = M32CSupport.seat(e, 1); // 已挂 34 咆哮
        Player target = M32CSupport.seat(e, 4);
        e.getSkillEngine().syncGeneralSkills(e.getState());
        Card trueSha = M32CSupport.give(yj, 110151, "杀", Suit.HEART, 7); // 原杀声明杀 -> 真
        e.setController(doubter.getSeatId(), (st, req) ->
                "guhuo_doubt".equals(req.getContext().get("purpose"))
                        ? new RequestDecision(List.of(), List.of(), "doubt") : RequestDecision.pass());
        e.playConvertedCard(Card.SPELL_SHA, List.of(trueSha.getUid()), List.of(target.getSeatId()));
        assertTrue(doubter.getActiveGeneralSkillIds().contains(470), "真蛊惑被质疑后质疑者获得缠怨技能");
        assertEquals(7, target.getHp(), "真牌蛊惑即便有人质疑仍继续生效（FAQ）");
        assertFalse(target.getHand().contains(trueSha) && trueSha.hasConvertView());

        // 下回合于吉再蛊惑：持有缠怨的 doubter 不再被询问；若 doubter 体力 1 则其他技能失效
        doubter.setHp(1);
        e.getState().setPhase(Phase.PLAY);
        e.getState().setCurrentPlayerIndex(0);
        assertEquals(1, e.getSkillEngine().queryShaLimit(doubter, null, 1), "体力为 1 时缠怨使其他技能（咆哮）失效");
        e.setController(doubter.getSeatId(), (st, req) -> {
            if ("guhuo_doubt".equals(req.getContext().get("purpose"))) {
                throw new AssertionError("持有缠怨的角色不应再被询问是否质疑蛊惑");
            }
            return RequestDecision.pass();
        });
        yj.getTurnFlags().onTurnStart();
        e.getSkillEngine().onTurnStarted(yj); // 模拟新回合清 TurnFlags 与 turn: 计数
        Card again = M32CSupport.give(yj, 110152, "杀", Suit.CLUB, 8);
        e.playConvertedCard(Card.SPELL_SHA, List.of(again.getUid()), List.of(target.getSeatId()));
        assertEquals(6, target.getHp(), "无他人质疑时第二次蛊惑杀正常生效");
        doubter.setHp(2);
        assertEquals(Integer.MAX_VALUE, e.getSkillEngine().queryShaLimit(doubter, null, 1), "体力恢复 >1 后其他技能恢复生效");
    }
}
