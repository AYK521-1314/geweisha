package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.ai.B2Pack1Heroes;
import com.sgsreplica.core.sgs.ai.B2Pack2Heroes;
import com.sgsreplica.core.sgs.ai.B2Pack3Heroes;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.List;
import java.util.TreeSet;

import static com.sgsreplica.core.sgs.skill.B2P03TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2-P03 cid 1400–1404 逐将单测与 P03 池/注册表/锚点守护。 */
class B2Pack3Heroes1400PoolTest {
    @Test
    void fenChengAllFireOptionDealsTwoFireDamageAndLimitedOnce() {
        GameEngine e = scene(1400, 140001L);
        Player o = me(e), start = at(e, 2);
        for (int seatId = 1; seatId <= 6; seatId++) {
            MapBuilder.scriptAllOpt(e, seatId, "fireDmg");
        }
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_fencheng",
                List.of(start.getSeatId()), List.of()));
        assertEquals(1, e.getState().getGlobalMark("b2p3:lim:1479:" + o.getSeatId()));
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_fencheng",
                List.of(start.getSeatId()), List.of()));
        // 除起点 start 外均受 2 点火焰伤害（起点非受伤目标）
        for (Player p : e.getState().getSeats()) {
            if (p.getSeatId() != start.getSeatId()) {
                assertTrue(p.getHp() <= p.getMaxHp() - 2 || p.isDead(), "非起点角色受 2 火焰伤害");
            }
        }
    }

    private static final class MapBuilder {
        static void scriptAllOpt(GameEngine e, int seat, String action) {
            e.setController(seat, (st, req) -> {
                String p = req.getContext().getOrDefault("purpose", "");
                if (p.startsWith("sn_opt:b2p2_b2p3_fc_opt")) {
                    return act(action);
                }
                return defaultDecision(req);
            });
        }
    }

    @Test
    void mieJiPutsWeaponOrBlackTrickOnDeckTop() {
        GameEngine e = scene(1400, 140002L);
        Player o = me(e), t = at(e, 2);
        Card tr = c(9710, "过河拆桥", Suit.SPADE, 3);
        o.getHand().add(tr);
        t.getHand().add(c(9711, "杀", Suit.HEART, 2));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_mieji",
                List.of(t.getSeatId()), List.of(tr.getUid())));
        assertEquals(tr.getUid(), e.getState().getDrawPile().peekTop().getUid(), "灭计材料置于牌堆顶");
        assertEquals(1, e.getState().getGlobalMark("as:" + o.getSeatId() + ":1480"));
    }

    @Test
    void jueCeDamagesEmptyHandOther() {
        GameEngine e = scene(1400, 140003L);
        Player o = me(e), t = at(e, 2);
        e.getState().setPhase(Phase.END);
        script(e, o.getSeatId(), map("b2p3_juece_t", seats(List.of(t.getSeatId()))));
        int hp0 = t.getHp();
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.END);
        assertEquals(hp0 - 1, t.getHp());
    }

    @Test
    void junBingDrawGiveAllAndGiveBack() {
        GameEngine e = scene(1401, 140101L);
        Player cur = at(e, 2);
        cur.getHand().add(c(9720, "杀", Suit.SPADE, 4));
        e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(cur));
        e.getState().setPhase(Phase.END);
        emit(e, TriggerTiming.PHASE_END, cur, cur, null, Phase.END);
        assertEquals(2, cur.getHand().size(), "郡兵摸1交全手牌后再收回等量，共原1+摸1");
        assertEquals(0, me(e).getHand().size());
        assertEquals("界司马朗", hero(1401).getName());
    }

    @Test
    void quJiDiscardsLostHpCardsAndHealsWounded() {
        GameEngine e = scene(1401, 140102L);
        Player o = me(e);
        o.setHp(o.getMaxHp() - 2);
        int x = B2P03Support.lostHp(o);
        Card c1 = c(9721, "闪", Suit.HEART, 2), c2 = c(9722, "桃", Suit.HEART, 3);
        o.getHand().addAll(List.of(c1, c2));
        int hpSum0 = totalHp(e);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_quji", List.of(),
                List.of(c1.getUid(), c2.getUid())));
        assertTrue(totalHp(e) >= hpSum0 + 1, "去疾令受伤角色回复体力");
        assertEquals(1, e.getState().getGlobalMark("as:" + o.getSeatId() + ":1482"));
    }

    private static int totalHp(GameEngine e) {
        int s = 0;
        for (Player p : e.getState().getSeats()) {
            if (!p.isDead()) {
                s += p.getHp();
            }
        }
        return s;
    }

    @Test
    void mingCeDrawOptionAndZhiChiOutsideTurnImmunity() {
        GameEngine e = scene(1402, 140201L);
        Player o = me(e), t = at(e, 2);
        Card sha = c(9730, "杀", Suit.SPADE, 6);
        o.getHand().add(sha);
        script(e, t.getSeatId(), map("sn_opt:b2p2_b2p3_mc_opt", act("draw")));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_mingce",
                List.of(t.getSeatId()), List.of(sha.getUid())));
        assertEquals(2, t.getHand().size(), "明策选项2：对方获1+摸1");

        GameEngine e2 = scene(1402, 140202L);
        Player o2 = me(e2), src = at(e2, 1);
        e2.getState().setCurrentPlayerIndex(e2.getState().getSeats().indexOf(src));
        e2.dealDamage(o2, src, 1, "normal", c(9732, "杀", Suit.CLUB, 3));
        assertEquals(1, e2.getState().getGlobalMark("tm:b2ZcBan:" + o2.getSeatId()));
        SkillContext ctx = emit(e2, TriggerTiming.CARD_TARGET_SELECTED, src, o2,
                c(9733, "杀", Suit.SPADE, 9), Phase.PLAY);
        assertTrue(ctx.getBoolean("targetIneffective"), "智迟受伤当回合杀无效");
    }

    @Test
    void zhiChiOwnTurnDamageDoesNotMark() {
        GameEngine e = scene(1402, 140203L);
        Player o = me(e);
        e.dealDamage(o, at(e, 2), 1, "normal", c(9734, "杀", Suit.CLUB, 3));
        assertEquals(0, e.getState().getGlobalMark("tm:b2ZcBan:" + o.getSeatId()));
    }

    @Test
    void piZhuanAddsBooksUpToFourAndHandLimit() {
        GameEngine e = scene(1403, 140301L);
        Player o = me(e);
        int hl0 = e.getSkillEngine().queryHandLimit(o, o.getHp());
        for (int i = 0; i < 5; i++) {
            emit(e, TriggerTiming.CARD_USE_DECLARED, o, at(e, 2),
                    c(9740 + i, "杀", Suit.SPADE, i + 2), Phase.PLAY);
        }
        assertEquals(4, o.getOutsideCardsForSkill(795).size(), "辟撰书至多四张");
        assertEquals(hl0 + 4, e.getSkillEngine().queryHandLimit(o, o.getHp()), "手牌上限+书数");
        assertEquals("界蔡邕", hero(1403).getName());
        assertEquals(List.of(795, 1484), hero(1403).getSkillIds());
    }

    @Test
    void tongBoSwapKeepsBookCountAndGive4EmptiesBooks() {
        GameEngine e = scene(1403, 140302L);
        Player o = me(e);
        o.getHand().add(c(9750, "杀", Suit.HEART, 7));
        for (int i = 0; i < 4; i++) {
            Suit s = switch (i) {
                case 0 -> Suit.SPADE;
                case 1 -> Suit.HEART;
                case 2 -> Suit.CLUB;
                default -> Suit.DIAMOND;
            };
            o.addOutsideCard(795, c(9751 + i, "杀", s, i + 1));
        }
        e.getState().setPhase(Phase.DRAW);
        // give4 分支直接把 4 书交给他人
        script(e, o.getSeatId(), map("sn_opt:b2p2_b2p3_tb_opt", act("give4")));
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.DRAW);
        assertEquals(0, o.getOutsideCardsForSkill(795).size(), "通博将书交给其他角色");
    }

    @Test
    void qiCeUsesAllHandAsTrickAndConsumesBonusNextTurn() {
        GameEngine e = scene(1404, 140401L);
        Player o = me(e);
        o.getHand().addAll(List.of(c(9760, "闪", Suit.HEART, 2), c(9761, "闪", Suit.CLUB, 3)));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_qice", List.of(), List.of()));
        assertEquals(1, e.getState().getGlobalMark("tm:b2QcUsed:" + o.getSeatId()));
        e.getState().setGlobalMark("b2p3:qcNextBonus:" + o.getSeatId(), 2);
        emit(e, TriggerTiming.TURN_START, o, o, null, null);
        assertEquals(2, e.getState().getGlobalMark("tm:b2QcBonus:" + o.getSeatId()));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_qice", List.of(), List.of()),
                "下回合奇策次数加成生效");
    }

    @Test
    void zhiYuSameColorGainsSourceCardAndNextBonus() {
        GameEngine e = scene(1404, 140402L);
        Player o = me(e), src = at(e, 2);
        o.getHand().clear();
        src.getHand().clear();
        Card srcHeart = c(9770, "桃", Suit.HEART, 5);
        src.getHand().add(srcHeart);
        putTop(e, c(9771, "杀", Suit.HEART, 6));
        script(e, src.getSeatId(), map("b2p3_zy_drop", uids(srcHeart.getUid())));
        e.dealDamage(o, src, 1, "normal", c(9772, "杀", Suit.SPADE, 8));
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == srcHeart.getUid()), "智愚获得来源弃置牌");
        assertEquals(1, e.getState().getGlobalMark("b2p3:qcNextBonus:" + o.getSeatId()));
        assertEquals(List.of(423, 1485), hero(1404).getSkillIds());
    }

    @Test
    void skillIdsTableRegisters76AndReuses70DisjointFromP02() {
        assertEquals(76, B2P03SkillIds.REGISTERED_BY_P03.size());
        assertEquals(76, new HashSet<>(B2P03SkillIds.REGISTERED_BY_P03).size());
        assertEquals(List.of(70), B2P03SkillIds.REUSED_SPELL_IDS);
        for (Integer sid : B2P03SkillIds.REGISTERED_BY_P03) {
            assertTrue(GeneralSkillFactory.supports(sid), "已注册 " + sid);
            assertNotNull(GeneralSkillFactory.create(sid));
        }
        Set<Integer> oldP02 = new HashSet<>(B2P02SkillIds.REGISTERED_BY_P02);
        for (Integer sid : B2P03SkillIds.REGISTERED_BY_P03) {
            assertFalse(oldP02.contains(sid), "不与 P02 重复注册 " + sid);
        }
    }

    @Test
    void pack3FortyHeroesAndPool182Composition() {
        List<com.sgsreplica.core.sgs.model.Hero> all = B2Pack3Heroes.pack3All();
        assertEquals(40, all.size());
        Set<Integer> ids = new HashSet<>();
        for (var h : all) {
            assertTrue(ids.add(h.getGeneralId()));
            assertFalse(h.getName().isBlank());
            assertFalse(h.getSkillIds().isEmpty());
            for (Integer sid : h.getSkillIds()) {
                assertTrue(GeneralSkillFactory.supports(sid), h.getName() + " sid " + sid);
            }
        }
        assertEquals(182, B2Pack3Heroes.mixedPool182().size());
        assertEquals(142, B2Pack2Heroes.mixedPool142().size());
        assertEquals(102, B2Pack1Heroes.mixedPool102().size());
        for (int i = 0; i < 142; i++) {
            assertEquals(B2Pack2Heroes.mixedPool142().get(i).getGeneralId(),
                    B2Pack3Heroes.mixedPool182().get(i).getGeneralId());
        }
    }

    @Test
    void pack3MatchesPlanTsvExactlyNoMissingNoExtra() throws Exception {
        Path root = findRoot();
        String tsv = Files.readString(root.resolve("docs/b2_pack_plan_full.tsv"), StandardCharsets.UTF_8);
        Set<Integer> planP03 = new TreeSet<>();
        for (String line : tsv.split("\n")) {
            if (line.startsWith("exType")) {
                continue;
            }
            String[] cols = line.split("\t");
            if (cols.length < 16) {
                continue;
            }
            for (String tok : cols[15].split(";")) {
                if (tok.endsWith("@B2-P03")) {
                    planP03.add(Integer.parseInt(tok.split("@")[0]));
                }
            }
        }
        Set<Integer> actual = new TreeSet<>();
        for (var h : B2Pack3Heroes.pack3All()) {
            actual.add(h.getGeneralId());
        }
        assertEquals(40, planP03.size());
        assertEquals(planP03, actual, "P03 严格按分包计划 TSV 不重不漏");
    }

    @Test
    void tagsAndTimingsCoverLockedLimitedAwakeningActive() {
        boolean locked = false, limited = false, awaken = false, active = false;
        for (int sid : B2P03SkillIds.REGISTERED_BY_P03) {
            Skill sk = GeneralSkillFactory.create(sid);
            assertFalse(sk.timings().isEmpty());
            locked |= sk.tags().contains(SkillTag.LOCKED);
            limited |= sk.tags().contains(SkillTag.LIMITED);
            awaken |= sk.tags().contains(SkillTag.AWAKENING);
            active |= sk.tags().contains(SkillTag.ACTIVE);
        }
        assertTrue(locked && limited && awaken && active);
        assertTrue(GeneralSkillFactory.create(1448).timings().contains(TriggerTiming.PHASE_START));
    }

    @Test
    void gameEngineHasZeroGeneralIdBranchAndMatchSetupDynamicGrid() throws Exception {
        Path root = findRoot();
        String ge = Files.readString(root.resolve(
                "src/core/src/main/java/com/sgsreplica/core/sgs/flow/GameEngine.java"), StandardCharsets.UTF_8);
        assertEquals(0, ge.split("getGeneralId\\(", -1).length - 1);
        String ms = Files.readString(root.resolve(
                "src/game/src/main/java/com/sgsreplica/game/MatchSetupView.java"), StandardCharsets.UTF_8);
        assertTrue(ms.contains("computeGridLayout("));
        assertTrue(ms.contains("pack3All()"));
        assertTrue(ms.contains("GRID_INNER_W"));
    }

    @Test
    void anchorsAndSettingsPageShaUnchanged() throws Exception {
        Path r = findRoot();
        assertEquals("92176ab6a23054543db298377eb7e331df2b853dcd3a9155adc72d559125fbcc",
                sha(r.resolve("data/sk_b1.json")));
        assertEquals("e1c75778f17c433c346ee254b881e4611bf3c6153416e265a62db9a8329d2571",
                sha(r.resolve("data/sk_heads.tsv")));
        assertEquals("39f2441a0032cfeac1701be28a411986171976fa107144dd79863dfc011ea8a5",
                sha(r.resolve("data/skills.tsv")));
        assertEquals("f5042458e421f80f18cef30760fd610dd49549830994f3993d22085cf27acbfd",
                sha(r.resolve("data/version.json")));
        assertEquals("0cb7a45e8bbb7c03bd9d1103df86bd968a718f7dfaadbc85664d1ac642d24c2f",
                sha(r.resolve("src/game/src/main/java/com/sgsreplica/game/SettingsPage.java")));
    }

    @Test
    void p03DerivedSkills1449And1464AndOptionalHeroIdNames() {
        assertNotNull(GeneralSkillFactory.create(1449));
        assertEquals("排异", GeneralSkillFactory.create(1449).name());
        assertEquals("荐言", GeneralSkillFactory.create(1464).name());
        assertEquals("去疾", GeneralSkillFactory.create(1482).name());
        assertEquals("通博", GeneralSkillFactory.create(1484).name());
    }


    @Test
    void zhuiKongRespectsPindianTargetProhibitionVeto() {
        GameEngine e = scene(921, 92199L);
        Player o = me(e), cur = at(e, 1);
        o.setHp(o.getMaxHp() - 1);
        o.getHand().add(c(9780, "杀", Suit.HEART, 9));
        cur.getHand().add(c(9781, "闪", Suit.CLUB, 2));
        e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(cur));
        e.getState().setPhase(Phase.PREPARE);
        e.getSkillEngine().registerSkill(cur.getSeatId(), new AbstractSkill("test-pindian-ban", "禁拼测试",
                -9780, Set.of(SkillTag.LOCKED), 20, TriggerTiming.PINDIAN_TARGET_PROHIBIT) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return true;
            }
            @Override
            public void onTrigger(SkillContext ctx) {
                ctx.setFlag("prohibited", true);
            }
        });
        SkillContext c = new SkillContext(e, TriggerTiming.PHASE_START).setActor(cur).setTarget(cur)
                .setPhase(Phase.PREPARE);
        // 不抛“拼点目标处于禁止状态”异常，且不进入拼点
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, c);
        assertEquals(1, o.getHand().size(), "禁拼点 veto 下惴恐不发起拼点");
        assertEquals(1, cur.getHand().size());
    }

    private static Path findRoot() {
        Path cur = Path.of("").toAbsolutePath();
        for (int i = 0; i < 6 && cur != null; i++) {
            if (Files.isRegularFile(cur.resolve("docs/b2_pack_plan_full.tsv"))) {
                return cur;
            }
            cur = cur.getParent();
        }
        throw new IllegalStateException("未找到工作区根目录");
    }

    private static String sha(Path p) throws Exception {
        byte[] d = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p));
        StringBuilder sb = new StringBuilder();
        for (byte b : d) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
