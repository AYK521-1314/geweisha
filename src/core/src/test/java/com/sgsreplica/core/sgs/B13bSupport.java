package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.ai.ShenHeroes;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;

import java.util.ArrayList;
import java.util.List;

/** B1-3b 单测公共辅助：控制器策略、卡牌构造与神武将查询。 */
final class B13bSupport {
    private B13bSupport() {
    }

    static Hero shenOnly(int cid) {
        for (Hero h : ShenHeroes.shenWu13()) {
            if (h.getGeneralId() == cid) {
                return h;
            }
        }
        throw new IllegalArgumentException("unknown shen cid " + cid);
    }

    static Hero heroWith(int cid, String name, int hp, Integer... skills) {
        return new Hero(cid, name, hp, List.of(skills), 1, 5, 0);
    }

    static Card card(int uid, int spell, String name, Suit suit, int num) {
        return new Card(uid, uid, spell, name, suit, num);
    }

    /** 确认类返回确认（带 options 时取指定或首项），选牌取首卡。 */
    static void yes(GameEngine e, int... seats) {
        for (int s : seats) {
            e.setController(s, (st, req) -> {
                String opts = req.getContext().get("options");
                if (opts != null && !opts.isEmpty()) {
                    return new RequestDecision(List.of(), List.of(), opts.split(",")[0]);
                }
                if (!req.getCandidates().isEmpty()) {
                    return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                }
                return new RequestDecision(List.of(), List.of(), "ok");
            });
        }
    }

    /** 多选项询问固定返回指定 action；其余 CONFIRM 确认。 */
    static void chooseOption(GameEngine e, String action, int... seats) {
        for (int s : seats) {
            e.setController(s, (st, req) -> {
                if (req.getContext().containsKey("options")) {
                    return new RequestDecision(List.of(), List.of(), action);
                }
                if (!req.getCandidates().isEmpty()) {
                    return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                }
                return new RequestDecision(List.of(), List.of(), "ok");
            });
        }
    }

    static List<Card> sampleCards(int baseUid, int count) {
        List<Card> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            out.add(card(baseUid + i, 1, "测试杀" + i, Suit.SPADE, (i % 13) + 1));
        }
        return out;
    }
}
