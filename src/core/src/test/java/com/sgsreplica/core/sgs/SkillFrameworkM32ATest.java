package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.ai.AiPlayerController;
import com.sgsreplica.core.sgs.ai.SelfPlayRunner;
import com.sgsreplica.core.sgs.ai.StandardDeck;
import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.rule.DistanceRules;
import com.sgsreplica.core.sgs.rule.TrickRules;
import com.sgsreplica.core.sgs.skill.AbstractSkill;
import com.sgsreplica.core.sgs.skill.ArmorSkillProvider;
import com.sgsreplica.core.sgs.skill.DamageContext;
import com.sgsreplica.core.sgs.skill.Skill;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.SkillOrigin;
import com.sgsreplica.core.sgs.skill.SkillState;
import com.sgsreplica.core.sgs.skill.SkillTag;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** M3-2A 通用技能框架：触发时机调度、顺序可复现、补充 A 预留与补充 B 防具前置/数值累加测试。 */
class SkillFrameworkM32ATest {

    private static Skill stub(String id, int skillId, int microPhase, Set<SkillTag> tags,
                              TriggerTiming timing, Consumer<SkillContext> body) {
        return new AbstractSkill(id, id, skillId, tags, microPhase, timing) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return true;
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                body.accept(ctx);
            }
        };
    }

    private static void passAll(GameEngine e) {
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
    }

    private static Player other(Player self, int offset, GameEngine e) {
        List<Player> seats = e.getState().getSeats();
        int idx = seats.indexOf(self);
        return seats.get((idx + offset) % seats.size());
    }

    @Test
    void allRequiredTriggerTimingsAndSkillTagsExist() {
        List<String> required = List.of(
                "TURN_START", "TURN_END", "PHASE_START", "PHASE_END", "CARD_USE_DECLARED",
                "CARD_TARGET_SELECTED", "TARGET_RESPONSE", "CARD_DODGED", "DAMAGE_BEFORE", "DAMAGE_AFTER",
                "CARD_INEFFECTIVE", "DRAW_BUFFER", "CARD_LIMIT", "JUDGE_BEFORE", "JUDGE_AFTER", "EQUIP_LOSE", "DYING",
                "DISTANCE_CALC", "ATTACK_RANGE_CALC", "TARGET_PROHIBIT", "TARGET_MODIFY", "CARD_LOST", "CARD_GAINED",
                "HP_LOSE", "RECOVER", "RESPONSE_LIMIT", "CARD_CONVERT", "PHASE_DRAW_START", "PHASE_DISCARD_SKIP",
                "ACTIVE_SKILL", "LORD_SKILL", "LORD_SKILL_REQUEST");
        for (String name : required) {
            assertNotNullEnum(name);
        }
        assertEquals(6, SkillTag.values().length);
        assertEquals(0, SkillOrigin.LORD_IDENTITY.getPriorityClass());
        assertEquals(1, SkillOrigin.EQUIPMENT.getPriorityClass());
        assertEquals(2, SkillOrigin.GENERAL.getPriorityClass());
    }

    private static void assertNotNullEnum(String name) {
        assertTrue(TriggerTiming.valueOf(name) != null, name + " 必须在触发时机枚举中");
    }

    @Test
    void sameTimingOrderIsDeterministicByMicroPhaseOriginSlotRingSeatSkill() {
        GameEngine e = M31Support.cleanStackGame(22001L, Phase.PLAY);
        Player current = e.getState().getCurrentPlayer();
        List<String> run1 = new ArrayList<>();
        List<String> run2 = new ArrayList<>();

        // 给对应角色穿上真实 uid 的装备，使手动注册的 EQUIPMENT 绑定在 autoSync 后仍保留
        Player eqWeaponOwner = other(current, 2, e);
        Player eqArmorOwner = other(current, 3, e);
        Card wEquip = new Card(12345, 12345, 25, "青釭剑", Suit.SPADE, 5, 3, 0, false, null);
        eqWeaponOwner.equip(TrickRules.toEquipment(wEquip));
        eqArmorOwner.equip(TrickRules.toEquipment(new Card(12346, 12346, 16, "八卦阵", Suit.SPADE, 5, 4, 0, false, null)));
        for (int round = 0; round < 2; round++) {
            List<String> sink = round == 0 ? run1 : run2;
            e.getSkillEngine().getRegistry().clear();
            // microPhase 20 排最后
            e.getSkillEngine().registerSkill(other(current, 1, e).getSeatId(),
                    stub("z-late", 500, 20, Set.of(SkillTag.TRIGGERED), TriggerTiming.CARD_LIMIT,
                            ctx -> sink.add("mp20")));
            // 同 microPhase 10：origin 装备(1) 优先于武将(2)
            e.getSkillEngine().registerSkill(eqArmorOwner.getSeatId(),
                    stub("gen-first-seat", 200, 10, Set.of(SkillTag.TRIGGERED), TriggerTiming.CARD_LIMIT,
                            ctx -> sink.add("gen")), SkillOrigin.GENERAL);
            e.getSkillEngine().getRegistry().register(eqWeaponOwner.getSeatId(),
                    stub("eq-weapon", 300, 10, Set.of(SkillTag.LOCKED), TriggerTiming.CARD_LIMIT,
                            ctx -> sink.add("eqWeapon")),
                    SkillOrigin.EQUIPMENT, EquipSlot.WEAPON, 12345);
            e.getSkillEngine().getRegistry().register(eqArmorOwner.getSeatId(),
                    stub("eq-armor", 400, 10, Set.of(SkillTag.LOCKED), TriggerTiming.CARD_LIMIT,
                            ctx -> sink.add("eqArmor")),
                    SkillOrigin.EQUIPMENT, EquipSlot.ARMOR, 12346);
            // 同 origin GENERAL：座位环偏移近者先（current+1 先于 current+3）
            e.getSkillEngine().registerSkill(other(current, 1, e).getSeatId(),
                    stub("gen-near", 100, 10, Set.of(SkillTag.TRIGGERED), TriggerTiming.CARD_LIMIT,
                            ctx -> sink.add("genNear")), SkillOrigin.GENERAL);
            e.getSkillEngine().emit(TriggerTiming.CARD_LIMIT,
                    new SkillContext(e, TriggerTiming.CARD_LIMIT).setActor(current));
        }
        assertEquals(List.of("mp20"), List.of(run1.get(run1.size() - 1)),
                "列表末尾应是后注册的 mp20（完整顺序见下）");
        assertEquals(run1, run2, "两次调度顺序完全一致可复现");
        assertEquals(List.of("eqWeapon", "eqArmor", "genNear", "gen", "mp20"), run2,
                "microPhase -> origin -> slot(WEAPON<ARMOR) -> 座位环偏移");
    }

    @Test
    void luoYiStubPlusGuDingPlusTengJiaAdditiveDamageAndBaiYinClamp() {
        GameEngine e = M31Support.cleanStackGame(22002L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        Player victim = other(actor, 1, e);
        victim.getHand().clear(); // 古锭刀无手牌 +1 条件
        Card guDing = Card.of(86001, "古锭刀", Suit.SPADE, 1);
        putOnPlayer(e, actor, guDing);
        Card tengJia = Card.of(88001, "藤甲", Suit.CLUB, 2);
        putOnPlayer(e, victim, tengJia);
        // 裸衣替身技能：DAMAGE_BEFORE 与古锭同微阶段，靠 addAmount 累加而非覆盖
        e.getSkillEngine().registerSkill(actor.getSeatId(),
                stub("luoyi-stub", 50, 20, Set.of(SkillTag.TRIGGERED), TriggerTiming.DAMAGE_BEFORE,
                        ctx -> {
                            if (ctx.getDamage() != null) {
                                ctx.getDamage().addAmount(1);
                            }
                        }));
        victim.setHp(victim.getMaxHp());
        int before = victim.getHp();
        e.dealDamage(new DamageContext(victim, actor, 1, "fire", Card.of(1, "火杀", Suit.HEART, 4)));
        assertEquals(before - 4, victim.getHp(), "裸衣(+1)+古锭(+1)+藤甲(+1)+基础(1)=4 累加不被覆盖");

        // 边界：白银狮子在后续微阶段 40 把累加后的高伤害夹紧到 1
        Player victim2 = other(actor, 2, e);
        victim2.getHand().clear();
        victim2.setHp(4);
        putOnPlayer(e, victim2, Card.of(89001, "白银狮子", Suit.HEART, 5));
        // 古锭刀在 actor 武器槽仍在：对空手的 victim2 也加 1，但白银夹紧到 1
        e.dealDamage(new DamageContext(victim2, actor, 1, "normal", Card.of(2, "杀", Suit.SPADE, 3)));
        assertEquals(3, victim2.getHp(), "微阶段 40 白银夹紧在所有累加之后生效");
    }

    private static void putOnPlayer(GameEngine e, Player p, Card card) {
        p.equip(TrickRules.toEquipment(card));
        e.getSkillEngine().syncEquipmentSkills();
    }

    @Test
    void qingGangIgnoreArmorCheckedBeforeArmorSkillInSameTimingAndProvider() {
        GameEngine e = M31Support.cleanStackGame(22003L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        Player target = other(actor, 1, e);
        putOnPlayer(e, target, new Card(99901, 99901, 0, "测试防具", Suit.SPADE, 5, 4, 0, false, null));
        AtomicInteger armorCalls = new AtomicInteger();
        e.getSkillEngine().getRegistry().register(target.getSeatId(),
                stub("slow-armor", 777, 50, Set.of(SkillTag.LOCKED), TriggerTiming.CARD_TARGET_SELECTED,
                        ctx -> armorCalls.incrementAndGet()),
                SkillOrigin.EQUIPMENT, EquipSlot.ARMOR, 99901);

        // 对照组：未装青釭时目标防具技能正常触发（证明测试夹具有效非空转）
        Card sha0 = TestSupport.addCard(actor, 25000, "杀", Suit.SPADE, 2);
        e.playCard(sha0.getUid(), List.of(target.getSeatId()));
        assertEquals(1, armorCalls.get(), "无青釭时同槽防具技能正常执行");

        putOnPlayer(e, actor, Card.of(25001, "青釭剑", Suit.SPADE, 5));
        actor.getTurnFlags().onTurnStart();
        Card sha = TestSupport.addCard(actor, 25002, "杀", Suit.SPADE, 3);
        e.playCard(sha.getUid(), List.of(target.getSeatId()));
        assertEquals(1, armorCalls.get(), "补充B：青釭 microPhase=10 先置 ignoreArmor，后序防具技能不再执行");

        // ArmorSkillProvider（八阵等虚拟防具预留）：同样被 ignoreArmor 跳过，且可正常摘除
        ArmorSkillProvider provider = p -> new AbstractSkill("vbz:" + p.getSeatId(), "虚拟防具", 778,
                Set.of(SkillTag.TRIGGERED), 5, TriggerTiming.CARD_USE_DECLARED) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == p.getSeatId();
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                armorCalls.addAndGet(10);
            }
        };
        e.getSkillEngine().addArmorSkillProvider(provider);
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_USE_DECLARED).setActor(actor).setTarget(target);
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, ctx);
        assertEquals(11, armorCalls.get(), "无 ignoreArmor 时虚拟防具 provider 生效一次");
        int afterVirtual = armorCalls.get();
        SkillContext ignoredCtx = new SkillContext(e, TriggerTiming.CARD_USE_DECLARED)
                .setActor(actor).setTarget(target).setFlag("ignoreArmor", true);
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, ignoredCtx);
        assertEquals(afterVirtual, armorCalls.get(), "ignoreArmor 跳过虚拟防具绑定");
        e.getSkillEngine().removeArmorSkillProvider(provider);
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, ctx);
        assertEquals(afterVirtual, armorCalls.get(), "移除 provider 后不再提供虚拟防具技能");
    }


    @Test
    void distanceCalcAndAttackRangeCalcReservedHooksWorkWithFloor() {
        GameEngine e = M31Support.cleanStackGame(22004L, Phase.PLAY);
        Player self = e.getState().getCurrentPlayer();
        Player far = other(self, 2, e);
        int baseDis = DistanceRules.seatDistance(e.getState(), self, far, true, false, 0, 0).dis();
        // 马术式 -1 距离修正（仅自己到别人方向生效由具体技能 purpose/actor 自行判断）
        Skill mashi = new AbstractSkill("mashi-test", "马术替身", 70, Set.of(SkillTag.LOCKED), 20,
                TriggerTiming.DISTANCE_CALC) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == self.getSeatId();
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                ctx.addNumeric("distance", -1);
            }
        };
        e.getSkillEngine().registerSkill(self.getSeatId(), mashi);
        int after = DistanceRules.seatDistance(e.getState(), self, far, true, false, 0, 0).dis();
        assertEquals(baseDis - 1, after, "DISTANCE_CALC 调整基础距离");


        // 修正值往极负推也不小于 1（对他人）
        e.getSkillEngine().registerSkill(self.getSeatId(),
                stub("mashi-extreme", 71, 21, Set.of(SkillTag.LOCKED), TriggerTiming.DISTANCE_CALC,
                        ctx -> ctx.addNumeric("distance", -99)));
        assertEquals(1, DistanceRules.seatDistance(e.getState(), self, far, true, false, 0, 0).dis(),
                "DISTANCE_CALC 距离下限夹紧为 1");

        // 奇才 ATTACK_RANGE_CALC：基础范围 1 + 2 = 3，可打到 3 距离目标
        e.getSkillEngine().registerSkill(self.getSeatId(),
                stub("qicai-test", 40, 20, Set.of(SkillTag.LOCKED), TriggerTiming.ATTACK_RANGE_CALC,
                        ctx -> ctx.addNumeric("attackRange", 2)));
        assertEquals(3, e.getSkillEngine().adjustAttackRange(self, 1));
    }

    @Test
    void targetProhibitAndGeneralTargetModifyHooksAffectPlayCard() {
        GameEngine e = M31Support.cleanStackGame(22005L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        Player kongcheng = other(actor, 1, e);
        Player normalTarget = other(actor, 4, e);
        e.getSkillEngine().registerSkill(kongcheng.getSeatId(),
                new AbstractSkill("kongcheng-stub", "空城替身", 36, Set.of(SkillTag.LOCKED), 20,
                        TriggerTiming.TARGET_PROHIBIT) {
                    @Override
                    public boolean canTrigger(SkillContext ctx) {
                        return ctx.getTarget() != null
                                && ctx.getTarget().getSeatId() == kongcheng.getSeatId();
                    }

                    @Override
                    public void onTrigger(SkillContext ctx) {
                        ctx.setFlag("prohibited", true);
                    }
                });
        Card sha1 = TestSupport.addCard(actor, 30101, "杀", Suit.SPADE, 1);
        TestSupport.addCard(actor, 30102, "杀", Suit.SPADE, 2);
        assertThrows(IllegalStateException.class,
                () -> e.playCard(sha1.getUid(), List.of(kongcheng.getSeatId())));
        assertTrue(actor.getHand().contains(sha1), "TARGET_PROHIBIT 拒绝时零副作用");
        assertEquals(0, actor.getTurnFlags().getShaUsed());
        e.playCard(sha1.getUid(), List.of(normalTarget.getSeatId()));

        // 通用 TARGET_MODIFY 额外目标（非方天专属）：把 sha 目标上限改为 2
        GameEngine e2 = M31Support.cleanStackGame(22006L, Phase.PLAY);
        passAll(e2);
        Player a2 = e2.getState().getCurrentPlayer();
        Player t1 = other(a2, 1, e2);
        Player t2 = other(a2, 2, e2);
        t1.setHp(4);
        t2.setHp(4);
        putOnPlayer(e2, a2, Card.of(30100, "青龙偃月刀", Suit.SPADE, 5)); // 范围 3 保证两目标均在射程
        e2.getSkillEngine().registerSkill(a2.getSeatId(),
                new AbstractSkill("multi-stub", "额外目标替身", 888, Set.of(SkillTag.TRIGGERED), 20,
                        TriggerTiming.TARGET_MODIFY) {
                    @Override
                    public boolean canTrigger(SkillContext ctx) {
                        return "sha_target_limit".equals(ctx.getPurpose());
                    }

                    @Override
                    public void onTrigger(SkillContext ctx) {
                        ctx.setNumeric("maxTargets", 2);
                    }
                });
        int h1Before = t1.getHp();
        int h2Before = t2.getHp();
        Card multiSha = TestSupport.addCard(a2, 30103, "杀", Suit.HEART, 3);
        e2.playCard(multiSha.getUid(), List.of(t1.getSeatId(), t2.getSeatId()));
        assertEquals(h1Before - 1, t1.getHp());
        assertEquals(h2Before - 1, t2.getHp());
    }

    @Test
    void responseLimitSupportsTwoShanRequirementForWushuang() {
        GameEngine e = M31Support.cleanStackGame(22007L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        Player targetOne = other(actor, 1, e);
        Player targetTwo = other(actor, 2, e);
        putOnPlayer(e, actor, Card.of(66000, "麒麟弓", Suit.SPADE, 1));
        e.getSkillEngine().registerSkill(actor.getSeatId(),
                new AbstractSkill("wushuang-stub", "无双替身", 66, Set.of(SkillTag.LOCKED), 20,
                        TriggerTiming.RESPONSE_LIMIT) {
                    @Override
                    public boolean canTrigger(SkillContext ctx) {
                        return ctx.getActor() != null && ctx.getActor().getSeatId() == actor.getSeatId();
                    }

                    @Override
                    public void onTrigger(SkillContext ctx) {
                        ctx.setNumeric("responseCount", 2);
                    }
                });
        Card onlyShan = TestSupport.addCard(targetOne, 66001, "闪", Suit.HEART, 1);
        TestSupport.addCard(targetTwo, 66002, "闪", Suit.HEART, 2);
        Card shan2b = TestSupport.addCard(targetTwo, 66003, "闪", Suit.DIAMOND, 3);
        e.setController(targetOne.getSeatId(), (st, req) -> req.getType() == RequestType.SHAN
                ? RequestDecision.ofCard(onlyShan.getUid()) : RequestDecision.pass());
        e.setController(targetTwo.getSeatId(), (st, req) -> req.getType() == RequestType.SHAN
                ? RequestDecision.ofCards(List.of(66002, shan2b.getUid()), List.of()) : RequestDecision.pass());

        Card sha1 = TestSupport.addCard(actor, 66004, "杀", Suit.SPADE, 4);
        e.setController(actor.getSeatId(), (st, req) -> RequestDecision.pass());
        // 连杀两人（不装连弩但分两次测，这里直接把 shaUsed 复位测响应逻辑）
        int hpOneBefore = targetOne.getHp();
        e.playCard(sha1.getUid(), List.of(targetOne.getSeatId()));
        assertEquals(hpOneBefore - 1, targetOne.getHp(), "无双需 2 张闪：只出 1 张仍受伤");

        actor.getTurnFlags().setShaUsed(0); // 本测试聚焦无双响应数而非杀次数上限
        Card sha2 = TestSupport.addCard(actor, 66005, "杀", Suit.SPADE, 5);
        int hpTwo = targetTwo.getHp();
        e.playCard(sha2.getUid(), List.of(targetTwo.getSeatId()));
        assertEquals(hpTwo, targetTwo.getHp(), "无双需 2 张闪：出齐 2 张成功闪避");
        assertEquals(0, targetTwo.getHand().size(), "两张闪均打出消耗");
    }

    @Test
    void cardLostCardGainedHpLoseRecoverAndTurnScopedStateWork() {
        GameEngine e = M31Support.cleanStackGame(22008L, Phase.PLAY);
        passAll(e);
        Player p = e.getState().getCurrentPlayer();
        Map<String, AtomicInteger> counts = new HashMap<>();
        for (String k : List.of("CARD_LOST", "CARD_GAINED", "HP_LOSE", "RECOVER")) {
            counts.put(k, new AtomicInteger());
        }
        e.getSkillEngine().registerSkill(p.getSeatId(), stub("cl", 901, 20, Set.of(SkillTag.TRIGGERED),
                TriggerTiming.CARD_LOST, ctx -> {
                    counts.get("CARD_LOST").incrementAndGet();
                    ctx.getSkillState().addCounter("turn:lost", 1);
                }));
        e.getSkillEngine().registerSkill(p.getSeatId(), stub("cg", 902, 20, Set.of(SkillTag.TRIGGERED),
                TriggerTiming.CARD_GAINED, ctx -> counts.get("CARD_GAINED")
                        .addAndGet(ctx.getCards().isEmpty() ? 1 : ctx.getCards().size())));
        e.getSkillEngine().registerSkill(p.getSeatId(), stub("hl", 903, 20, Set.of(SkillTag.TRIGGERED),
                TriggerTiming.HP_LOSE, ctx -> counts.get("HP_LOSE").incrementAndGet()));
        e.getSkillEngine().registerSkill(p.getSeatId(), stub("rc", 904, 20, Set.of(SkillTag.TRIGGERED),
                TriggerTiming.RECOVER, ctx -> counts.get("RECOVER").incrementAndGet()));

        p.getHand().clear();
        Card c1 = TestSupport.addCard(p, 90101, "闪电", Suit.SPADE, 1);
        assertTrue(e.discardPlayerCard(p, c1, "test_discard"), "弃手牌成功");
        assertEquals(1, counts.get("CARD_LOST").get());
        e.drawCards(p, 2);
        assertEquals(2, counts.get("CARD_GAINED").get(), "摸 2 张触发 CARD_GAINED");
        p.setHp(p.getMaxHp());
        int hp0 = p.getHp();
        e.dealDamage(p, p, 1);
        assertEquals(hp0 - 1, p.getHp());
        assertEquals(1, counts.get("HP_LOSE").get());
        e.healPlayer(p, 1);
        assertEquals(hp0, p.getHp());
        assertEquals(1, counts.get("RECOVER").get());

        int turnLost = e.getSkillEngine().getRegistry().getBindingsSnapshot().stream()
                .filter(b -> "cl".equals(b.getSkill().id())).findFirst().orElseThrow()
                .getState().getCounter("turn:lost", 0);
        assertEquals(1, turnLost);
        e.getSkillEngine().onTurnStarted(p);
        int afterTurn = e.getSkillEngine().getRegistry().getBindingsSnapshot().stream()
                .filter(b -> "cl".equals(b.getSkill().id())).findFirst().orElseThrow()
                .getState().getCounter("turn:lost", -1);
        assertEquals(-1, afterTurn, "onTurnStarted 已清理 turn: 前缀计数器");
    }

    @Test
    void phaseDrawStartSkipDrawAndDrawBufferAndKejiDiscardSkip() {
        GameEngine e = new GameEngine(GameConfig.standard5(22009L));
        e.initGame(TestSupport.heroes(5, 4), TestSupport.mixedDeck(200));
        passAll(e);
        for (Player p : e.getState().getSeats()) {
            p.getHand().clear();
        }
        Player current = e.getState().getCurrentPlayer();
        e.getSkillEngine().registerSkill(current.getSeatId(),
                stub("tuxi-skip", 44, 20, Set.of(SkillTag.TRIGGERED), TriggerTiming.PHASE_DRAW_START,
                        ctx -> ctx.setFlag("skipDraw", true)));
        TestSupport.advanceToPhase(e, Phase.PLAY);
        // 快进到下一轮 DRAW：先一路 step 到下一玩家 DRAW（PLAY 主体无自动摸牌）
        for (int i = 0; i < 12 && e.getState().getPhase() != Phase.DRAW; i++) {
            if (e.getState().getPhase() == Phase.DISCARD && e.getState().getCurrentPlayer().getHand().size()
                    > e.getState().getCurrentPlayer().getHp()) {
                e.discard(List.of(e.getState().getCurrentPlayer().getHand().get(0).getUid()));
            }
            e.step();
        }
        assertEquals(Phase.DRAW, e.getState().getPhase());
        int seatBefore = e.getState().getCurrentPlayer().getSeatId();
        int handBefore = e.getState().getCurrentPlayer().getHand().size();
        e.step(); // 执行 DRAW 主体（被 skipDraw 跳过）并推进到 PLAY
        assertEquals(handBefore, e.getState().getSeatById(seatBefore).getHand().size(),
                "PHASE_DRAW_START skipDraw 跳过摸牌主体");

        // DRAW_BUFFER 英姿 +1 摸牌数
        GameEngine e2 = new GameEngine(GameConfig.standard5(22010L));
        e2.initGame(TestSupport.heroes(5, 4), TestSupport.mixedDeck(200));
        passAll(e2);
        e2.getSkillEngine().registerSkill(e2.getState().getCurrentPlayer().getSeatId(),
                stub("yingzi-buffer", 55, 20, Set.of(SkillTag.LOCKED), TriggerTiming.DRAW_BUFFER,
                        ctx -> ctx.addNumeric("count", 1)));
        int countBefore = e2.getState().getCurrentPlayer().getHand().size();
        e2.drawCards(e2.getState().getCurrentPlayer(), 2);
        assertEquals(countBefore + 3, e2.getState().getCurrentPlayer().getHand().size(),
                "DRAW_BUFFER 可累加摸牌数");

        // 克己 PHASE_DISCARD_SKIP：手牌超体力仍跳过弃牌阶段直进 END
        GameEngine e3 = M31Support.cleanStackGame(22011L, Phase.PLAY);
        passAll(e3);
        Player keji = e3.getState().getCurrentPlayer();
        for (int i = 0; i < keji.getHp() + 3; i++) {
            TestSupport.addCard(keji, 88000 + i, "杀", Suit.SPADE, 1);
        }
        e3.getSkillEngine().registerSkill(keji.getSeatId(),
                new AbstractSkill("keji-skip", "克己替身", 63, Set.of(SkillTag.TRIGGERED), 20,
                        TriggerTiming.PHASE_DISCARD_SKIP) {
                    @Override
                    public boolean canTrigger(SkillContext ctx) {
                        return ctx.getPhase() == Phase.DISCARD && ctx.getActor().getSeatId() == keji.getSeatId();
                    }

                    @Override
                    public void onTrigger(SkillContext ctx) {
                        ctx.setFlag("skipPhase", true);
                    }
                });
        Phase next = e3.step();
        assertEquals(Phase.END, next, "克己跳过弃牌阶段后直接进入 END，不抛超手牌上限异常");
    }

    @Test
    void cardConvertActiveSkillLordSkillAndLordOnlyTagWork() {
        GameEngine e = M31Support.cleanStackGame(22012L, Phase.PLAY);
        passAll(e);
        Player owner = e.getState().getCurrentPlayer();
        putOnPlayer(e, owner, Card.of(27001, "丈八蛇矛", Suit.SPADE, 5));
        TestSupport.addCard(owner, 27002, "闪", Suit.HEART, 2);
        TestSupport.addCard(owner, 27003, "桃", Suit.HEART, 3);
        List<Card> conversions = e.queryConversions(owner, Card.SPELL_SHA);
        assertEquals(1, conversions.size(), "两张手牌只生成 1 种组合转化杀");
        assertEquals(2, conversions.get(0).getMaterialUids().size());

        // ACTIVE_SKILL 入口：武将主动技替身按 purpose 响应
        e.getSkillEngine().registerSkill(owner.getSeatId(),
                new AbstractSkill("rende-active", "仁德入口替身", 31, Set.of(SkillTag.ACTIVE), 20,
                        TriggerTiming.ACTIVE_SKILL) {
                    @Override
                    public boolean canTrigger(SkillContext ctx) {
                        return "rende".equals(ctx.getPurpose());
                    }

                    @Override
                    public void onTrigger(SkillContext ctx) {
                        ctx.setFlag("handled", true);
                    }
                });
        assertTrue(e.triggerActiveSkill(owner.getSeatId(), "rende", List.of()), "ACTIVE_SKILL 命中 handled");
        assertFalse(e.triggerActiveSkill(owner.getSeatId(), "other_skill", List.of()),
                "非本技能 purpose 不误置 handled");

        // LORD_SKILL / LORD_SKILL_REQUEST + LORD_ONLY：仅主公身份生效
        owner.setIdentity(Identity.LORD);
        List<String> lordTimings = new ArrayList<>();
        Skill lordSkill = new AbstractSkill("jijiang-lord", "激将预留替身", 32,
                Set.of(SkillTag.LORD_ONLY, SkillTag.TRIGGERED), 20,
                TriggerTiming.LORD_SKILL, TriggerTiming.LORD_SKILL_REQUEST) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return "jijiang".equals(ctx.getPurpose());
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                lordTimings.add(ctx.getTiming().name());
                ctx.setFlag("handled", true);
            }
        };
        e.getSkillEngine().registerSkill(owner.getSeatId(), lordSkill);
        assertTrue(e.requestLordSkill(owner.getSeatId(), "jijiang", List.of()));
        assertEquals(List.of("LORD_SKILL", "LORD_SKILL_REQUEST"), lordTimings,
                "LORD_SKILL 与 LORD_SKILL_REQUEST 依次触发");
        owner.setIdentity(Identity.REBEL);
        assertFalse(e.requestLordSkill(owner.getSeatId(), "jijiang", List.of()),
                "LORD_ONLY 标签在非主公身份下不触发");
    }

    @Test
    void judgeRunnerReplaceDoesNotReFlipAndDiscardsEachCardOnce() {
        GameEngine e = M31Support.cleanStackGame(22013L, Phase.PLAY);
        passAll(e);
        Player owner = e.getState().getCurrentPlayer();
        Player replacer = other(owner, 1, e);
        Card bagua = Card.of(16001, "八卦阵", Suit.DIAMOND, 1);
        putOnPlayer(e, owner, bagua);
        M31Support.setJudgeTop(e, Suit.SPADE, 7); // 顶牌黑桃 -> 原本判黑失败
        Card redCard = TestSupport.addCard(replacer, 16101, "桃", Suit.HEART, 6);
        e.getSkillEngine().registerSkill(replacer.getSeatId(),
                new AbstractSkill("guicai-stub", "鬼才改判替身", 48, Set.of(SkillTag.TRIGGERED), 20,
                        TriggerTiming.JUDGE_REPLACE) {
                    @Override
                    public boolean canTrigger(SkillContext ctx) {
                        return ctx.getJudge() != null && !ctx.getJudge().isReplaced();
                    }

                    @Override
                    public void onTrigger(SkillContext ctx) {
                        ctx.getJudge().replaceJudgeCard(redCard, replacer.getSeatId());
                    }
                });
        boolean ok = e.runBaguaJudge(owner, bagua);
        assertTrue(ok, "黑桃初判被替换为红桃后八卦成功");
        long flips = e.getEventBus().getHistory().stream().filter(ev -> ev.getType() == EventType.JUDGE_FLIP).count();
        long afters = e.getEventBus().getHistory().stream().filter(ev -> ev.getType() == EventType.JUDGE_AFTER).count();
        assertEquals(1L, flips, "改判是替换而非重翻：JUDGE_FLIP 严格 1 次");
        assertEquals(1L, afters, "JUDGE_AFTER 严格 1 次");
        assertEquals(0, replacer.getHand().size(), "改判牌从手牌移除");
        assertEquals(1, e.getState().getDiscardPile().stream().filter(c -> c.getUid() == 16101).count(),
                "替换牌入弃牌堆一次");
        assertEquals(1, e.getState().getDiscardPile().stream()
                .filter(c -> c.getNumber() == 7 && c.getSuit() == Suit.SPADE).count(), "原判定牌入弃牌堆一次");
    }

    @Test
    void skillStateLimitedAwakeningFlagsAndSkillCardTraceStability() {
        SkillState st = new SkillState();
        assertFalse(st.isLimitedUsed());
        assertFalse(st.isAwakened());
        st.setLimitedUsed(true);
        st.setAwakened(true);
        st.setCounter("global", 3);
        st.setCounter("turn:temp", 5);
        st.onTurnStart();
        assertEquals(3, st.getCounter("global", 0));
        assertEquals(0, st.getCounter("turn:temp", 0));
        assertTrue(st.isLimitedUsed() && st.isAwakened(), "回合切换不清限定技与觉醒标记");
        st.resetAll();
        assertFalse(st.isLimitedUsed() || st.isAwakened());

        Card plain = Card.of(12345, "杀", Suit.SPADE, 7);
        String before = plain.toTraceString();
        assertFalse(before.contains("normal"), "普通牌 toTraceString 保持旧格式");
        Card fire = plain.withNature("fire");
        assertEquals("fire", fire.getNature());
        assertEquals(12345, fire.getUid(), "withNature 保留原牌 uid");
    }

    @Test
    void aiPrioritizesWeaponArmorAndScoresGuanShiAndZhangba() {
        GameEngine e = M31Support.cleanStackGame(22014L, Phase.PLAY);
        Player actor = e.getState().getCurrentPlayer();
        Card weapon = TestSupport.addCard(actor, 25001, "青釭剑", Suit.DIAMOND, 5);
        Card armor = TestSupport.addCard(actor, 16001, "八卦阵", Suit.HEART, 5);
        Card weapon2 = Card.of(28001, "贯石斧", Suit.SPADE, 5);
        Request playReq = Request.of(RequestType.PLAY, actor.getSeatId(), actor.getSeatId(), 0,
                new ArrayList<>(actor.getHand()), 0, 1, Map.of());
        RequestDecision d1 = AiPlayerController.SHARED.respond(e.getState(), playReq);
        assertEquals(weapon.getUid(), d1.getSelectedCardUids().get(0), "AI 优先穿武器（范围提升）");

        putOnPlayer(e, actor, weapon);
        // 手中只剩防具和另一把非提升武器时穿防具
        actor.getHand().removeIf(c -> c.getUid() == weapon.getUid());
        Request playReq2 = Request.of(RequestType.PLAY, actor.getSeatId(), actor.getSeatId(), 0,
                new ArrayList<>(List.of(armor, weapon2)), 0, 1, Map.of());
        RequestDecision d2 = AiPlayerController.SHARED.respond(e.getState(), playReq2);
        assertEquals(armor.getUid(), d2.getSelectedCardUids().get(0), "AI 空防具槽优先穿防具");

        // 贯石评分：低价值两张牌代价发动；两张桃则放弃
        Card cheap1 = Card.of(991, "铁索连环", Suit.SPADE, 1);
        Card cheap2 = Card.of(992, "闪电", Suit.SPADE, 1);
        Request gsCheap = Request.of(RequestType.CHOOSE_CARDS, actor.getSeatId(), actor.getSeatId(), 2,
                List.of(cheap1, cheap2, Card.of(993, "桃", Suit.HEART, 1)), 0, 2, Map.of("purpose", "guanshi"));
        assertEquals(2, AiPlayerController.SHARED.respond(e.getState(), gsCheap).getSelectedCardUids().size());
        Request gsExpensive = Request.of(RequestType.CHOOSE_CARDS, actor.getSeatId(), actor.getSeatId(), 2,
                List.of(Card.of(994, "桃", Suit.HEART, 1), Card.of(995, "桃", Suit.HEART, 2)), 0, 2,
                Map.of("purpose", "guanshi"));
        assertTrue(AiPlayerController.SHARED.respond(e.getState(), gsExpensive).isPass(), "AI 不拿两张桃去贯石");

        // 丈八转化决策：装丈八且无普通杀/杀次数已用时，返回 2 张不同手牌与 action=zhangba
        GameEngine ez = M31Support.cleanStackGame(22015L, Phase.PLAY);
        Player az = ez.getState().getCurrentPlayer();
        putOnPlayer(ez, az, Card.of(27001, "丈八蛇矛", Suit.SPADE, 5));
        TestSupport.addCard(az, 99501, "闪", Suit.HEART, 1);
        TestSupport.addCard(az, 99502, "铁索连环", Suit.SPADE, 2);
        Request zbReq = Request.of(RequestType.PLAY, az.getSeatId(), az.getSeatId(), 0,
                new ArrayList<>(az.getHand()), 0, 2, Map.of());
        RequestDecision zbd = AiPlayerController.SHARED.respond(ez.getState(), zbReq);
        assertEquals("zhangba", zbd.getAction());
        assertEquals(2, zbd.getSelectedCardUids().size());
        assertNotEquals(zbd.getSelectedCardUids().get(0), zbd.getSelectedCardUids().get(1));
        assertFalse(zbd.getTargetSeatIds().isEmpty());
    }

    @Test
    void selfPlayUsesEquipmentInAiHandsAndSameSeedReproducesTrace() {
        AtomicInteger equipChosen = new AtomicInteger();
        for (long seed = 33000L; seed < 33010L; seed++) {
            SelfPlayRunner.runGame(GameConfig.standard5(seed), (st, req) -> {
                RequestDecision d = AiPlayerController.SHARED.respond(st, req);
                if (req.getType() == RequestType.PLAY && !d.getSelectedCardUids().isEmpty()) {
                    int uid = d.getSelectedCardUids().get(0);
                    if (req.getCandidates().stream()
                            .anyMatch(c -> c.getUid() == uid && c.equipSlotOrNull() != null)) {
                        equipChosen.incrementAndGet();
                    }
                }
                return d;
            });
        }
        assertTrue(equipChosen.get() > 20, "10 局自对局中 AI 实际主动穿装备次数充足: " + equipChosen.get());

        GameConfig cfg = GameConfig.standard5(33099L);
        SelfPlayRunner.GameOutcome a = SelfPlayRunner.runGame(cfg);
        SelfPlayRunner.GameOutcome b = SelfPlayRunner.runGame(cfg);
        assertTrue(a.finishedNormally() && b.finishedNormally());
        assertEquals(a.traceHash(), b.traceHash(), "装备全量入牌堆后同种子两次完整自对局 traceHash 一致");
        assertEquals(a.stateTrace(), b.stateTrace());
    }

    @Test
    void fiveSeedsBatch100EachAllFinishNoExceptionsNoLimitsNoIllegalAi() {
        long[] bases = {20261228L, 8888L, 12345L, 99999L, 20270101L};
        for (long base : bases) {
            SelfPlayRunner.BatchStats stats = SelfPlayRunner.runBatch(100, base, 5);
            assertEquals(100, stats.finishedNormallyCount, "种子 " + base + " 100 局全正常结束");
            assertEquals(0, stats.exceptionCount, "种子 " + base + " 异常详情: " + stats.failureDetails);
            assertEquals(0, stats.maxRoundsExceededCount, "种子 " + base + " 不超最大轮数");
            assertEquals(0, stats.maxStepsExceededCount, "种子 " + base + " 不超最大步数");
            assertEquals(0, stats.illegalAiAttemptsTotal, "种子 " + base + " AI 无非法出牌尝试");
        }
    }

    @Test
    void generalAndEquipmentSkillsShareBusOnCardConvert() {
        GameEngine e = M31Support.cleanStackGame(22016L, Phase.PLAY);
        Player owner = e.getState().getCurrentPlayer();
        putOnPlayer(e, owner, Card.of(27001, "丈八蛇矛", Suit.SPADE, 5));
        TestSupport.addCard(owner, 27002, "闪", Suit.HEART, 2);
        TestSupport.addCard(owner, 27003, "桃", Suit.HEART, 3);
        Card wushengCard = Card.of(33001, "杀", Suit.HEART, 10);
        e.getSkillEngine().registerSkill(owner.getSeatId(),
                new AbstractSkill("wusheng-stub", "武圣转化替身", 33, Set.of(SkillTag.TRIGGERED), 15,
                        TriggerTiming.CARD_CONVERT) {
                    @Override
                    public boolean canTrigger(SkillContext ctx) {
                        return ctx.getNumeric("convertSpellId", 0) == Card.SPELL_SHA;
                    }

                    @Override
                    public void onTrigger(SkillContext ctx) {
                        List<Card> list = ctx.get("conversions") instanceof List<?> raw
                                ? new ArrayList<>((List<Card>) raw) : new ArrayList<>();
                        list.add(wushengCard);
                        ctx.put("conversions", list);
                    }
                });
        List<Card> all = e.queryConversions(owner, Card.SPELL_SHA);
        assertTrue(all.stream().anyMatch(c -> c.getUid() == 33001), "武将替身 CARD_CONVERT 结果汇总");
        assertTrue(all.stream().anyMatch(c -> !c.getMaterialUids().isEmpty()),
                "装备丈八 CARD_CONVERT 结果也在同一列表（装备与武将共用总线）");
        assertEquals(2, all.size());
    }

    @Test
    void cardIneffectiveTimingSkipsDamageDyingAndDodgedEvents() {
        GameEngine e = M31Support.cleanStackGame(22017L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        Player target = other(actor, 1, e);
        putOnPlayer(e, target, Card.of(88001, "藤甲", Suit.CLUB, 2));
        Card sha = TestSupport.addCard(actor, 88002, "杀", Suit.SPADE, 3);
        e.playCard(sha.getUid(), List.of(target.getSeatId()));
        assertEquals(1L, e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.CARD_INEFFECTIVE).count());
        assertEquals(0L, e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.DAMAGE).count(), "无效杀不产生伤害事件");
        assertEquals(0L, e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.CARD_DODGED).count(), "无效杀不算被闪抵消");
        assertEquals(0L, e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.DYING_START).count(), "无效杀不进入濒死");
    }
}
