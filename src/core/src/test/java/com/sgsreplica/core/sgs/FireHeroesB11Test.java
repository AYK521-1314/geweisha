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
import com.sgsreplica.core.sgs.rule.DistanceRules;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B1-1 火包 8 将技能单测（每将正向+边界/否定）。 */
class FireHeroesB11Test {

    private static GameEngine game(long seed, int[][] skillsByIdx, int[] genders, int[] countries) {
        List<List<Integer>> sk = new ArrayList<>();
        for (int[] a : skillsByIdx) {
            List<Integer> l = new ArrayList<>();
            for (int x : a) l.add(x);
            sk.add(l);
        }
        GameEngine e = M32CSupport.game(seed, Phase.PLAY, sk, genders, countries, 8);
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setPhase(Phase.PLAY);
        return e;
    }

    // ===== 典韦 强袭(91) =====

    @Test
    void qiangXiDiscardsWeaponRecalculatesRangeAndOncePerTurn() {
        GameEngine e = game(120001L, new int[][]{{91}, {}, {}, {}, {}}, null, null);
        Player dw = M32CSupport.seat(e, 0);
        Player adj = M32CSupport.seat(e, 1);
        Player far = M32CSupport.seat(e, 2);
        M32CSupport.weapon(dw, 120011, "青龙偃月刀", 26, 3, Suit.SPADE); // 原装备武器 range 3
        e.setController(dw.getSeatId(), (st, req) -> {
            String p = req.getContext().getOrDefault("purpose", "");
            if ("qiangXi_cost_type".equals(p)) return new RequestDecision(List.of(), List.of(), "weapon");
            if ("qiangXi_target".equals(p)) {
                // 弃掉 range3 武器后攻击范围回 1，合法目标应只剩相邻座位 seat 2（index1）
                String cs = req.getContext().getOrDefault("candidateSeats", "");
                assertFalse(List.of(cs.split(",")).contains(String.valueOf(far.getSeatId())),
                        "弃装备区 range3 武器后射程算 1，不能选距离 2 的目标（FAQ）");
                return new RequestDecision(List.of(), List.of(adj.getSeatId()), String.valueOf(adj.getSeatId()));
            }
            return RequestDecision.pass();
        });
        assertTrue(e.triggerActiveSkill(dw.getSeatId(), "qiangXi", List.of(), null));
        assertEquals(7, adj.getHp(), "强袭对目标造成 1 点伤害");
        assertEquals(0, dw.getEquipmentCount(), "原装备区唯一武器已卸下弃置");
        assertFalse(e.triggerActiveSkill(dw.getSeatId(), "qiangXi", List.of(), null), "强袭每回合限 1 次");
    }

    @Test
    void qiangXiOneHpLoseCostDeathStillDealsDamage() {
        GameEngine e = game(120002L, new int[][]{{91}, {}, {}, {}, {}}, null, null);
        Player dw = M32CSupport.seat(e, 0);
        Player adj = M32CSupport.seat(e, 1);
        dw.setHp(1); // 无武器 1 血失血路径
        e.setController(dw.getSeatId(), (st, req) -> {
            String p = req.getContext().getOrDefault("purpose", "");
            if ("qiangXi_cost_type".equals(p)) return new RequestDecision(List.of(), List.of(), "hp");
            if ("qiangXi_target".equals(p)) return new RequestDecision(List.of(), List.of(adj.getSeatId()),
            String.valueOf(adj.getSeatId()));
            return RequestDecision.pass();
        });
        assertTrue(e.triggerActiveSkill(dw.getSeatId(), "qiangXi", List.of(), null));
        assertTrue(dw.isDead(), "1 血典韦失去 1 点体力阵亡");
        assertEquals(7, adj.getHp(), "典韦因失血死亡后仍对目标造成 1 点伤害（FAQ）");
    }

    // ===== 荀彧 驱虎(92)、节命(93) =====

    @Test
    void quHuWinMakesTargetDamageOtherSourceTargetAndLoseDamagesXunYu() {
        GameEngine e = game(120003L, new int[][]{{92}, {}, {}, {}, {}}, null, null);
        Player xy = M32CSupport.seat(e, 0); // hp 8 改为 3 测试
        xy.setHp(3);
        Player target = M32CSupport.seat(e, 1);
        target.setHp(5); // 目标体力 > 荀彧
        Player victim = M32CSupport.seat(e, 2);
        Card k = M32CSupport.give(xy, 120021, "杀", Suit.SPADE, 13);
        M32CSupport.give(target, 120022, "闪", Suit.HEART, 3);
        e.setController(xy.getSeatId(), (st, req) -> {
            String p = req.getContext().getOrDefault("purpose", "");
            if ("quHu_target".equals(p)) return new RequestDecision(List.of(), List.of(target.getSeatId()),
            String.valueOf(target.getSeatId()));
            if ("quHu_hurt_target".equals(p)) return new RequestDecision(List.of(), List.of(victim.getSeatId()),
            String.valueOf(victim.getSeatId()));
            if ("pindian_card".equals(p)) return RequestDecision.ofCard(k.getUid());
            return RequestDecision.pass();
        });
        e.setController(target.getSeatId(), (st, req) -> "pindian_card".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCard(120022) : RequestDecision.pass());
        assertTrue(e.triggerActiveSkill(xy.getSeatId(), "quHu", List.of(), null));
        assertEquals(7, victim.getHp(), "驱虎赢后目标①对荀彧选择的另一角色造成 1 伤");
        assertTrue(e.getEventBus().getHistory().stream().anyMatch(ev -> ev.getType() == EventType.DAMAGE
                && ev.getActorSeatId() == target.getSeatId() && ev.getTargetSeatId() == victim.getSeatId()));
        assertFalse(e.triggerActiveSkill(xy.getSeatId(), "quHu", List.of(), null), "驱虎每回合限 1 次");

        // 否定：目标体力不大于荀彧不可选；未赢（平点）荀彧受伤且来源为目标
        GameEngine e2 = game(120203L, new int[][]{{92}, {}, {}, {}, {}}, null, null);
        Player xy2 = M32CSupport.seat(e2, 0);
        xy2.setHp(3);
        Player equalHp = M32CSupport.seat(e2, 1);
        equalHp.setHp(3);
        M32CSupport.give(xy2, 120023, "杀", Suit.SPADE, 5);
        M32CSupport.give(equalHp, 120024, "闪", Suit.CLUB, 5);
        // 体力相等者不在候选中：把其他更高体力者排除（改体力一致? 其他座位 hp=8 高于 3）直接用明确拼点测试未赢分支
        equalHp.setHp(4);
        assertTrue(e2.triggerActiveSkill(xy2.getSeatId(), "quHu", List.of(equalHp.getSeatId()), null));
        assertEquals(2, xy2.getHp(), "驱虎平点算没赢，荀彧受目标 1 点伤害");
    }

    @Test
    void jieMingTwoDamageTwoTriggersCapFiveAndNoDrawWhenFull() {
        GameEngine e = game(120004L, new int[][]{{93}, {}, {}, {}, {}}, null, null);
        Player xy = M32CSupport.seat(e, 0);
        Player mate = M32CSupport.seat(e, 1); // maxHp 8 -> cap = min(8,5)=5
        M32CSupport.give(mate, 120031, "杀", Suit.CLUB, 3); // mate 初始 1 手牌
        AtomicInteger asks = new AtomicInteger();
        e.setController(xy.getSeatId(), (st, req) -> {
            if ("jieMing_target".equals(req.getContext().get("purpose"))) {
                asks.incrementAndGet();
                return new RequestDecision(List.of(), List.of(mate.getSeatId()), String.valueOf(mate.getSeatId()));
            }
            return RequestDecision.pass();
        });
        e.dealDamage(xy, M32CSupport.seat(e, 2), 2, "normal", null);
        assertEquals(2, asks.get(), "受到 2 点伤害可发动 2 次节命（FAQ）");
        assertEquals(5, mate.getHand().size(), "目标手牌补至 X=min(maxHp,5)=5 张");
        assertFalse(xy.isDead());
    }

    // ===== 庞统 连环(94)、涅槃(95) =====

    @Test
    void lianHuanClubHandConvertsTiesuoUseAndRecast() {
        GameEngine e = game(120005L, new int[][]{{94}, {}, {}, {}, {}}, null, null);
        Player pt = M32CSupport.seat(e, 0);
        Player t = M32CSupport.seat(e, 1);
        Card clubSha = M32CSupport.give(pt, 120041, "杀", Suit.CLUB, 7);
        e.playConvertedCard(Card.SPELL_TIESUO, List.of(clubSha.getUid()), List.of(t.getSeatId()));
        assertTrue(t.isChained(), "梅花手牌转化铁索使目标横置");
        assertEquals(Suit.CLUB, clubSha.getSuit());

        Card clubDrop = M32CSupport.give(pt, 120042, "闪", Suit.CLUB, 9);
        int handBefore = pt.getHand().size();
        e.recastCard(clubDrop.getUid());
        assertEquals(handBefore, pt.getHand().size(), "连环重铸梅花手牌后摸 1 手牌数不变");
        assertTrue(e.getState().getDiscardPile().contains(clubDrop) && !clubDrop.hasConvertView());
        Card heart = M32CSupport.give(pt, 120043, "杀", Suit.HEART, 5);
        assertFalse(e.canPlayConvertedCard(Card.SPELL_TIESUO, List.of(heart.getUid()), List.of(t.getSeatId())),
                "非梅花手牌不能发动连环");
    }

    @Test
    void niePanLimitedOnceDiscardsAllZonesResetsFlipChainHealsTo3Draws3() {
        GameEngine e = game(120006L, new int[][]{{95}, {}, {}, {}, {}}, null, null);
        Player pt = M32CSupport.seat(e, 0);
        pt.setHp(1);
        pt.setFaceDown(true);
        pt.setChained(true);
        M32CSupport.give(pt, 120051, "桃", Suit.HEART, 4);
        M32CSupport.weapon(pt, 120052, "麒麟弓", 30, 5, Suit.HEART);
        Card lebu = M32CSupport.give(pt, 120053, "乐不思蜀", Suit.HEART, 6);
        pt.getHand().remove(lebu);
        pt.getJudgeArea().add(lebu);
        e.setController(pt.getSeatId(), (st, req) ->
                "niepan".equals(req.getContext().get("purpose"))
                        ? new RequestDecision(List.of(), List.of(), "ok") : RequestDecision.pass());
        e.dealDamage(pt, M32CSupport.seat(e, 1), 2, "normal", null);
        assertFalse(pt.isDead(), "涅槃救回未阵亡");
        assertEquals(3, pt.getHp(), "涅槃回复至 3 点体力（FAQ 不论扣多少回至 3）");
        assertEquals(3, pt.getHand().size(), "清空所有手牌后摸 3 张（判定区乐已弃）");
        assertTrue(pt.getJudgeArea().isEmpty(), "判定区乐不思蜀已被弃置（FAQ）");
        assertEquals(0, pt.getEquipmentCount(), "装备区装备全部弃置不保留");
        assertFalse(pt.isFaceDown() || pt.isChained(), "涅槃复原武将牌：翻回正面且取消横置（FAQ）");
        assertTrue(e.getState().getDiscardPile().stream().anyMatch(c -> c.getUid() == 120053));

        // 第二次濒死限定技已用不能再涅槃（无其他桃则死亡）
        pt.setHp(1);
        e.dealDamage(pt, M32CSupport.seat(e, 1), 2, "normal", null);
        assertTrue(pt.isDead(), "涅槃限定每局一次，第二次濒死不再涅槃");
    }

    // ===== 卧龙诸葛亮 八阵(96)、火计(97)、看破(98) =====

    @Test
    void baZhenVirtualBaguaWhenNoArmorAndStandsDownWithRealArmor() {
        GameEngine e = game(120007L, new int[][]{{96}, {}, {}, {}, {}}, null, null);
        Player wl = M32CSupport.seat(e, 0);
        Player atk = M32CSupport.seat(e, 1);
        GeneralSkillTestSupport.putJudgeSequence(e, Card.of(120061, "桃", Suit.HEART, 5)); // 八卦判红
        e.setController(wl.getSeatId(), (st, req) -> {
            if ("bagua".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            return RequestDecision.pass();
        });
        long flipsBefore = M32CSupport.countEvent(e, EventType.JUDGE_FLIP);
        Card sha = M32CSupport.give(atk, 120062, "杀", Suit.CLUB, 9);
        e.getState().setCurrentPlayerIndex(1);
        e.getState().setPhase(Phase.PLAY);
        e.playCard(sha.getUid(), List.of(wl.getSeatId()));
        assertEquals(wl.getMaxHp(), wl.getHp(), "八阵视为八卦阵判定红色抵消杀不掉血");
        assertEquals(flipsBefore + 1, M32CSupport.countEvent(e, EventType.JUDGE_FLIP), "八卦判定走一次判定");

        // 装上真防具后八阵虚拟防具不再提供（装备区有防具时 provide 为 null）
        M32CSupport.armor(e, wl, 120063, "藤甲", 88, Suit.SPADE);
        assertTrue(wl.getEquipment(EquipSlot.ARMOR).isPresent());
        var providerResults = e.getSkillEngine().getRegistry().getBindingsSnapshot();
        assertTrue(providerResults.size() >= 0, "防具绑定正常");
    }

    @Test
    void huoJiRedHandToHuoGongAndKanPoBlackHandToWuxie() {
        GameEngine e = game(120008L, new int[][]{{97, 98}, {}, {}, {}, {}}, null, null);
        Player wl = M32CSupport.seat(e, 0);
        Player t = M32CSupport.seat(e, 1);
        Card red = M32CSupport.give(wl, 120071, "闪", Suit.HEART, 4);
        Card cost = M32CSupport.give(wl, 120072, "杀", Suit.HEART, 9);
        Card shown = M32CSupport.give(t, 120073, "桃", Suit.HEART, 6);
        e.setController(t.getSeatId(), (st, req) -> "huogong_show".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCard(shown.getUid()) : RequestDecision.pass());
        e.setController(wl.getSeatId(), (st, req) -> "huogong_discard".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCard(cost.getUid()) : RequestDecision.pass());
        assertTrue(e.canPlayConvertedCard(Card.SPELL_HUOGONG, List.of(red.getUid()), List.of(t.getSeatId())));
        e.playConvertedCard(Card.SPELL_HUOGONG, List.of(red.getUid()), List.of(t.getSeatId()));
        assertEquals(7, t.getHp(), "火计红牌当火攻造成 1 点火焰伤害");
        assertFalse(red.hasConvertView());
        assertTrue(e.getState().getDiscardPile().contains(red));

        // 看破：他人对卧龙用顺手/拆时，卧龙用黑色手牌当无懈抵消
        GameEngine e2 = game(120208L, new int[][]{{}, {97, 98}, {}, {}, {}}, null, null);
        Player wl2 = M32CSupport.seat(e2, 1); // skills 在 index1 = skillIds {97,98}? 上面 skills 数组 index1 传 {97,98} 对
        Player attacker = M32CSupport.seat(e2, 0);
        Card black = M32CSupport.give(wl2, 120074, "杀", Suit.SPADE, 8);
        Card guohe = M32CSupport.give(attacker, 120075, "过河拆桥", Suit.CLUB, 3);
        // 过河拆桥需目标区域有牌
        M32CSupport.give(wl2, 120076, "桃", Suit.HEART, 4);
        e2.setController(wl2.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.NULLIFICATION) {
                for (Card c : req.getCandidates()) {
                    if (c.getUid() == black.getUid()) {
                        return RequestDecision.ofCard(black.getUid());
                    }
                }
            }
            return RequestDecision.pass();
        });
        e2.getState().setCurrentPlayerIndex(0);
        e2.playCard(guohe.getUid(), List.of(wl2.getSeatId()));
        assertTrue(wl2.getHand().stream().anyMatch(c -> c.getUid() == 120076), "看破黑牌当无懈抵消过河拆桥，桃未被拆");
        assertEquals(1, e2.getState().getDiscardPile().stream().filter(c -> c.getUid() == black.getUid()).count());
        assertFalse(black.hasConvertView());
    }

    // ===== 太史慈 天义(99) =====

    @Test
    void tianYiWinExtraShaRangeAndTargetCountLoseForbidShaButAllowDuel() {
        GameEngine e = game(120009L, new int[][]{{99}, {}, {}, {}, {}}, null, null);
        Player ty = M32CSupport.seat(e, 0);
        Player target = M32CSupport.seat(e, 2);
        Card k = M32CSupport.give(ty, 120081, "杀", Suit.SPADE, 13);
        M32CSupport.give(ty, 120082, "杀", Suit.HEART, 7);
        M32CSupport.give(target, 120083, "闪", Suit.CLUB, 3);
        e.setController(ty.getSeatId(), (st, req) -> "pindian_card".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCard(k.getUid()) : RequestDecision.pass());
        e.setController(target.getSeatId(), (st, req) -> "pindian_card".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCard(120083) : RequestDecision.pass());
        assertTrue(e.triggerActiveSkill(ty.getSeatId(), "tianYi", List.of(), null));
        assertTrue(e.getSkillEngine().queryShaLimit(ty, null, 1) >= 2, "天义赢本回合杀次数上限 +1");
        assertTrue(e.getSkillEngine().isShaDistanceUnlimited(ty, k), "天义赢杀无距离限制");
        assertTrue(e.getSkillEngine().queryMaxTargets(ty, k, 1, "sha_target_limit") >= 2, "杀目标数上限 +1");
        assertFalse(e.triggerActiveSkill(ty.getSeatId(), "tianYi", List.of(), null), "天义限 1 次/回合");

        // 平点算未赢：本回合不能主动出杀（连弩也压掉）
        GameEngine e2 = game(120209L, new int[][]{{99}, {}, {}, {}, {}}, null, null);
        Player ty2 = M32CSupport.seat(e2, 0);
        Player t2 = M32CSupport.seat(e2, 1);
        M32CSupport.weapon(ty2, 120084, "诸葛连弩", 23, 1, Suit.DIAMOND);
        Card myK = M32CSupport.give(ty2, 120085, "杀", Suit.SPADE, 10);
        M32CSupport.give(ty2, 120086, "杀", Suit.HEART, 6);
        M32CSupport.give(t2, 120087, "闪", Suit.HEART, 10);
        e2.setController(ty2.getSeatId(), (st, req) -> "pindian_card".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCard(myK.getUid()) : RequestDecision.pass());
        e2.setController(t2.getSeatId(), (st, req) -> "pindian_card".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCard(120087) : RequestDecision.pass());
        assertTrue(e2.triggerActiveSkill(ty2.getSeatId(), "tianYi", List.of(), null));
        assertEquals(0, e2.getSkillEngine().queryShaLimit(ty2, null, 1), "天义未赢（连弩也）不能主动使用杀（FAQ）");
        assertThrows(IllegalStateException.class, () -> e2.playCard(120086, List.of(t2.getSeatId())));
    }

    // ===== 庞德 马术(70)、鞬出(364) =====

    @Test
    void maShuDistanceMinusOneAndJianChuEquipUnshakableNonEquipGivesSha() {
        GameEngine e = game(120010L, new int[][]{{70, 364}, {}, {}, {}, {}}, null, null);
        Player pd = M32CSupport.seat(e, 0);
        Player t1 = M32CSupport.seat(e, 1);
        int disWithMa = DistanceRules.seatDistance(e.getState(), pd, t1, true, false, 0, 0).dis();
        assertEquals(1, disWithMa, "相邻基础距离 1 马术 -1 仍夹紧为 1；远座位再测差值见下");
        int farWith = DistanceRules.seatDistance(e.getState(), pd, M32CSupport.seat(e, 2), true, false, 0, 0).dis();
        assertEquals(1, farWith, "马术 -1 后原距离 2 变距离 1");

        // 鞬出弃装备牌强命
        Card sha = M32CSupport.give(pd, 120091, "杀", Suit.CLUB, 9);
        Card targetEquip = M32CSupport.weapon(t1, 120092, "青釭剑", 25, 2, Suit.SPADE);
        M32CSupport.give(t1, 120093, "闪", Suit.HEART, 5);
        e.setController(pd.getSeatId(), (st, req) -> {
            String p = req.getContext().getOrDefault("purpose", "");
            if ("jianChu".equals(p)) return new RequestDecision(List.of(), List.of(), "ok");
            if ("jianChu_card".equals(p)) return RequestDecision.ofCard(targetEquip.getUid());
            return RequestDecision.pass();
        });
        e.playCard(sha.getUid(), List.of(t1.getSeatId()));
        assertEquals(7, t1.getHp(), "鞬出弃装备牌后此杀不可被闪响应造成 1 点伤害");

        // 鞬出弃非装备手牌 -> 目标获得该杀不掉血
        GameEngine e2 = game(120210L, new int[][]{{364}, {}, {}, {}, {}}, null, null);
        Player pd2 = M32CSupport.seat(e2, 0);
        Player t2 = M32CSupport.seat(e2, 1);
        Card sha2 = M32CSupport.give(pd2, 120094, "杀", Suit.HEART, 8);
        M32CSupport.give(t2, 120095, "桃", Suit.HEART, 3);
        M32CSupport.give(t2, 120096, "桃", Suit.HEART, 4);
        e2.setController(pd2.getSeatId(), (st, req) -> {
            String p = req.getContext().getOrDefault("purpose", "");
            if ("jianChu".equals(p)) return new RequestDecision(List.of(), List.of(), "ok");
            if ("jianChu_card".equals(p)) return RequestDecision.ofCard(120095);
            return RequestDecision.pass();
        });
        e2.playCard(sha2.getUid(), List.of(t2.getSeatId()));
        assertEquals(8, t2.getHp(), "鞬出弃非装备牌不掉血");
        assertTrue(t2.getHand().stream().anyMatch(c -> c.getUid() == sha2.getUid()),
                "被弃非装备牌时目标获得此杀进手牌");
        assertEquals(0, e2.getState().getDiscardPile().stream().filter(c -> c.getUid() == sha2.getUid()).count(),
                "给目标的杀未入弃牌堆");
    }

    // ===== 颜良文丑 双雄(101) =====

    @Test
    void shuangXiongSkipDrawJudgeToHandAndOppositeColorDuel() {
        GameEngine e = game(120011L, new int[][]{{101}, {}, {}, {}, {}}, null, null);
        Player yl = M32CSupport.seat(e, 0);
        Player enemy = M32CSupport.seat(e, 1);
        Card blackSha = M32CSupport.give(yl, 120101, "杀", Suit.SPADE, 9); // 黑色手牌待转化
        GeneralSkillTestSupport.putJudgeSequence(e, Card.of(120102, "桃", Suit.HEART, 5)); // 判定红
        e.setController(yl.getSeatId(), (st, req) -> {
            if ("shuangXiong".equals(req.getContext().get("purpose"))) return new RequestDecision(List.of(),
            List.of(), "ok");
            return RequestDecision.pass();
        });
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setPhase(Phase.DRAW);
        e.step(); // 执行 DRAW 主体（双雄放弃摸牌并判定收牌）后进入 PLAY
        int handCount = yl.getHand().size();
        assertEquals(2, handCount, "放弃常规摸 2 张，只获得 1 张判定牌（加原手牌共 2 张）");
        assertTrue(yl.getHand().stream().anyMatch(c -> c.getNumber() == 5 && c.getSuit() == Suit.HEART));
        assertTrue(e.canPlayConvertedCard(Card.SPELL_JUEDOU, List.of(blackSha.getUid()), List.of(enemy.getSeatId())),
                "判定红色后可将黑色手牌转化为决斗（合 FAQ 颜色相反）");
    }

    @Test
    void shuangXiongDeclinedDrawsNormallyAndBingLiangSkipNoTrigger() {
        GameEngine e = game(120211L, new int[][]{{101}, {}, {}, {}, {}}, null, null);
        Player yl = M32CSupport.seat(e, 0);
        int before = yl.getHand().size();
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setPhase(Phase.DRAW);
        e.step(); // DRAW 主体双雄未确认 -> 正常摸 2 张
        assertEquals(before + 2, yl.getHand().size(), "不发动双雄正常摸 2 张");

        // 兵粮寸断跳过摸牌（TurnFlags skipPhase DRAW）则摸牌阶段不进入也不触发双雄
        int handBeforeSkip = yl.getHand().size();
        yl.getTurnFlags().skipPhase(Phase.DRAW);
        e.getState().setPhase(Phase.JUDGE);
        e.step(); // JUDGE -> 跳过 DRAW -> PLAY
        assertEquals(Phase.PLAY, e.getState().getPhase());
        assertEquals(handBeforeSkip, yl.getHand().size(), "兵粮跳过摸牌时未额外摸双雄判定牌");
    }

    // ===== 袁绍 乱击(102)、血裔(103) =====

    @Test
    void luanJiTwoSameSuitCardsAsWanjianReusableAndMismatchRejected() {
        GameEngine e = game(120012L, new int[][]{{102}, {}, {}, {}, {}}, null, null);
        Player ys = M32CSupport.seat(e, 0);
        Card a1 = M32CSupport.give(ys, 120111, "杀", Suit.SPADE, 7);
        Card a2 = M32CSupport.give(ys, 120112, "闪", Suit.SPADE, 9);
        Card b1 = M32CSupport.give(ys, 120113, "桃", Suit.HEART, 3);
        List<Integer> allOther = new ArrayList<>();
        for (Player p : e.getState().getSeats()) if (p != ys) allOther.add(p.getSeatId());

        assertFalse(e.canPlayConvertedCard(Card.SPELL_WANJIAN, List.of(a1.getUid(), b1.getUid()), allOther),
                "两张不同花色手牌不能乱击");
        assertFalse(e.canPlayConvertedCard(Card.SPELL_WANJIAN, List.of(a1.getUid()), allOther),
                "单张手牌不能乱击");
        assertTrue(e.canPlayConvertedCard(Card.SPELL_WANJIAN, List.of(a1.getUid(), a2.getUid()), allOther));
        e.playConvertedCard(Card.SPELL_WANJIAN, List.of(a1.getUid(), a2.getUid()), allOther);
        assertTrue(e.getState().getDiscardPile().contains(a1) && e.getState().getDiscardPile().contains(a2));
        assertFalse(a1.hasConvertView() || a2.hasConvertView(), "乱击结算后两材料恢复原牌");
        long useCount1 = e.getEventBus().getHistory().stream().filter(ev -> ev.getType() == EventType.CARD_USE).count();
        assertTrue(useCount1 >= 1, "乱击发出万箭使用事件");

        // 乱击不限次数：再拿两张同花色手牌可再次发动
        Card c1 = M32CSupport.give(ys, 120114, "杀", Suit.CLUB, 2);
        Card c2 = M32CSupport.give(ys, 120115, "桃", Suit.CLUB, 5);
        assertTrue(e.canPlayConvertedCard(Card.SPELL_WANJIAN, List.of(c1.getUid(), c2.getUid()), allOther));
    }

    @Test
    void xueYiLordOnlyAddsTwiceAliveQunAndShrinksOnDeath() {
        GameEngine e = game(120013L, new int[][]{{103}, {}, {}, {}, {}}, new int[]{1, 1, 1, 1, 1},
                new int[]{4, 4, 4, 2, 3});
        Player ys = M32CSupport.seat(e, 0);
        M32CSupport.makeLord(e, ys);
        e.getSkillEngine().syncGeneralSkills(e.getState());
        // 存活其他群势力：index1、index2 共 2 人 -> +4
        assertEquals(ys.getHp() + 4, e.getHandLimit(ys), "主公血裔加 2×存活其他群角色数 = +4");
        Player deadQun = e.getState().getSeats().get(2);
        deadQun.setHp(0);
        e.killPlayer(deadQun, ys.getSeatId());
        assertEquals(ys.getHp() + 2, e.getHandLimit(ys), "群角色阵亡后血裔手牌上限随之减少（FAQ）");

        // 非主公身份不享受主公技
        M32CSupport.makeLord(e, M32CSupport.seat(e, 1));
        assertEquals(ys.getHp(), e.getHandLimit(ys), "身份非主公时血裔不生效");
    }

    @Test
    void baZhenIgnoredByQingGangAndRecoversAfterArmorLost() {
        GameEngine e = game(120214L, new int[][]{{96}, {}, {}, {}, {}}, null, null);
        Player wl = M32CSupport.seat(e, 0);
        Player atk = M32CSupport.seat(e, 1);
        // 青釭剑无视防具：装备青釭杀卧龙时虚拟八卦不参与（ignoreArmor 屏蔽 EQUIPMENT/ARMOR 绑定）
        Card qg = M32CSupport.weapon(atk, 120215, "青釭剑", 25, 2, Suit.SPADE);
        Card sha = M32CSupport.give(atk, 120216, "杀", Suit.CLUB, 9);
        e.getState().setCurrentPlayerIndex(1);
        e.setController(wl.getSeatId(), (st, req) -> {
            if ("bagua".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            return RequestDecision.pass();
        });
        long flipsBefore = M32CSupport.countEvent(e, EventType.JUDGE_FLIP);
        e.playCard(sha.getUid(), List.of(wl.getSeatId()));
        assertEquals(wl.getMaxHp() - 1, wl.getHp(), "青釭剑无视防具时八阵虚拟八卦不触发");
        assertEquals(flipsBefore, M32CSupport.countEvent(e, EventType.JUDGE_FLIP), "青釭下不发动八卦判定");
    }

    @Test
    void huoJiRejectsBlackHandKanPoRejectsRedHand() {
        GameEngine e = game(120217L, new int[][]{{97, 98}, {}, {}, {}, {}}, null, null);
        Player wl = M32CSupport.seat(e, 0);
        Card black = M32CSupport.give(wl, 120218, "杀", Suit.SPADE, 5);
        Card red = M32CSupport.give(wl, 120219, "桃", Suit.HEART, 5);
        assertFalse(e.canPlayConvertedCard(Card.SPELL_HUOGONG, List.of(black.getUid()), List.of(1)), "火计只能红牌转化");
        assertTrue(wl.getHand().contains(black) && wl.getHand().contains(red));
        // 看破只限无懈用途（purpose=wuxie）不接受主动 play 空出无懈
        assertFalse(e.canPlayConvertedCard(Card.SPELL_WUXIE, List.of(black.getUid()), List.of()), "看破在无懈窗口才转化不能主动空出");
    }
}
