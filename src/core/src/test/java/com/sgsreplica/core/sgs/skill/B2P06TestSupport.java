package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.ai.B2Pack6Heroes;
import com.sgsreplica.core.sgs.ai.StandardDeck;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.sgsreplica.core.sgs.skill.B2P05TestSupport.c;
import static com.sgsreplica.core.sgs.skill.B2P05TestSupport.eq;
import static com.sgsreplica.core.sgs.skill.B2P05TestSupport.map;

/** B2 第 6 包单测公共夹具（非测试类）：5 人干净场景、按 purpose 脚本应答、纯规则操作。 */
final class B2P06TestSupport {
    private B2P06TestSupport() {
    }

    static Hero hero(int cid) {
        for (Hero h : B2Pack6Heroes.pack6All()) {
            if (h.getGeneralId() == cid) {
                return h;
            }
        }
        throw new IllegalArgumentException("未找到 P06 武将 " + cid);
    }

    static GameEngine scene(int cid, long seed) {
        List<Hero> heroes = new ArrayList<>();
        heroes.add(hero(cid));
        for (int i = 0; i < 4; i++) {
            heroes.add(new Hero(8100 + i, "陪练" + i, 4, List.of(), 1, (i % 4) + 1));
        }
        GameEngine e = new GameEngine(GameConfig.standard5(seed));
        e.initGame(heroes, StandardDeck.buildWithJunZheng());
        for (Player p : e.getState().getSeats()) {
            p.getHand().clear();
            p.setHp(p.getMaxHp());
            e.setController(p.getSeatId(), (st, req) -> defaultDecision(req));
        }
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setPhase(Phase.PLAY);
        e.getState().getSeats().get(0).setIdentity(Identity.LORD);
        e.getSkillEngine().syncGeneralSkills(e.getState());
        for (String k : new ArrayList<>(e.getState().getGlobalMarks().keySet())) {
            if (k.startsWith("tm:") || k.startsWith("as:") || k.startsWith("es:")) {
                e.getState().removeGlobalMark(k);
            }
        }
        return e;
    }

    static Player me(GameEngine e) {
        return e.getState().getSeats().get(0);
    }

    static Player at(GameEngine e, int idx) {
        return e.getState().getSeats().get(idx);
    }

    static int mark(GameEngine e, String key) {
        return e.getState().getGlobalMark(key);
    }

    static RequestDecision act(String action) {
        return new RequestDecision(List.of(), List.of(), action);
    }

    static RequestDecision seats(List<Integer> targetSeats) {
        return new RequestDecision(List.of(), targetSeats, "choose_seats");
    }

    static RequestDecision uids(Integer... uids) {
        return RequestDecision.ofCards(List.of(uids), List.of());
    }

    static RequestDecision defaultDecision(com.sgsreplica.core.sgs.resolution.Request req) {
        String p = req.getContext().getOrDefault("purpose", "");
        if (p.startsWith("sn_opt:")) {
            String optsStr = req.getContext().getOrDefault("options", "");
            return new RequestDecision(List.of(), List.of(), optsStr.split(",")[0]);
        }
        if (req.getType() == RequestType.CONFIRM && !req.getCandidates().isEmpty()) {
            return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
        }
        if ((req.getType() == RequestType.SHA || req.getType() == RequestType.SHAN)
                && !req.getCandidates().isEmpty()) {
            int want = Math.min(req.getCandidates().size(), Math.max(1, req.getMinCount()));
            List<Integer> uids = new ArrayList<>();
            for (int i = 0; i < want; i++) {
                uids.add(req.getCandidates().get(i).getUid());
            }
            return RequestDecision.ofCards(uids, List.of());
        }
        if (req.getType() == RequestType.CHOOSE_CARDS && !req.getCandidates().isEmpty()) {
            int min = req.getMinCount();
            int n = Math.min(req.getCandidates().size(), Math.max(min, Math.min(1, req.getMaxCount())));
            List<Integer> uids = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                uids.add(req.getCandidates().get(i).getUid());
            }
            return RequestDecision.ofCards(uids, List.of());
        }
        return new RequestDecision(List.of(), List.of(), "pass");
    }

    static void script(GameEngine e, int seatId, Map<String, RequestDecision> byPurpose) {
        e.setController(seatId, (st, req) -> {
            String p = req.getContext().getOrDefault("purpose", "");
            RequestDecision hit = byPurpose.get(p);
            return hit != null ? hit : defaultDecision(req);
        });
    }

    static void wear(GameEngine e, Player p, Card card) {
        EquipSlot slot = card.equipSlotOrNull();
        if (slot != null) {
            p.equip(new Equipment(card, slot, slot == EquipSlot.WEAPON ? 3 : 0, 0, 0));
            e.getSkillEngine().syncEquipmentSkills();
        }
    }

    static void putTop(GameEngine e, Card... cardsTopToBottom) {
        for (int i = cardsTopToBottom.length - 1; i >= 0; i--) {
            e.getState().getDrawPile().addTop(cardsTopToBottom[i]);
        }
    }

    static SkillContext emit(GameEngine e, TriggerTiming timing, Player actor, Player target,
                             Card card, Phase phase) {
        SkillContext ctx = new SkillContext(e, timing).setActor(actor).setTarget(target)
                .setCard(card).setPhase(phase).setTargetSeatIds(target != null
                        ? new ArrayList<>(List.of(target.getSeatId())) : new ArrayList<>());
        e.getSkillEngine().emit(timing, ctx);
        return ctx;
    }

    static Map<String, RequestDecision> map(Object... kv) {
        Map<String, RequestDecision> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], (RequestDecision) kv[i + 1]);
        }
        return m;
    }
}
