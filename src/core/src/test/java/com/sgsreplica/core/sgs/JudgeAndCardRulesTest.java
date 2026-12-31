package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.SkillCodes;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.rule.CardRules;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JudgeAndCardRulesTest {
    @Test
    void r03BoundariesSuitOverrideAndColorFromSuit() {
        assertTrue(CardRules.shandianJudgeSuccess(3, 2));
        assertTrue(CardRules.shandianJudgeSuccess(3, 9));
        assertFalse(CardRules.shandianJudgeSuccess(3, 1));
        assertFalse(CardRules.shandianJudgeSuccess(3, 10));
        assertFalse(CardRules.shandianJudgeSuccess(1, 5));

        Card heart = Card.of(1, "杀", Suit.HEART, 7);
        assertTrue(heart.isRed());
        assertFalse(heart.isBlack());
        Card spade = Card.of(2, "杀", Suit.SPADE, 7);
        assertTrue(spade.isBlack());
        assertFalse(spade.isRed());

        Card overridden = heart.withSuitOverride(Suit.SPADE);
        assertEquals(Suit.HEART, overridden.getSuit(), "原 suit 保留");
        assertTrue(overridden.isBlack(), "有效花色改写后红黑随之推导");
        assertTrue(CardRules.shandianJudgeSuccess(overridden), "R03 取 card 有效花色");
        assertFalse(CardRules.shandianJudgeSuccess(heart), "无改写红桃不是黑桃");
    }

    @Test
    void r04BracketsAndAllImmunityBranches() {
        Player seat = new Player(1, 1, new com.sgsreplica.core.sgs.model.Hero(1, "h", 4, List.of()), 4);
        Card blackSha = Card.of(1, "杀", Suit.SPADE, 7);
        Card redShan = Card.of(2, "闪", Suit.HEART, 7);

        assertTrue(CardRules.shandianCanUse(CardRules.contextOf(seat, true, false, blackSha)));

        seat.getSkills().add(SkillCodes.TIAN_MU);
        seat.setGdt1(false);
        assertFalse(CardRules.shandianCanUse(CardRules.contextOf(seat, true, false, blackSha)), "天幕且非 GDT1 免疫黑色非武将牌");
        seat.setGdt1(true);
        assertTrue(CardRules.shandianCanUse(CardRules.contextOf(seat, true, false, blackSha)), "天幕受 GDT1 限制的括号验证");

        seat.getSkills().clear();
        seat.getSkills().add(SkillCodes.WEI_MU);
        assertFalse(CardRules.shandianCanUse(CardRules.contextOf(seat, true, false, blackSha)), "帷幕不受 GDT1 限制");
        assertTrue(CardRules.shandianCanUse(CardRules.contextOf(seat, true, false, redShan)), "非黑色牌不触发帷幕免疫");
        assertTrue(CardRules.shandianCanUse(CardRules.contextOf(seat, true, false, blackSha.asGeneralCard(true))), "武将牌不触发帷幕免疫");

        seat.getSkills().clear();
        seat.getSkills().add(SkillCodes.QIAN_JIE);
        assertFalse(CardRules.shandianCanUse(CardRules.contextOf(seat, true, false, redShan)), "迁界/前缀不受黑色前提限制");
        seat.getSkills().clear();
        seat.getStates().add(SkillCodes.STATE_CAISHI);
        assertFalse(CardRules.shandianCanUse(CardRules.contextOf(seat, true, false, redShan)));
        seat.getStates().clear();

        seat.getStates().add(SkillCodes.STATE_JUZHAN);
        assertTrue(CardRules.shandianCanUse(CardRules.contextOf(seat, true, false, redShan)), "酒战开启但自身不在 targets 可用");
        seat.getJuZhanTargets().add(seat.getSeatId());
        assertFalse(CardRules.shandianCanUse(CardRules.contextOf(seat, true, false, redShan)), "酒战开启且自身在 targets 禁用");

        assertFalse(CardRules.shandianCanUse(CardRules.contextOf(seat, false, false, blackSha)), "父类 canUse 不通过");
        assertFalse(CardRules.shandianCanUse(CardRules.contextOf(seat, true, true, blackSha)), "判定区已有闪电不可用");

        seat.getJudgeArea().add(Card.of(50, "闪电", Suit.SPADE, 1));
        boolean hasSd = seat.getJudgeArea().stream().anyMatch(Card::isLightning);
        assertFalse(CardRules.shandianCanUse(CardRules.contextOf(seat, true, hasSd, blackSha)));
    }

    @Test
    void r06AndR07PurePriorities() {
        assertTrue(CardRules.bingliangJudgeSuccess(1, true, false, false));
        assertTrue(CardRules.bingliangJudgeSuccess(2, true, false, false));
        assertTrue(CardRules.bingliangJudgeSuccess(3, true, false, false));
        assertFalse(CardRules.bingliangJudgeSuccess(4, true, false, false), "梅花 base=false");

        assertFalse(CardRules.bingliangJudgeSuccess(1, true, true, true), "藕香优先级最高直接 false，即使 BOSS 反转也不执行");
        assertFalse(CardRules.bingliangJudgeSuccess(4, true, true, false));
        assertTrue(CardRules.bingliangJudgeSuccess(4, true, false, true), "BOSS 反转：梅花反转为成功");
        assertFalse(CardRules.bingliangJudgeSuccess(1, true, false, true), "BOSS 反转：红桃 base=true 被反转为 false");
        assertFalse(CardRules.bingliangJudgeSuccess(4, false, true, true), "座位不存在时不查技能返回 base(梅花=false)");
        assertTrue(CardRules.bingliangJudgeSuccess(2, false, true, true), "座位不存在返回 base(方块=true)");

        assertEquals(2, CardRules.tiesuoMaxTargetCnt(true, true, false, 2));
        assertEquals(1, CardRules.tiesuoMaxTargetCnt(true, true, true, 2));
        assertEquals(0, CardRules.tiesuoMaxTargetCnt(true, false, true, 2), "座位状态禁用 0 优先于伏焰 1");
        assertEquals(2, CardRules.tiesuoMaxTargetCnt(false, false, true, 2), "座位不存在返回默认上限");
        assertEquals(2, CardRules.tiesuoMaxTargetCnt(null, true, false));
    }

    @Test
    void judgeLightningHitAndMissViaUniformDecks() {
        GameConfig cfg = GameConfig.preset4(51L);
        GameEngine hit = new GameEngine(cfg);
        hit.initGame(TestSupport.heroes(4, 4), TestSupport.uniformDeck(60, "杀", Suit.SPADE, 5));
        Player pHit = hit.getState().getCurrentPlayer();
        pHit.setMaxHp(6);
        pHit.setHp(6);
        pHit.getJudgeArea().add(Card.of(6001, "闪电", Suit.HEART, 1));
        hit.step();
        assertEquals(Phase.JUDGE, hit.getState().getPhase());
        assertEquals(Phase.DRAW, hit.step(), "闪电判定后正常进入摸牌阶段");
        assertEquals(3, pHit.getHp(), "黑桃 5 命中闪电扣 3 点");
        assertTrue(pHit.getJudgeArea().isEmpty());
        assertEquals(2, hit.getState().getDiscardPile().size(), "闪电判定牌 + 翻出牌均入弃牌堆");

        List<EventType> types = hit.getEventBus().getHistory().stream().map(ev -> ev.getType()).toList();
        int beforeIdx = types.indexOf(EventType.JUDGE_BEFORE);
        int flipIdx = types.indexOf(EventType.JUDGE_FLIP);
        int afterIdx = types.indexOf(EventType.JUDGE_AFTER);
        assertTrue(beforeIdx >= 0 && beforeIdx < flipIdx && flipIdx < afterIdx, "判定事件顺序 BEFORE<FLIP<AFTER");

        GameEngine miss = new GameEngine(cfg);
        miss.initGame(TestSupport.heroes(4, 4), TestSupport.uniformDeck(60, "杀", Suit.HEART, 5));
        Player pMiss = miss.getState().getCurrentPlayer();
        pMiss.setMaxHp(6);
        pMiss.setHp(6);
        pMiss.getJudgeArea().add(Card.of(6002, "闪电", Suit.HEART, 1));
        miss.step();
        miss.step();
        assertEquals(6, pMiss.getHp(), "红桃 5 不命中闪电（默认未命中不传递）");
        assertTrue(miss.getEventBus().getHistory().stream()
                .anyMatch(ev -> ev.getType() == EventType.JUDGE_AFTER && "false".equals(ev.getAttributes().get("result"))));
    }

    @Test
    void judgeBingliangSuccessSkipsDrawAndKeepsHand() {
        GameEngine e = new GameEngine(GameConfig.preset4(52L));
        e.initGame(TestSupport.heroes(4, 4), TestSupport.uniformDeck(60, "杀", Suit.HEART, 5));
        Player cur = e.getState().getCurrentPlayer();
        int handBefore = cur.getHand().size();
        cur.getJudgeArea().add(Card.of(6101, "兵粮寸断", Suit.SPADE, 10));

        e.step();
        assertEquals(Phase.PLAY, e.step(), "红桃判定使兵粮成功 -> 跳过摸牌直接到出牌");
        assertEquals(handBefore, cur.getHand().size(), "被跳过摸牌后手牌数不变");
        assertFalse(cur.getTurnFlags().isPhaseSkipped(Phase.DRAW));
    }
}
