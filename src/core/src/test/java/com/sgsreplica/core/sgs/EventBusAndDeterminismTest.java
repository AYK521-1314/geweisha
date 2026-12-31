package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.event.EventBus;
import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.event.Trigger;
import com.sgsreplica.core.sgs.event.TriggerContext;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventBusAndDeterminismTest {
    private static Trigger namedTrigger(int prio, String id, List<String> calls) {
        return new Trigger() {
            @Override
            public int priority() {
                return prio;
            }

            @Override
            public void onEvent(GameEvent event, TriggerContext context) {
                calls.add(id);
            }
        };
    }

    @Test
    void priorityDescAndSamePriorityRegistrationOrderStable() {
        GameState dummy = new GameState(List.of(), null);
        EventBus bus = new EventBus(dummy);
        List<String> calls = new ArrayList<>();
        bus.subscribe(namedTrigger(5, "p5", calls));
        bus.subscribe(namedTrigger(10, "p10_a", calls));
        bus.subscribe(namedTrigger(10, "p10_b", calls));
        bus.subscribe(namedTrigger(-1, "pm1", calls));

        bus.subscribe(EventType.DAMAGE, new Trigger() {
            @Override
            public void onEvent(GameEvent event, TriggerContext context) {
                calls.add("only_damage");
            }
        });

        bus.publish(GameEvent.of(EventType.CARD_USE, 1));
        assertEquals(List.of("p10_a", "p10_b", "p5", "pm1"), calls, "优先级降序，同级按注册顺序稳定");

        calls.clear();
        bus.publish(GameEvent.of(EventType.DAMAGE, 1));
        assertEquals(List.of("p10_a", "p10_b", "p5", "only_damage", "pm1"), calls, "过滤类型事件按自身优先级参与排序");
        assertEquals(2, bus.getHistory().size());
    }

    @Test
    void listenerExceptionResetsDispatchGuard() {
        EventBus bus = new EventBus(new GameState(List.of(), null));
        boolean[] first = {true};
        bus.subscribe(new Trigger() {
            @Override
            public void onEvent(GameEvent event, TriggerContext context) {
                if (first[0]) {
                    first[0] = false;
                    throw new IllegalArgumentException("模拟监听器异常");
                }
            }
        });
        assertThrows(IllegalArgumentException.class, () -> bus.publish(GameEvent.of(EventType.GAME_INIT, 1)));
        // 第二次在同一 bus 上派发：若 dispatching 未在 finally 复位，这里会抛 IllegalStateException
        bus.publish(GameEvent.of(EventType.GAME_INIT, 1));
        assertEquals(2, bus.getHistory().size(), "异常后总线未卡死在派发态");
    }

    private static String runScriptedGame(long seed) {
        GameEngine e = new GameEngine(GameConfig.standard5(seed));
        e.initGame(TestSupport.heroes(5, 4), TestSupport.mixedDeck(120));
        for (Player p : e.getState().getSeats()) {
            p.equip(Equipment.weapon(new Card(50000 + p.getSeatId(), 1, 60, "刀", Suit.SPADE, 5), 4));
        }
        for (int tick = 0; tick < 120 && e.getState().getRound() <= 3 && !e.getState().isGameOver(); tick++) {
            if (e.hasPendingSha()) {
                if (pSeatHasShan(e)) {
                    e.respondShan();
                } else {
                    e.declineShan();
                }
                continue;
            }
            if (e.isDying()) {
                Player responder = e.getState().getSeatById(e.getCurrentPeachResponderSeatId());
                if (responder.getHand().stream().anyMatch(Card::isTao)) {
                    e.respondTaoInDying();
                } else {
                    e.passPeachInDying();
                }
                continue;
            }
            Phase phase = e.getState().getPhase();
            if (phase == Phase.PLAY) {
                Player cur = e.getState().getCurrentPlayer();
                if (cur.getTurnFlags().getShaUsed() == 0) {
                    for (Player t : e.getState().getSeats()) {
                        if (t != cur && !t.isDead()) {
                            try {
                                e.useSha(t.getSeatId());
                                break;
                            } catch (IllegalStateException | IllegalArgumentException ignored) {
                                // 继续找下一个目标
                            }
                        }
                    }
                }
            }
            if (e.hasPendingSha()) {
                continue;
            }
            if (e.getState().getPhase() == Phase.DISCARD) {
                Player cur = e.getState().getCurrentPlayer();
                while (cur.getHand().size() > cur.getHp()) {
                    e.discard(List.of(cur.getHand().get(0).getUid()));
                }
            }
            e.step();
        }
        return String.join("\n", e.getEventBus().getTraceLines()) + "\n===STATE===\n" + e.getState().toTraceString();
    }

    private static boolean pSeatHasShan(GameEngine e) {
        // pendingSha 的目标由 useSha 指定；按最后 CARD_TARGETED 事件定位目标
        List<GameEvent> hist = e.getEventBus().getHistory();
        for (int i = hist.size() - 1; i >= 0; i--) {
            GameEvent ev = hist.get(i);
            if (ev.getType() == EventType.CARD_TARGETED) {
                Player actual = e.getState().getSeatById(ev.getTargetSeatId());
                return actual.getHand().stream().anyMatch(Card::isShan);
            }
        }
        return false;
    }

    @Test
    void sameSeedTwoScriptedRunsProduceIdenticalEventAndStateTraces() {
        String run1 = runScriptedGame(12345L);
        String run2 = runScriptedGame(12345L);
        String runOther = runScriptedGame(54321L);
        assertEquals(run1, run2, "同种子两次完整脚本运行结果（事件流+终局状态）必须完全一致");
        assertNotEquals(run1, runOther, "不同种子牌序应不同");
        assertTrue(run1.lines().count() > 120, "脚本应产生足够多的真实规则事件");
    }
}
