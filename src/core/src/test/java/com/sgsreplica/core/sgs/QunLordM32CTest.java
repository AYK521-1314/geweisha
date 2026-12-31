package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipDest;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.JudgeRunner;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** M3-2C 群 4 将技能与护驾/激将主动/鬼才多人单测。 */
class QunLordM32CTest {

    private static GameEngine oneSkill(long seed, Phase phase, int skillId, int gender) {
        return M32CSupport.simple(seed, phase, List.of(skillId), gender);
    }

    // ---------- 华佗 急救(64) + 青囊(65) ----------

    @Test
    void jiJiuNotAvailableInOwnTurnEvenForDying() {
        GameEngine e = oneSkill(71001L, Phase.PLAY, 64, 1);
        Player ht = M32CSupport.seat(e, 0);
        M32CSupport.give(ht, 52001, "闪", Suit.HEART, 5);
        ht.setHp(0);
        assertTrue(e.queryConvertibleMaterials(ht, Card.SPELL_TAO, "dying_peach").isEmpty(),
                "急救仅回合外可用，华佗自己回合内不可红牌当桃");
        e.getState().setCurrentPlayerIndex(1);
        assertFalse(e.queryConvertibleMaterials(ht, Card.SPELL_TAO, "dying_peach").isEmpty(),
                "切到他人回合后红牌急救恢复可用");
    }

    @Test
    void jiJiuRedCardSavesOtherDyingWithOriginalSuitTrace() {
        GameEngine e = M32CSupport.game(71002L, Phase.PLAY,
                List.of(List.of(64), List.of(), List.of(), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, null, 8);
        Player ht = M32CSupport.seat(e, 0);
        Player victim = M32CSupport.seat(e, 1);
        M32CSupport.give(ht, 52010, "杀", Suit.HEART, 7);
        victim.setHp(0);
        // 当前回合角色为 seat2(距离无关) 使华佗回合外
        e.getState().setCurrentPlayerIndex(2);
        e.setController(ht.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.PEACH && !req.getCandidates().isEmpty()) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            return RequestDecision.pass();
        });
        e.getResolutionStack().push(new com.sgsreplica.core.sgs.resolution.DyingFrame(victim.getSeatId()));
        e.drainResolutionStack();
        assertEquals(1, victim.getHp(), "急救红牌当桃救回濒死角色");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, 52010));
        assertTrue(e.getEventBus().getHistory().stream()
                        .filter(ev -> ev.getType() == EventType.CARD_PLAY)
                        .anyMatch(ev -> "1".equals(ev.getAttributes().get("origSpellId"))),
                "急救转化 trace 记录原牌 spellId=1（原为杀）");
    }

    @Test
    void qingNangCanHealSelfAndLimitsOncePerTurn() {
        GameEngine e = oneSkill(71003L, Phase.PLAY, 65, 1);
        Player ht = M32CSupport.seat(e, 0);
        ht.setHp(5);
        Card cost = M32CSupport.give(ht, 52101, "闪", Suit.DIAMOND, 4);
        assertTrue(e.triggerActiveSkill(ht.getSeatId(), "qingNang", List.of(ht.getSeatId()),
                List.of(cost.getUid())));
        assertEquals(6, ht.getHp(), "青囊可选自己回血 1");
        M32CSupport.give(ht, 52102, "杀", Suit.CLUB, 7);
        assertFalse(e.triggerActiveSkill(ht.getSeatId(), "qingNang", List.of(ht.getSeatId()), null),
                "青囊限 1 次/回合");
    }

    @Test
    void qingNangRejectsFullHpAndEquippedSlotCardCost() {
        GameEngine e = oneSkill(71004L, Phase.PLAY, 65, 1);
        Player ht = M32CSupport.seat(e, 0);
        Player fullMate = M32CSupport.seat(e, 1);
        M32CSupport.give(ht, 52110, "杀", Suit.CLUB, 7);
        Card eqWeapon = M32CSupport.weapon(ht, 52111, "青釭剑", 25, 2, Suit.SPADE);
        assertFalse(e.triggerActiveSkill(ht.getSeatId(), "qingNang", List.of(fullMate.getSeatId()), null),
                "目标满血不可青囊");
        fullMate.setHp(5);
        assertFalse(e.triggerActiveSkill(ht.getSeatId(), "qingNang", List.of(fullMate.getSeatId()),
                        List.of(eqWeapon.getUid())), "已装备在装备槽的武器不能作为青囊手牌代价");
        assertTrue(e.triggerActiveSkill(ht.getSeatId(), "qingNang", List.of(fullMate.getSeatId()),
                List.of(52110)), "用真实手牌作代价青囊成功");
        assertEquals(6, fullMate.getHp());
    }

    // ---------- 吕布 无双(66) ----------

    @Test
    void wuShuangShaNeedsTwoShansAndOneShanFails() {
        GameEngine e = oneSkill(71005L, Phase.PLAY, 66, 1);
        Player lv = M32CSupport.seat(e, 0);
        M32CSupport.weapon(lv, 52200, "诸葛连弩", 23, 1, Suit.DIAMOND);
        Player t1 = M32CSupport.seat(e, 1);
        Player t2 = M32CSupport.seat(e, 4);
        Card s1 = M32CSupport.give(lv, 52201, "杀", Suit.CLUB, 7);
        Card shanA = M32CSupport.give(t1, 52202, "闪", Suit.DIAMOND, 2);
        Card shanB1 = M32CSupport.give(t2, 52203, "闪", Suit.DIAMOND, 3);
        Card shanB2 = M32CSupport.give(t2, 52204, "闪", Suit.HEART, 8);
        e.setController(t1.getSeatId(), (st, req) -> req.getType() == RequestType.SHAN
                && !req.getCandidates().isEmpty()
                ? RequestDecision.ofCard(req.getCandidates().get(0).getUid()) : RequestDecision.pass());
        e.setController(t2.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.SHAN) {
                return RequestDecision.ofCards(req.getCandidates().stream().limit(2).map(Card::getUid).toList(),
                        List.of());
            }
            return RequestDecision.pass();
        });
        e.playCard(s1.getUid(), List.of(t1.getSeatId()));
        assertEquals(7, t1.getHp(), "面对无双杀只出 1 闪仍受到 1 点伤害");
        Card s2 = M32CSupport.give(lv, 52205, "杀", Suit.CLUB, 8);
        e.playCard(s2.getUid(), List.of(t2.getSeatId()));
        assertEquals(8, t2.getHp(), "新目标出满 2 闪抵消无双杀");
        assertNotEquals(shanA.getUid(), shanB1.getUid());
        assertNotEquals(shanB1.getUid(), shanB2.getUid());
    }

    @Test
    void wuShuangDoesNotAffectShaFromOthers() {
        GameEngine e = oneSkill(71006L, Phase.PLAY, 66, 1);
        Player lv = M32CSupport.seat(e, 0);
        Player other = M32CSupport.seat(e, 1);
        Player t = M32CSupport.seat(e, 2);
        // 在 seat1 也挂一张普通杀由 seat1 出：seat1 没有无双，仅 1 闪即可抵消
        e.getState().setCurrentPlayerIndex(1);
        Card sha = M32CSupport.give(other, 52210, "杀", Suit.CLUB, 9);
        Card shan = M32CSupport.give(t, 52211, "闪", Suit.DIAMOND, 4);
        e.setController(t.getSeatId(), (st, req) -> req.getType() == RequestType.SHAN
                ? RequestDecision.ofCard(shan.getUid()) : RequestDecision.pass());
        assertEquals(1, e.getSkillEngine().queryResponseCount(t, other, sha, "sha_shan", 1));
        assertEquals(2, e.getSkillEngine().queryResponseCount(t, lv, sha, "sha_shan", 1), "吕布出杀才需 2 闪");
        e.playCard(sha.getUid(), List.of(t.getSeatId()));
        assertEquals(8, t.getHp(), "非吕布的杀出 1 闪即可抵消不掉血");
    }

    @Test
    void wuShuangDuelRequiresTwoShaPerResponse() {
        GameEngine e = oneSkill(71007L, Phase.PLAY, 66, 1);
        Player lv = M32CSupport.seat(e, 0);
        Player target = M32CSupport.seat(e, 1);
        assertEquals(2, e.getSkillEngine().queryResponseCount(target, lv, Card.of(52220, "决斗", Suit.SPADE, 1),
                "juedou_sha", 1));
        assertEquals(2, e.getSkillEngine().queryResponseCount(lv, target,
                Card.of(52220, "决斗", Suit.SPADE, 1), "juedou_sha", 1), "吕布自己响应决斗也需 2 杀（无双对双方都生效由对方参与者判定）");
        assertEquals(1, e.getSkillEngine().queryResponseCount(target, M32CSupport.seat(e, 2),
                Card.of(52221, "决斗", Suit.SPADE, 1), "juedou_sha", 1), "与吕布无关的决斗不需双杀");
    }

    // ---------- 貂蝉 闭月(67) + 离间(68) ----------

    @Test
    void biYueDrawsOneAtEndPhaseAfterDiscard() {
        GameEngine e = oneSkill(71008L, Phase.DISCARD, 67, 2);
        Player dc = M32CSupport.seat(e, 0);
        dc.setHp(1);
        for (int i = 0; i < 3; i++) {
            M32CSupport.give(dc, 52300 + i, "杀", Suit.CLUB, i + 2);
        }
        // DISCARD 主体不自动弃牌（由外部调 discard），先把超手牌弃到 hp 再 step 到 END
        e.discard(List.of(52300, 52301));
        M32CSupport.onConfirmOnly(e, dc, "biyue", false);
        assertEquals(Phase.END, e.step(), "从 DISCARD 正常 step 进入 END");
        // PHASE_START(END) 在进入 END 时已发出，验证闭月已摸 1 张
        assertEquals(2, dc.getHand().size(), "闭月在结束阶段摸 1（1 手牌变 2，不回头再弃）");
    }

    @Test
    void biYueDeclinedOrOtherPlayerEndNoDraw() {
        GameEngine e = oneSkill(71009L, Phase.END, 67, 2);
        Player dc = M32CSupport.seat(e, 0);
        // phase 已是 END 表示 PHASE_START 已发过，推进到下一玩家 PREPARE 再进下一玩家 END
        e.step();
        e.getState().setCurrentPlayerIndex(1);
        e.getState().setPhase(Phase.END);
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, new com.sgsreplica.core.sgs.skill.SkillContext(
                e, TriggerTiming.PHASE_START).setActor(M32CSupport.seat(e, 1))
                .setTarget(M32CSupport.seat(e, 1)).setPhase(Phase.END));
        assertEquals(0, dc.getHand().size(), "他人结束阶段不触发貂蝉闭月");
    }

    @Test
    void liJianFirstTargetPlaysFirstAndLoserDamagedByOtherMale() {
        GameEngine e = M32CSupport.game(71010L, Phase.PLAY,
                List.of(List.of(68), List.of(), List.of(), List.of(), List.of()),
                new int[]{2, 1, 1, 1, 1}, null, 8);
        Player dc = M32CSupport.seat(e, 0);
        Player m1 = M32CSupport.seat(e, 1);
        Player m2 = M32CSupport.seat(e, 2);
        Card cost = M32CSupport.give(dc, 52401, "闪", Suit.DIAMOND, 3);
        Card m1Sha = M32CSupport.give(m1, 52402, "杀", Suit.CLUB, 9);
        List<Integer> shaOrder = new ArrayList<>();
        e.setController(m1.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.SHA) {
                shaOrder.add(m1.getSeatId());
                return RequestDecision.ofCard(m1Sha.getUid());
            }
            return RequestDecision.pass();
        });
        assertTrue(e.triggerActiveSkill(dc.getSeatId(), "liJian",
                List.of(m1.getSeatId(), m2.getSeatId()), List.of(cost.getUid())));
        assertEquals(List.of(m1.getSeatId()), shaOrder, "targetIds[0] 为先出杀者（m1 先被要求出杀并出杀）");
        assertEquals(8, m1.getHp());
        assertEquals(7, m2.getHp(), "m1 出杀后 m2 无杀可出受 1 点决斗伤害");
        assertTrue(e.getEventBus().getHistory().stream().anyMatch(ev ->
                ev.getType() == EventType.DAMAGE && ev.getActorSeatId() == m1.getSeatId()
                        && ev.getTargetSeatId() == m2.getSeatId()),
                "离间决斗伤害来源为另一名男性 m1 而非貂蝉");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, cost.getUid()));
        assertEquals(0, e.getState().getDiscardPile().stream().filter(c -> c.getUid() < 0).count(),
                "离间虚拟决斗标记牌不进弃牌堆");
    }

    @Test
    void liJianRejectsBadTargetsAndLimitsOnce() {
        GameEngine e = M32CSupport.game(71011L, Phase.PLAY,
                List.of(List.of(68), List.of(), List.of(), List.of(), List.of()),
                new int[]{2, 1, 2, 1, 1}, null, 8);
        Player dc = M32CSupport.seat(e, 0);
        M32CSupport.give(dc, 52410, "闪", Suit.DIAMOND, 3);
        Player m1 = M32CSupport.seat(e, 1);
        Player female = M32CSupport.seat(e, 2);
        Player m3 = M32CSupport.seat(e, 3);
        assertFalse(e.triggerActiveSkill(dc.getSeatId(), "liJian", List.of(m1.getSeatId()), null), "离间须 2 目标");
        assertFalse(e.triggerActiveSkill(dc.getSeatId(), "liJian",
                List.of(m1.getSeatId(), female.getSeatId()), null), "含女性目标不可离间");
        assertFalse(e.triggerActiveSkill(dc.getSeatId(), "liJian",
                List.of(m1.getSeatId(), m1.getSeatId()), null), "两目标不能相同");
        assertFalse(e.triggerActiveSkill(dc.getSeatId(), "liJian",
                List.of(dc.getSeatId(), m1.getSeatId()), null), "离间不可含自己");
        assertTrue(e.triggerActiveSkill(dc.getSeatId(), "liJian",
                List.of(m1.getSeatId(), m3.getSeatId()), List.of(52410)), "两名其他男性可正常离间");
        assertFalse(e.triggerActiveSkill(dc.getSeatId(), "liJian",
                List.of(m1.getSeatId(), m3.getSeatId()), null), "离间限 1 次/回合，第二次拒绝");
    }

    @Test
    void liJianCostCanBeEquipmentAndWuxieCancelsDuel() {
        GameEngine e = M32CSupport.game(71012L, Phase.PLAY,
                List.of(List.of(68), List.of(), List.of(), List.of(), List.of()),
                new int[]{2, 1, 1, 1, 1}, null, 8);
        Player dc = M32CSupport.seat(e, 0);
        Player m1 = M32CSupport.seat(e, 1);
        Player m2 = M32CSupport.seat(e, 2);
        Card w = M32CSupport.weapon(dc, 52420, "青釭剑", 25, 2, Suit.SPADE);
        Card wuxie = M32CSupport.give(M32CSupport.seat(e, 3), 52421, "无懈可击", Suit.CLUB, 13);
        e.setController(M32CSupport.seat(e, 3).getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.NULLIFICATION) {
                return RequestDecision.ofCard(wuxie.getUid());
            }
            return RequestDecision.pass();
        });
        assertTrue(e.triggerActiveSkill(dc.getSeatId(), "liJian",
                List.of(m1.getSeatId(), m2.getSeatId()), List.of(w.getUid())));
        assertFalse(dc.getEquipment(EquipSlot.WEAPON).isPresent(), "离间可弃装备牌作代价");
        assertEquals(8, m1.getHp(), "无懈抵消决斗后无人受伤");
        assertEquals(8, m2.getHp());
        assertEquals(1, M32CSupport.countEvent(e, EventType.CARD_CANCELLED), "无懈抵消后发 CARD_CANCELLED");
        assertEquals(0, e.getState().getDiscardPile().stream().filter(c -> c.getUid() < 0).count(),
                "被无懈抵消后虚拟决斗牌仍不入弃牌堆");
        assertFalse(e.triggerActiveSkill(dc.getSeatId(), "liJian", List.of(m1.getSeatId(), m2.getSeatId()),
                null), "已发动过离间本回合不可再次");
    }

    // ---------- 华雄 耀武(495) ----------

    @Test
    void yaoWuRedShaHealsHurtSourceWhenChosen() {
        GameEngine e = oneSkill(71013L, Phase.PLAY, 495, 1);
        Player hx = M32CSupport.seat(e, 0);
        Player atk = M32CSupport.seat(e, 1);
        e.getState().setCurrentPlayerIndex(1);
        atk.setHp(5);
        Card redSha = M32CSupport.give(atk, 52501, "杀", Suit.HEART, 9);
        AtomicInteger asks = new AtomicInteger();
        e.setController(atk.getSeatId(), (st, req) -> {
            if ("yaoWu_choice".equals(req.getContext().get("purpose"))) {
                asks.incrementAndGet();
                return new RequestDecision(List.of(), List.of(), "heal");
            }
            return RequestDecision.pass();
        });
        e.playCard(redSha.getUid(), List.of(hx.getSeatId()));
        assertEquals(7, hx.getHp(), "华雄被红色杀扣 1 血");
        assertEquals(1, asks.get(), "耀武锁定自动询问来源选择");
        assertEquals(6, atk.getHp(), "来源选择回血后回复 1 点体力");
    }

    @Test
    void yaoWuDrawBranchAndFullHpFallbackToDraw() {
        GameEngine e = oneSkill(71014L, Phase.PLAY, 495, 1);
        Player hx = M32CSupport.seat(e, 0);
        Player atk = M32CSupport.seat(e, 1);
        e.getState().setCurrentPlayerIndex(1);
        atk.setHp(5);
        Card r1 = M32CSupport.give(atk, 52510, "杀", Suit.DIAMOND, 6);
        e.setController(atk.getSeatId(), (st, req) ->
                new RequestDecision(List.of(), List.of(), "draw"));
        e.playCard(r1.getUid(), List.of(hx.getSeatId()));
        assertEquals(5, atk.getHp(), "选摸牌分支不回血");
        assertEquals(1, atk.getHand().size(), "原 1 张杀打出后选摸牌摸回 1 张");

        // 满血来源即便请求 heal 也因不可回血只能摸牌
        GameEngine e2 = oneSkill(710140L, Phase.PLAY, 495, 1);
        Player hx2 = M32CSupport.seat(e2, 0);
        Player atk2 = M32CSupport.seat(e2, 1);
        e2.getState().setCurrentPlayerIndex(1);
        Card r2 = M32CSupport.give(atk2, 52511, "杀", Suit.DIAMOND, 7);
        e2.setController(atk2.getSeatId(), (st, req) ->
                new RequestDecision(List.of(), List.of(), "heal"));
        e2.playCard(r2.getUid(), List.of(hx2.getSeatId()));
        assertEquals(8, atk2.getHp(), "满血来源不增加体力");
        assertEquals(1, atk2.getHand().size(), "满血不可回血回退为摸 1 张牌");
    }

    @Test
    void yaoWuTriggeredByWushengRedCardConvertedSha() {
        GameEngine e = M32CSupport.game(71015L, Phase.PLAY,
                List.of(List.of(495), List.of(33), List.of(), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, null, 8);
        Player hx = M32CSupport.seat(e, 0);
        Player guan = M32CSupport.seat(e, 1);
        e.getState().setCurrentPlayerIndex(1);
        Card redShan = M32CSupport.give(guan, 52520, "闪", Suit.HEART, 8);
        AtomicInteger asks = new AtomicInteger();
        e.setController(guan.getSeatId(), (st, req) -> {
            if ("yaoWu_choice".equals(req.getContext().get("purpose"))) {
                asks.incrementAndGet();
                return new RequestDecision(List.of(), List.of(), "draw");
            }
            return RequestDecision.pass();
        });
        assertTrue(e.canPlayConvertedCard(Card.SPELL_SHA, List.of(redShan.getUid()), List.of(hx.getSeatId())));
        e.playConvertedCard(Card.SPELL_SHA, List.of(redShan.getUid()), List.of(hx.getSeatId()));
        assertEquals(7, hx.getHp(), "武圣红色牌转化杀对华雄造成 1 点伤害");
        assertEquals(1, asks.get(), "红色转化杀同样触发耀武");
    }

    @Test
    void yaoWuNotTriggeredByBlackShaOrDodgedRedSha() {
        GameEngine e = oneSkill(71016L, Phase.PLAY, 495, 1);
        Player hx = M32CSupport.seat(e, 0);
        Player atk = M32CSupport.seat(e, 1);
        M32CSupport.weapon(atk, 52529, "诸葛连弩", 23, 1, Suit.DIAMOND);
        e.getState().setCurrentPlayerIndex(1);
        Card blackSha = M32CSupport.give(atk, 52530, "杀", Suit.SPADE, 4);
        AtomicInteger asks = new AtomicInteger();
        e.setController(atk.getSeatId(), (st, req) -> {
            if ("yaoWu_choice".equals(req.getContext().get("purpose"))) {
                asks.incrementAndGet();
            }
            return new RequestDecision(List.of(), List.of(), "draw");
        });
        e.playCard(blackSha.getUid(), List.of(hx.getSeatId()));
        assertEquals(7, hx.getHp(), "黑杀正常造成伤害");
        assertEquals(0, asks.get(), "黑杀不触发耀武");

        Card redSha = M32CSupport.give(atk, 52531, "杀", Suit.HEART, 5);
        Card shan = M32CSupport.give(hx, 52532, "闪", Suit.HEART, 2);
        e.setController(hx.getSeatId(), (st, req) -> req.getType() == RequestType.SHAN
                ? RequestDecision.ofCard(shan.getUid()) : RequestDecision.pass());
        e.playCard(redSha.getUid(), List.of(hx.getSeatId()));
        assertEquals(7, hx.getHp(), "红杀被闪抵消不掉血");
        assertEquals(0, asks.get(), "未造成伤害的红杀不触发耀武");
    }

    // ---------- 曹操 护驾(43) 补充 ----------

    @Test
    void huJiaOnWanjianUsesWeiAllyShan() {
        GameEngine e = M32CSupport.game(71017L, Phase.PLAY,
                List.of(List.of(43), List.of(), List.of(), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, new int[]{1, 1, 2, 4, 2}, 8);
        Player cc = M32CSupport.seat(e, 0);
        Player wei = M32CSupport.seat(e, 1);
        Player other = M32CSupport.seat(e, 2);
        M32CSupport.makeLord(e, cc);
        Card shan = M32CSupport.give(wei, 52601, "闪", Suit.DIAMOND, 4);
        Card wanjian = M32CSupport.give(other, 52602, "万箭齐发", Suit.HEART, 1);
        e.getState().setCurrentPlayerIndex(2);
        e.setController(wei.getSeatId(), (st, req) -> "hujia".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCard(shan.getUid()) : RequestDecision.pass());
        e.playCard(wanjian.getUid(), List.of(cc.getSeatId(), M32CSupport.seat(e, 3).getSeatId()));
        assertEquals(8, cc.getHp(), "曹操万箭响应由魏盟友护驾代闪不掉血");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, shan.getUid()));
        assertEquals(1, M32CSupport.countAttr(e, EventType.CARD_PLAY, "proxy", "hujia"));
    }

    @Test
    void huJiaRunsBeforeBaguaAndSkipsBaguaWhenProxyShanProvided() {
        GameEngine e = M32CSupport.game(71018L, Phase.PLAY,
                List.of(List.of(43), List.of(), List.of(), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, new int[]{1, 1, 2, 4, 2}, 8);
        Player cc = M32CSupport.seat(e, 0);
        Player wei = M32CSupport.seat(e, 1);
        Player atk = M32CSupport.seat(e, 4);
        M32CSupport.makeLord(e, cc);
        M32CSupport.armor(e, cc, 52610, "八卦阵", 16, Suit.SPADE);
        Card shan = M32CSupport.give(wei, 52611, "闪", Suit.DIAMOND, 4);
        Card sha = M32CSupport.give(atk, 52612, "杀", Suit.CLUB, 8);
        e.getState().setCurrentPlayerIndex(2);
        e.getState().setCurrentPlayerIndex(4);
        long flipsBefore = M32CSupport.countEvent(e, EventType.JUDGE_FLIP);
        e.setController(wei.getSeatId(), (st, req) -> "hujia".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCard(shan.getUid()) : RequestDecision.pass());
        e.setController(cc.getSeatId(), (st, req) -> req.getType() == RequestType.CONFIRM
                && "bagua".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCard(req.getCandidates().get(0).getUid()) : RequestDecision.pass());
        e.playCard(sha.getUid(), List.of(cc.getSeatId()));
        assertEquals(8, cc.getHp(), "护驾代闪已抵消杀");
        assertEquals(flipsBefore, M32CSupport.countEvent(e, EventType.JUDGE_FLIP),
                "护驾提供闪满足所需数量后不再触发八卦判定（先护驾后八卦）");
    }

    @Test
    void huJiaDeclinedByWeiAllyThenBaguaStillJudges() {
        GameEngine e = M32CSupport.game(71019L, Phase.PLAY,
                List.of(List.of(43), List.of(), List.of(), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, new int[]{1, 1, 2, 4, 2}, 8);
        Player cc = M32CSupport.seat(e, 0);
        Player wei = M32CSupport.seat(e, 1);
        Player atk = M32CSupport.seat(e, 4);
        M32CSupport.makeLord(e, cc);
        M32CSupport.armor(e, cc, 52620, "八卦阵", 16, Suit.SPADE);
        M32CSupport.give(wei, 52621, "闪", Suit.DIAMOND, 4);
        Card sha = M32CSupport.give(atk, 52622, "杀", Suit.CLUB, 8);
        GeneralSkillTestSupport.putJudgeSequence(e, Card.of(52629, "杀", Suit.HEART, 6));
        e.getState().setCurrentPlayerIndex(4);
        long flipsBefore = M32CSupport.countEvent(e, EventType.JUDGE_FLIP);
        // 魏盟友控制器 pass 拒护驾，曹操八卦 confirm 同意
        e.setController(cc.getSeatId(), (st, req) -> req.getType() == RequestType.CONFIRM
                && "bagua".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCard(req.getCandidates().get(0).getUid()) : RequestDecision.pass());
        e.playCard(sha.getUid(), List.of(cc.getSeatId()));
        assertEquals(flipsBefore + 1, M32CSupport.countEvent(e, EventType.JUDGE_FLIP), "护驾无人代闪时八卦正常判定");
        assertEquals(8, cc.getHp(), "八卦判红出视为闪挡住杀");
    }

    // ---------- 刘备 激将主动与响应补充 ----------

    @Test
    void jiJiangActivePlayCountsLiuBeiShaUsedAndDiscard() {
        int[] countries = {2, 2, 1, 4, 3};
        GameEngine e = M32CSupport.game(71020L, Phase.PLAY,
                List.of(List.of(32), List.of(), List.of(), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, countries, 4);
        Player lb = M32CSupport.seat(e, 0);
        Player shu = M32CSupport.seat(e, 1);
        Player target = M32CSupport.seat(e, 4);
        M32CSupport.makeLord(e, lb);
        Card allySha = M32CSupport.give(shu, 52701, "杀", Suit.SPADE, 7);
        e.setController(shu.getSeatId(), (st, req) -> req.getType() == RequestType.SHA
                ? RequestDecision.ofCard(allySha.getUid()) : RequestDecision.pass());
        e.playLordProxySha(List.of(target.getSeatId()));
        assertEquals(1, lb.getTurnFlags().getShaUsed(), "主动激将计入刘备 shaUsed");
        assertEquals(0, shu.getTurnFlags().getShaUsed(), "盟友代打不计盟友 shaUsed");
        assertTrue(lb.getTurnFlags().isShaUsedOrPlayed());
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, allySha.getUid()), "盟友真杀已打出进弃牌堆");
        assertEquals(1, M32CSupport.countAttr(e, EventType.CARD_USE, "proxy", "jijiang"));
    }

    @Test
    void jiJiangActiveTryReturnsFalseWhenAllyDeclinesAndNoShaUsed() {
        int[] countries = {2, 2, 1, 4, 3};
        GameEngine e = M32CSupport.game(71021L, Phase.PLAY,
                List.of(List.of(32), List.of(), List.of(), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, countries, 4);
        Player lb = M32CSupport.seat(e, 0);
        Player shu = M32CSupport.seat(e, 1);
        M32CSupport.makeLord(e, lb);
        M32CSupport.give(shu, 52710, "杀", Suit.SPADE, 7);
        assertFalse(e.tryPlayLordProxySha(List.of(2)), "盟友拒绝代打时 try 返回 false");
        assertEquals(0, lb.getTurnFlags().getShaUsed(), "未打出杀不计刘备 shaUsed");
        assertEquals(1, shu.getHand().size(), "盟友杀未被消耗");
        assertThrows(IllegalStateException.class, () -> e.playLordProxySha(List.of(2)),
                "严格入口 playLordProxySha 无盟友代打时抛异常");
    }

    @Test
    void jiJiangActiveRangeCheckedAgainstLordNotAlly() {
        // 盟友装备大射程武器不应给刘备加射程：刘备无武器攻击距离 2 的目标应判超射程
        int[] countries = {2, 2, 1, 4, 3};
        GameEngine e = M32CSupport.game(71022L, Phase.PLAY,
                List.of(List.of(32), List.of(), List.of(), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, countries, 4);
        Player lb = M32CSupport.seat(e, 0);
        Player shu = M32CSupport.seat(e, 1);
        M32CSupport.makeLord(e, lb);
        M32CSupport.weapon(shu, 52720, "方天画戟", 29, 4, Suit.SPADE);
        M32CSupport.give(shu, 52721, "杀", Suit.SPADE, 7);
        e.setController(shu.getSeatId(), (st, req) -> req.getType() == RequestType.SHA
                ? RequestDecision.ofCard(req.getCandidates().get(0).getUid()) : RequestDecision.pass());
        // 目标 seat3 与刘备座位 0 距离 2（>刘备射程 1）
        assertFalse(e.tryPlayLordProxySha(List.of(3)), "目标超出刘备自身攻击范围时不可主动激将");
        assertEquals(0, lb.getTurnFlags().getShaUsed());
    }

    // ---------- 司马懿 鬼才(48) 多人改判补充 ----------

    @Test
    void guiCaiMultiOrderStartsFromCurrentPlayerAndEachOnce() {
        GameEngine e = M32CSupport.game(71023L, Phase.PLAY,
                List.of(List.of(), List.of(48), List.of(), List.of(48), List.of()),
                new int[]{1, 1, 1, 1, 1}, null, 8);
        // 当前回合角色设为 index 2 (座位 3)：行动顺序从 index 2 起 -> index 3(座位4) 先问，index 1(座位2) 后问
        e.getState().setCurrentPlayerIndex(2);
        Player r1 = M32CSupport.seat(e, 1);
        Player r2 = M32CSupport.seat(e, 3);
        Card cAtR1 = M32CSupport.give(r1, 52801, "桃", Suit.HEART, 9);
        Card cAtR2 = M32CSupport.give(r2, 52802, "杀", Suit.SPADE, 5);
        Card reserve1 = M32CSupport.give(r1, 52803, "闪", Suit.DIAMOND, 2);
        Card reserve2 = M32CSupport.give(r2, 52804, "闪", Suit.DIAMOND, 3);
        List<Integer> askOrder = new ArrayList<>();
        for (Player replacer : List.of(r1, r2)) {
            int seatId = replacer.getSeatId();
            e.setController(seatId, (st, req) -> {
                if (req.getType() == RequestType.CONFIRM && "guicai".equals(req.getContext().get("purpose"))) {
                    askOrder.add(seatId);
                    return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                }
                if (req.getType() == RequestType.CHOOSE_CARDS
                        && "guicai_card".equals(req.getContext().get("purpose"))) {
                    int wantUid = seatId == r2.getSeatId() ? cAtR2.getUid() : cAtR1.getUid();
                    for (Card c : req.getCandidates()) {
                        if (c.getUid() == wantUid) {
                            return RequestDecision.ofCard(wantUid);
                        }
                    }
                }
                return RequestDecision.pass();
            });
        }
        GeneralSkillTestSupport.putJudgeSequence(e, Card.of(52809, "杀", Suit.CLUB, 1));
        long flipsBefore = M32CSupport.countEvent(e, EventType.JUDGE_FLIP);
        JudgeRunner.Result res = e.runSkillJudge(M32CSupport.seat(e, 2), null, "guicai_multi_order",
                (flip, o) -> flip != null && flip.getSuit() == Suit.HEART);
        assertEquals(List.of(r2.getSeatId(), r1.getSeatId()), askOrder,
                "从当前回合角色起按行动顺序先问座位 4 再问座位 2，且每人各问 1 次");
        assertTrue(res.success(), "最后改判者 r1 的红桃牌为最终生效牌");
        assertEquals(flipsBefore + 1, M32CSupport.countEvent(e, EventType.JUDGE_FLIP), "全程只翻 1 张判定牌");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, cAtR1.getUid()));
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, cAtR2.getUid()),
                "被后手顶替的中间改判牌也恰入弃牌堆 1 次");
        assertTrue(r1.getHand().contains(reserve1) && r2.getHand().contains(reserve2));
        assertEquals(1, r1.getHand().size());
        assertEquals(1, r2.getHand().size());
    }

}
