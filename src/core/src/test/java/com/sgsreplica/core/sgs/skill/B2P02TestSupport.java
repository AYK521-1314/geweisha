package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.ai.B2Pack2Heroes;
import com.sgsreplica.core.sgs.ai.StandardDeck;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** B2 第 2 包单测公共夹具（非测试类）：5 人干净场景、可控应答映射、精确牌构造与判定牌堆置顶。 */
final class B2P02TestSupport {
    private B2P02TestSupport() {
    }

    static Hero hero(int cid) {
        for (Hero h : B2Pack2Heroes.pack2All()) {
            if (h.getGeneralId() == cid) {
                return h;
            }
        }
        throw new IllegalArgumentException("未找到 P02 武将 " + cid);
    }

    static GameEngine scene(Hero main, long seed) {
        List<Hero> heroes = new ArrayList<>();
        heroes.add(main);
        for (int i = 0; i < 4; i++) {
            heroes.add(new Hero(7000 + i, "陪练" + i, 4, List.of(), 1, 1));
        }
        GameEngine e = new GameEngine(GameConfig.standard5(seed));
        e.initGame(heroes, StandardDeck.buildWithJunZheng());
        for (Player p : e.getState().getSeats()) {
            p.getHand().clear();
            p.setHp(p.getMaxHp());
            e.getState().setPhase(Phase.PLAY);
            setDefaultController(e, p.getSeatId());
        }
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setPhase(Phase.PLAY);
        e.getSkillEngine().syncGeneralSkills(e.getState());
        for (String k : new ArrayList<>(e.getState().getGlobalMarks().keySet())) {
            if (k.startsWith("tm:") || k.startsWith("as:")) {
                e.getState().removeGlobalMark(k);
            }
        }
        return e;
    }

    static GameEngine scene(int cid, long seed) {
        return scene(hero(cid), seed);
    }

    static void setDefaultController(GameEngine e, int seatId) {
        e.setController(seatId, (st, req) -> defaultDecision(req));
    }

    static RequestDecision defaultDecision(com.sgsreplica.core.sgs.resolution.Request req) {
        String p = req.getContext().getOrDefault("purpose", "");
        if (p.startsWith("sn_opt:")) {
            return new RequestDecision(List.of(), List.of(), "default_pick_first");
        }
        if (req.getType() == RequestType.CONFIRM && !req.getCandidates().isEmpty()) {
            return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
        }
        if ((req.getType() == RequestType.SHA || req.getType() == RequestType.SHAN) && !req
            .getCandidates().isEmpty()) {
            int want = Math.min(req.getCandidates().size(), Math.max(1, req.getMaxCount()));
            List<Integer> uids = new ArrayList<>();
            for (int i = 0; i < want; i++) {
                uids.add(req.getCandidates().get(i).getUid());
            }
            return RequestDecision.ofCards(uids, List.of());
        }
        if (req.getType() == RequestType.CHOOSE_CARDS && !req.getCandidates().isEmpty()) {
            int n = Math.min(req.getCandidates().size(), Math.max(req.getMinCount(), Math.min(1, req.getMaxCount())));
            List<Integer> uids = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                uids.add(req.getCandidates().get(i).getUid());
            }
            return RequestDecision.ofCards(uids, List.of());
        }
        return new RequestDecision(List.of(), List.of(), "default_pass");
    }

    /** 在指定座位挂按 purpose 映射的脚本控制器（未命中走 defaultDecision）。 */
    static void script(GameEngine e, int seatId, Map<String, RequestDecision> byPurpose) {
        e.setController(seatId, (st, req) -> {
            String p = req.getContext().getOrDefault("purpose", "");
            RequestDecision hit = byPurpose.get(p);
            if (hit != null) {
                return hit;
            }
            return defaultDecision(req);
        });
    }

    static Card c(int uid, String name, Suit suit, int num) {
        int spell = switch (name) {
            case "杀" -> 1;
            case "闪" -> 2;
            case "桃" -> 3;
            case "顺手牵羊" -> 4;
            case "过河拆桥" -> 5;
            case "五谷丰登" -> 6;
            case "无中生有" -> 7;
            case "决斗" -> 8;
            case "南蛮入侵" -> 9;
            case "万箭齐发" -> 10;
            case "闪电" -> 11;
            case "桃园结义" -> 12;
            case "无懈可击" -> 13;
            case "借刀杀人" -> 14;
            case "乐不思蜀" -> 15;
            case "火攻" -> 83;
            case "铁索连环" -> 85;
            case "兵粮寸断" -> 84;
            case "酒" -> 82;
            default -> 1;
        };
        return new Card(uid, uid, spell, name, suit, num, 1, 0, false, null);
    }

    static Card eq(int uid, String name, Suit suit, int num, EquipSlot slot) {
        int typeId = switch (slot) {
            case WEAPON -> 3;
            case ARMOR -> 4;
            case HORSE_MINUS -> 5;
            case HORSE_PLUS -> 6;
            case TREASURE -> 7;
        };
        int spell = slot == EquipSlot.ARMOR ? 16 : (slot == EquipSlot.WEAPON ? 23 : 25);
        return new Card(uid, uid, spell, name, suit, num, typeId, 0, false, null);
    }

    static void putTop(GameEngine e, Card... cardsTopToBottom) {
        for (int i = cardsTopToBottom.length - 1; i >= 0; i--) {
            e.getState().getDrawPile().addTop(cardsTopToBottom[i]);
        }
    }

    static Player p(GameEngine e, int seatId) {
        return e.getState().getSeatById(seatId);
    }

    static Map<String, RequestDecision> map(Object... kv) {
        Map<String, RequestDecision> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], (RequestDecision) kv[i + 1]);
        }
        return m;
    }
}
