package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 经典神将通用只读标记查询与确定性控制器询问辅助（全部状态写 GameState.globalMarks / Player.marks 进 stateTrace）。
 *
 * <p>所有查询为纯标记读取，零广播零副作用，无标记时返回默认值，保证 42/58/74 旧池哈希不变。
 */
public final class ShenSkillSupport {
    /** 始终横置（3648 结营）标记前缀。 */
    public static final String ALWAYS_CHAINED = "alwC:";
    /** 已横置角色手牌上限 +2 的光环来源前缀（3648 结营）。 */
    public static final String CHAIN_HAND_AURA = "chAura:";
    /** 有时限废除的锚点标记前缀（SkillEngine 同步维护）。 */
    public static final String ABOLISH_TIMED = "abt:";
    /** 死亡单次判定已执行标记前缀（3646 武魂防重入）。 */
    public static final String DIRECT_DEATH_DONE = "djDone:";
    /** 无前（314）目标防具技能失效标记前缀（tm: 回合末自动清理）。 */
    public static final String ARMOR_VOID = "tm:wqf:";
    /** 龙怒（3647）当前回合阴阳模式前缀（tm: 回合末自动清理；1 阳 / 2 阴）。 */
    public static final String LONGNU_MODE = "tm:lnMode:";
    /** 狂风（308）火焰伤害 +1 标记前缀：kf:<来源座位>:<目标座位>。 */
    public static final String KUANG_FENG = "kf:";
    /** 大雾（309）非雷电伤害防止标记前缀：dw:<来源座位>:<目标座位>。 */
    public static final String DA_WU = "dw:";

    public static final String MARK_BAONU = "baoNu";
    public static final String MARK_REN = "ren";
    public static final String MARK_JUNLVE = "junLve";
    public static final String MARK_MENGYAN = "mengYan";
    public static final String MARK_YING = "ying";
    public static final String MARK_JUEJING_DYING = "jjDying";

    /** 极略（321）模拟技能 ID 映射（Lua JiLue.lua:101-130）。 */
    public static final int JI_LUE = 321;
    public static final int SIM_GUI_CAI = 719;
    public static final int SIM_FANG_ZHU = 106;
    public static final int SIM_JI_ZHI = 687;
    /** Lua JiLue.lua:110 极略参数 4 对应 SkillId.ZHIHENG=53（标准制衡，非 689 界制衡）。 */
    public static final int SIM_ZHI_HENG = 53;
    /** 极略制衡在引擎内的独立主动技绑定 ID（避免覆盖标准 53 工厂注册）。 */
    public static final int ZHI_HENG_ACTION = 689;
    public static final int SIM_WAN_SHA = 117;

    /** 已注册的可复用内部技能 ID（鬼才 48 / 放逐 106 / 集智 39 / 制衡 53 / 完杀 117）。 */
    public static final int INTERNAL_GUI_CAI = 48;
    public static final int INTERNAL_FANG_ZHU = 106;
    public static final int INTERNAL_JI_ZHI = 39;
    public static final int INTERNAL_ZHI_HENG = 53;
    public static final int INTERNAL_WAN_SHA = 117;

    private ShenSkillSupport() {
    }

    /** 标记某角色“始终横置”并确保其当前处于横置状态。 */
    public static void markAlwaysChained(GameState state, int seatId) {
        if (state == null || seatId <= 0) {
            return;
        }
        state.setGlobalMark(ALWAYS_CHAINED + seatId, 1);
        Player p = state.getSeatById(seatId);
        if (p != null && !p.isDead()) {
            p.setChained(true);
        }
    }

    public static boolean isAlwaysChained(GameState state, Player player) {
        return state != null && player != null && state.getGlobalMark(ALWAYS_CHAINED + player.getSeatId()) > 0;
    }

    /** 登记/移除结营手牌上限光环来源座位。 */
    public static void setChainHandAura(GameState state, int seatId, boolean enabled) {
        if (state == null || seatId <= 0) {
            return;
        }
        state.setGlobalMark(CHAIN_HAND_AURA + seatId, enabled ? 1 : 0);
    }

    /** 纯标记查询：存在存活的结营光环来源且本人已横置时手牌上限 +2（同名光环不叠加）。 */
    public static int chainedHandLimitBonus(GameState state, Player player) {
        if (state == null || player == null || !player.isChained() || state.getGlobalMarks().isEmpty()) {
            return 0;
        }
        for (Map.Entry<String, Integer> en : state.getGlobalMarks().entrySet()) {
            if (en.getKey().startsWith(CHAIN_HAND_AURA) && en.getValue() != null && en.getValue() > 0) {
                try {
                    int src = Integer.parseInt(en.getKey().substring(CHAIN_HAND_AURA.length()));
                    Player aura = state.getSeatById(src);
                    if (aura != null && !aura.isDead()) {
                        return 2;
                    }
                } catch (NumberFormatException ignored) {
                    // 非座位键忽略
                }
            }
        }
        return 0;
    }

    public static boolean isArmorSuppressed(GameState state, Player target) {
        return state != null && target != null && state.getGlobalMark(ARMOR_VOID + target.getSeatId()) > 0;
    }

    public static int getLongNuMode(GameState state, int seatId) {
        return state == null ? ConversionStateMachine.YANG
                : state.getGlobalMark(LONGNU_MODE + seatId);
    }

    public static void setLongNuMode(GameState state, int seatId, int mode) {
        if (state != null && seatId > 0) {
            state.setGlobalMark(LONGNU_MODE + seatId, mode);
        }
    }

    /** 极略参数（1..5）-> Lua 模拟技能 ID（719/106/687/689/117）；非法参数返回 -1。 */
    public static int jiLueSimSkillByParam(int param) {
        return switch (param) {
            case 1 -> SIM_GUI_CAI;
            case 2 -> SIM_FANG_ZHU;
            case 3 -> SIM_JI_ZHI;
            case 4 -> SIM_ZHI_HENG;
            case 5 -> SIM_WAN_SHA;
            default -> -1;
        };
    }

    /** Lua 模拟技能 ID -> 极略参数（1..5）；非法 ID 返回 -1。 */
    public static int jiLueParamOfSimSkill(int simSkillId) {
        return switch (simSkillId) {
            case SIM_GUI_CAI -> 1;
            case SIM_FANG_ZHU -> 2;
            case SIM_JI_ZHI -> 3;
            case SIM_ZHI_HENG -> 4;
            case SIM_WAN_SHA -> 5;
            default -> -1;
        };
    }

    /** 极略模拟技能 ID -> 本引擎已注册的真实内部技能 ID（界版映射到标准/界版实现类）。 */
    public static int jiLueInternalSkillId(int simSkillId) {
        return switch (simSkillId) {
            case SIM_GUI_CAI -> INTERNAL_GUI_CAI;
            case SIM_FANG_ZHU -> INTERNAL_FANG_ZHU;
            case SIM_JI_ZHI -> INTERNAL_JI_ZHI;
            case SIM_ZHI_HENG -> INTERNAL_ZHI_HENG;
            case SIM_WAN_SHA -> INTERNAL_WAN_SHA;
            default -> -1;
        };
    }

    /** 稳定锚点牌：有手牌取最小 uid，否则分配一张不进入任何区域的虚拟元数据牌。 */
    public static Card anchorCard(GameEngine engine, Player owner) {
        if (owner != null && !owner.getHand().isEmpty()) {
            return owner.getHand().get(0);
        }
        return engine.newVirtualCardMeta(0, "");
    }

    /**
     * 是/否确认询问：min=0/max=1，controller pass 返回 false；未知 purpose 的确定性 AI 默认选首牌即确认。
     */
    public static boolean confirm(GameEngine engine, int seatId, String purpose, Player target, Card anchor) {
        Player p = engine.getState().getSeatById(seatId);
        Card c = anchor != null ? anchor : anchorCard(engine, p);
        TreeMap<String, String> attrs = new TreeMap<>();
        attrs.put("purpose", purpose);
        attrs.put("generalSkill", "true");
        Request req = Request.of(RequestType.CONFIRM, seatId, seatId,
                target != null ? target.getSeatId() : seatId, List.of(c), 0, 1, attrs);
        RequestDecision d = engine.askController(seatId, req);
        return d != null && !d.isPass() && !d.getSelectedCardUids().isEmpty();
    }

    /**
     * 多选项询问：controller 返回 options 之一时采纳，否则确定性取首项，绝不卡死。
     */
    public static String option(GameEngine engine, int seatId, String purpose, List<String> options, Card anchor) {
        if (options == null || options.isEmpty()) {
            return "";
        }
        Player p = engine.getState().getSeatById(seatId);
        TreeMap<String, String> attrs = new TreeMap<>();
        attrs.put("purpose", purpose);
        attrs.put("options", String.join(",", options));
        Request req = Request.of(RequestType.CONFIRM, seatId, seatId, seatId,
                List.of(anchor != null ? anchor : anchorCard(engine, p)), 0, 1, attrs);
        RequestDecision d = engine.askRawDecision(seatId, req);
        String act = d == null ? "" : d.getAction();
        return options.contains(act) ? act : options.get(0);
    }

    /** 选座位：askRawDecision 不自动补位，非法或 pass 时按候选顺序确定性补齐到 minCount。 */
    public static List<Integer> chooseSeats(GameEngine engine, int seatId, String purpose,
                                            List<Player> candidates, int minCount, int maxCount) {
        List<Integer> legal = new ArrayList<>();
        if (candidates != null) {
            for (Player p : candidates) {
                if (p != null && !p.isDead() && !legal.contains(p.getSeatId())) {
                    legal.add(p.getSeatId());
                }
            }
        }
        int min = Math.max(0, Math.min(minCount, legal.size()));
        int max = Math.max(min, Math.min(maxCount == 0 ? legal.size() : maxCount, legal.size()));
        if (legal.isEmpty()) {
            return List.of();
        }
        TreeMap<String, String> attrs = new TreeMap<>();
        attrs.put("purpose", purpose);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < legal.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(legal.get(i));
        }
        attrs.put("candidateSeats", sb.toString());
        attrs.put("maxCnt", String.valueOf(max));
        Request req = Request.of(RequestType.CONFIRM, seatId, seatId, seatId,
                List.of(), 0, 0, attrs);
        RequestDecision raw = engine.getControllers().get(seatId) == null
                ? null : engine.getControllers().get(seatId).respond(engine.getState(), req);
        List<Integer> chosen = new ArrayList<>();
        if (raw != null && !"pass".equals(raw.getAction())) {
            for (Integer sid : raw.getTargetSeatIds()) {
                if (sid != null && legal.contains(sid) && !chosen.contains(sid) && chosen.size() < max) {
                    chosen.add(sid);
                }
            }
        }
        for (Integer sid : legal) {
            if (chosen.size() >= min) {
                break;
            }
            if (!chosen.contains(sid)) {
                chosen.add(sid);
            }
        }
        return chosen;
    }

    /** 从候选牌中选牌：askController 自动补满 minCount，保证确定性兜底。 */
    public static List<Card> chooseCards(GameEngine engine, int seatId, String purpose,
                                         List<Card> candidates, int minCount, int maxCount) {
        if (candidates == null || candidates.isEmpty()) {
            return List.of();
        }
        TreeMap<String, String> attrs = new TreeMap<>();
        attrs.put("purpose", purpose);
        Request req = Request.of(RequestType.CHOOSE_CARDS, seatId, seatId, seatId,
                candidates, Math.min(minCount, candidates.size()), Math.min(maxCount, candidates.size()), attrs);
        RequestDecision d = engine.askController(seatId, req);
        List<Card> out = new ArrayList<>();
        for (Integer uid : d.getSelectedCardUids()) {
            if (uid == null || out.size() >= maxCount) {
                continue;
            }
            for (Card c : candidates) {
                if (c.getUid() == uid && out.stream().noneMatch(x -> x.getUid() == uid)) {
                    out.add(c);
                    break;
                }
            }
        }
        return out;
    }

    /** 向 CARD_CONVERT 上下文追加一条转化规则；多材料规则同步登记引擎能力标记。 */
    public static void addConversionRule(SkillContext ctx, ConversionRule rule) {
        if (ctx == null || rule == null) {
            return;
        }
        if (rule.getMaxMaterialCount() > rule.getMaterialCount()) {
            ctx.getEngine().markMultiMaterialConversionRule(rule.getTargetSpellId());
        }
        Object raw = ctx.get("conversionRules");
        List<ConversionRule> list = new ArrayList<>();
        if (raw instanceof List<?> r) {
            for (Object o : r) {
                if (o instanceof ConversionRule cr) {
                    list.add(cr);
                }
            }
        }
        list.add(rule);
        ctx.put("conversionRules", list);
    }

    /** 发布仅携带计数/原因的技能结算事件（用于无实体牌的技能状态进事件轨迹）。 */
    public static void publishSkillEffect(GameEngine engine, int seatId, String reason, int amount,
                                          Map<String, String> extra) {
        TreeMap<String, String> attrs = new TreeMap<>();
        attrs.put("reason", reason);
        if (extra != null) {
            attrs.putAll(extra);
        }
        engine.getEventBus().publish(new GameEvent(EventType.CARD_REVEAL, seatId, seatId, null, amount, attrs));
    }
}
