package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.ai.LinShanHeroes;
import com.sgsreplica.core.sgs.ai.StandardDeck;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.PlayerController;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

/** B1-2a 测试共用夹具：按林山武将表组局、真实 SpellId/typeId 克隆牌、按 purpose 排队的脚本控制器。 */
final class B12aSupport {
    private static final List<Card> PROTOS = StandardDeck.buildWithJunZheng();

    private B12aSupport() {
    }

    static Card proto(int spellId) {
        for (Card c : PROTOS) {
            if (c.getSpellId() == spellId) {
                return c;
            }
        }
        throw new IllegalArgumentException("标准/军争牌堆无 SpellId 原型: " + spellId);
    }

    static Card protoName(String name) {
        for (Card c : PROTOS) {
            if (name.equals(c.getName())) {
                return c;
            }
        }
        throw new IllegalArgumentException("牌堆无名称原型: " + name);
    }

    static Card c(int uid, int spellId, Suit suit) {
        Card p = proto(spellId);
        return cloneWith(p, uid, suit == null ? p.getSuit() : suit, 7);
    }

    static Card cn(int uid, int spellId, Suit suit, int number) {
        Card p = proto(spellId);
        return cloneWith(p, uid, suit == null ? p.getSuit() : suit, number);
    }

    static Card weapon(int uid, String name) {
        Card p = protoName(name);
        return cloneWith(p, uid, p.getSuit(), p.getNumber());
    }

    private static Card cloneWith(Card p, int uid, Suit suit, int number) {
        int typeId = switch (p.equipSlotOrNull() == null ? "" : p.equipSlotOrNull().name()) {
            case "WEAPON" -> 3;
            case "ARMOR" -> 4;
            case "HORSE_MINUS" -> 5;
            case "HORSE_PLUS" -> 6;
            case "TREASURE" -> 7;
            default -> 0;
        };
        return new Card(uid, p.getCardId(), p.getSpellId(), p.getName(), suit, number, typeId, 0, false, null);
    }

    static Hero poolHero(int id) {
        for (Hero h : LinShanHeroes.mixedPool58()) {
            if (h.getGeneralId() == id) {
                return h;
            }
        }
        throw new IllegalArgumentException("58 池无武将 " + id);
    }

    static GameEngine engine(long seed, Integer... heroIds) {
        List<Hero> pool = LinShanHeroes.mixedPool58();
        Hero[] heroes = new Hero[5];
        for (int i = 0; i < 5; i++) {
            Integer id = heroIds != null && i < heroIds.length ? heroIds[i] : null;
            Hero found = null;
            if (id != null) {
                for (Hero h : pool) {
                    if (h.getGeneralId() == id) {
                        found = h;
                    }
                }
            }
            heroes[i] = found != null ? found : new Hero(900 + i, "白板" + i, 4, List.of(), 1, 1);
        }
        return engineWithHeroes(seed, heroes);
    }

    static GameEngine engineWithHeroes(long seed, Hero... heroes) {
        GameEngine e = new GameEngine(GameConfig.standard5(seed));
        e.initGame(java.util.Arrays.asList(heroes), StandardDeck.buildWithJunZheng());
        for (Player p : e.getState().getSeats()) {
            p.getHand().clear();
            p.getJudgeArea().clear();
            p.setFaceDown(false);
            p.setChained(false);
            p.setHp(p.getMaxHp());
            p.getTurnFlags().clearAll();
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setRound(1);
        e.getState().setPhase(Phase.PREPARE);
        return e;
    }

    static void setTurn(GameEngine e, Player current, Phase phase) {
        e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(current));
        e.getState().setPhase(phase);
    }

    private static int judgeUidSeq = 890000;

    static void judgeTop(GameEngine e, Suit suit) {
        Card top = cn(++judgeUidSeq, 1, suit, 5);
        e.getState().getDrawPile().reorderTop(List.of(top), List.of());
    }

    static void judgeTopCards(GameEngine e, Card... tops) {
        e.getState().getDrawPile().reorderTop(List.of(tops), List.of());
    }

    static Player findPlayer(GameEngine e, int skillId) {
        for (Player p : e.getState().getSeats()) {
            if (p.getActiveGeneralSkillIds().contains(skillId)) {
                return p;
            }
        }
        return null;
    }

    static Scripted script(GameEngine e, int seatId, Scripted sc) {
        e.setController(seatId, sc);
        return sc;
    }

    static Scripted sc(GameEngine e, int seatId) {
        Scripted s = new Scripted();
        script(e, seatId, s);
        return s;
    }

    static RequestDecision ok() {
        return new RequestDecision(List.of(), List.of(), "ok");
    }

    static RequestDecision act(String action) {
        return new RequestDecision(List.of(), List.of(), action);
    }

    static RequestDecision seatPick(int... seatIds) {
        List<Integer> ids = new ArrayList<>();
        for (int s : seatIds) {
            ids.add(s);
        }
        return new RequestDecision(List.of(), ids, ids.isEmpty() ? "pass" : String.valueOf(ids.get(0)));
    }

    static RequestDecision cardsPick(int... uids) {
        List<Integer> ids = new ArrayList<>();
        for (int u : uids) {
            ids.add(u);
        }
        return RequestDecision.ofCards(ids, List.of());
    }

    static final class Scripted implements PlayerController {
        final Map<String, Deque<RequestDecision>> byPurpose = new TreeMap<>();
        final Map<RequestType, Deque<RequestDecision>> byType = new HashMap<>();
        final List<Request> log = new ArrayList<>();
        Function<Request, RequestDecision> fallback = req -> RequestDecision.pass();

        Scripted fallback(Function<Request, RequestDecision> fn) {
            this.fallback = fn;
            return this;
        }

        Scripted on(String purpose, RequestDecision... ds) {
            Deque<RequestDecision> q = byPurpose.computeIfAbsent(purpose, k -> new ArrayDeque<>());
            q.addAll(Arrays.asList(ds));
            return this;
        }

        Scripted onType(RequestType type, RequestDecision... ds) {
            byType.computeIfAbsent(type, k -> new ArrayDeque<>()).addAll(Arrays.asList(ds));
            return this;
        }

        long countPurpose(String purpose) {
            return log.stream().filter(r -> purpose.equals(r.getContext().get("purpose"))).count();
        }

        List<Request> byPurposeList(String purpose) {
            return log.stream().filter(r -> purpose.equals(r.getContext().get("purpose"))).toList();
        }

        @Override
        public RequestDecision respond(com.sgsreplica.core.sgs.model.GameState state, Request req) {
            log.add(req);
            String p = req.getContext().get("purpose");
            Deque<RequestDecision> q = p == null ? null : byPurpose.get(p);
            if (q != null && !q.isEmpty()) {
                return q.pollFirst();
            }
            Deque<RequestDecision> qt = byType.get(req.getType());
            if (qt != null && !qt.isEmpty()) {
                return qt.pollFirst();
            }
            RequestDecision fb = fallback.apply(req);
            return fb == null ? RequestDecision.pass() : fb;
        }
    }
}
