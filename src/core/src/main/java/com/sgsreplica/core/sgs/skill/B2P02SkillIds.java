package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.model.Player;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * B2 第 2 包（界包 40 将）SpellId 常量、注册与极略双模适配。
 * 71 个批内 SpellId 中 14 个基础技能原样复用，本类注册 54 个新 SpellId + 接管 687/689/719 三个极略模拟 ID（对极略持有者完全委托旧实现）。
 */
public final class B2P02SkillIds {
    /** 本类工厂注册/接管的全部 57 个 SpellId（另 14 个复用原有注册）。 */
    public static final List<Integer> REGISTERED_BY_P02 = List.of(
            448, 685, 686, 687, 688, 689, 690, 691, 692, 693, 695, 696, 697, 699, 701, 702, 703, 704,
            708, 709, 710, 711, 712, 713, 714, 715, 716, 717, 718, 719, 720, 722, 723, 724, 728, 753,
            839, 1401, 1402, 1403, 1404, 1405, 1406, 1407, 1408, 1409, 1410, 1411, 1412, 1413, 1414,
            1415, 1416, 1417, 1439, 1461, 2750);

    /** 复用未改注册的 14 个基础 SpellId。 */
    public static final List<Integer> REUSED_SPELL_IDS = List.of(
            32, 36, 37, 41, 43, 46, 51, 57, 61, 63, 64, 66, 68, 70);

    private B2P02SkillIds() {
    }

    public static void register() {
        // 蜀与基础改
        GeneralSkillFactory.register(699, id -> new B2P02ShuSkills.RenDeJieSkill());
        GeneralSkillFactory.register(685, id -> new B2P02ShuSkills.WuShengJieSkill());
        GeneralSkillFactory.register(701, id -> new B2P02ShuSkills.YiJueSkill());
        GeneralSkillFactory.register(697, id -> new B2P02ShuSkills.PaoXiaoJieSkill());
        GeneralSkillFactory.register(702, id -> new B2P02ShuSkills.TiShenSkill());
        GeneralSkillFactory.register(686, id -> new B2P02ShuSkills.GuanXingJieSkill());
        GeneralSkillFactory.register(703, id -> new B2P02ShuSkills.YaJiaoSkill());
        GeneralSkillFactory.register(704, id -> new B2P02ShuSkills.TieJiJieSkill());
        GeneralSkillFactory.register(709, id -> new B2P02ShuSkills.QinXueSkill());
        GeneralSkillFactory.register(687, id -> new JiZhiDualSkill());
        GeneralSkillFactory.register(688, id -> new B2P02ShuSkills.QiCaiJieSkill());
        // 吴
        GeneralSkillFactory.register(689, id -> new ZhiHengDualSkill());
        GeneralSkillFactory.register(690, id -> new B2P02WuSkills.JiuYuanJieSkill());
        GeneralSkillFactory.register(708, id -> new B2P02WuSkills.FenWeiSkill());
        GeneralSkillFactory.register(710, id -> new B2P02WuSkills.KuRouJieSkill());
        GeneralSkillFactory.register(711, id -> new B2P02WuSkills.ZhaXiangSkill());
        GeneralSkillFactory.register(712, id -> new B2P02WuSkills.YingZiJieSkill());
        GeneralSkillFactory.register(713, id -> new B2P02WuSkills.FanJianJieSkill());
        GeneralSkillFactory.register(714, id -> new B2P02WuSkills.GuoSeJieSkill());
        GeneralSkillFactory.register(715, id -> new B2P02WuSkills.QianXunJieSkill());
        GeneralSkillFactory.register(716, id -> new B2P02WuSkills.LianYingJieSkill());
        GeneralSkillFactory.register(691, id -> new B2P02WuSkills.JieYinJieSkill());
        // 魏
        GeneralSkillFactory.register(717, id -> new B2P02WeiSkills.JianXiongJieSkill());
        GeneralSkillFactory.register(718, id -> new B2P02WeiSkills.FanKuiJieSkill());
        GeneralSkillFactory.register(719, id -> new GuiCaiDualSkill());
        GeneralSkillFactory.register(720, id -> new B2P02WeiSkills.GangLieJieSkill());
        GeneralSkillFactory.register(753, id -> new B2P02WeiSkills.QingJianSkill());
        GeneralSkillFactory.register(722, id -> new B2P02WeiSkills.TuXiJieSkill());
        GeneralSkillFactory.register(723, id -> new B2P02WeiSkills.LuoYiJieSkill());
        GeneralSkillFactory.register(724, id -> new B2P02WeiSkills.YiJiJieSkill());
        GeneralSkillFactory.register(692, id -> new B2P02WeiSkills.LuoShenJieSkill());
        // 群
        GeneralSkillFactory.register(693, id -> new B2P02QunSkills.QingNangJieSkill());
        GeneralSkillFactory.register(728, id -> new B2P02QunSkills.LiYuSkill());
        GeneralSkillFactory.register(695, id -> new B2P02QunSkills.BiYueJieSkill());
        GeneralSkillFactory.register(696, id -> new B2P02QunSkills.YaoWuJieSkill());
        GeneralSkillFactory.register(2750, id -> new B2P02QunSkills.ShiZhanSkill());
        // 扩展 A
        GeneralSkillFactory.register(1401, id -> new B2P02JieExtrasA.DangXianSkill());
        GeneralSkillFactory.register(1402, id -> new B2P02JieExtrasA.FuLiSkill());
        GeneralSkillFactory.register(1403, id -> new B2P02JieExtrasA.JingCeSkill());
        GeneralSkillFactory.register(1404, id -> new B2P02JieExtrasA.BenXiSkill());
        GeneralSkillFactory.register(1405, id -> new B2P02JieExtrasA.YaoMingSkill());
        GeneralSkillFactory.register(1406, id -> new B2P02JieExtrasA.ZhenJunSkill());
        GeneralSkillFactory.register(1407, id -> new B2P02JieExtrasA.DanShouSkill());
        GeneralSkillFactory.register(1408, id -> new B2P02JieExtrasA.XianZhenSkill());
        GeneralSkillFactory.register(1461, id -> new B2P02JieExtrasA.JinJiuSkill());
        // 扩展 B
        GeneralSkillFactory.register(1409, id -> new B2P02JieExtrasB.JiangChiSkill());
        GeneralSkillFactory.register(1410, id -> new B2P02JieExtrasB.WuRongSkill());
        GeneralSkillFactory.register(1439, id -> new B2P02JieExtrasB.ShiZhiSkill());
        GeneralSkillFactory.register(839, id -> new B2P02JieExtrasB.LiHuoSkill());
        GeneralSkillFactory.register(1411, id -> new B2P02JieExtrasB.ChunLaoSkill());
        GeneralSkillFactory.register(1412, id -> new B2P02JieExtrasB.SanYaoSkill());
        GeneralSkillFactory.register(1413, id -> new B2P02JieExtrasB.ZhiManSkill());
        GeneralSkillFactory.register(1414, id -> new B2P02JieExtrasB.ZenHuiJieSkill());
        GeneralSkillFactory.register(1415, id -> new B2P02JieExtrasB.JiaoJinJieSkill());
        GeneralSkillFactory.register(1416, id -> new B2P02JieExtrasB.PoJunJieSkill());
        GeneralSkillFactory.register(1417, id -> new B2P02JieExtrasB.QiaoShuoJieSkill());
        GeneralSkillFactory.register(448, id -> new B2P02JieExtrasB.ZongShiSkill());
    }

    private static boolean isJiLueHolder(SkillContext ctx) {
        Player o = ctx.getOwner();
        return o != null && o.getActiveGeneralSkillIds().contains(ShenSkillSupport.JI_LUE);
    }

    /** 687 双模：极略持有者走旧扣忍模拟实现（逐字节保持旧 trace），界黄月英走独立集智。 */
    static final class JiZhiDualSkill extends AbstractSkill {
        private final ShenDerivedSkills.JieJiZhiSkill oldImpl = new ShenDerivedSkills.JieJiZhiSkill();
        private final B2P02ShuSkills.JiZhiJieStandaloneSkill newImpl =
                new B2P02ShuSkills.JiZhiJieStandaloneSkill();

        JiZhiDualSkill() {
            super("general-687", "集智", 687, Set.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_USE_DECLARED, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return isJiLueHolder(ctx) ? oldImpl.canTrigger(ctx) : newImpl.canTrigger(ctx);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (isJiLueHolder(ctx)) {
                oldImpl.onTrigger(ctx);
            } else {
                newImpl.onTrigger(ctx);
            }
        }
    }

    /** 689 双模：sn_jlzhiheng 走极略旧实现，b2p2_zhiheng 走界制衡。 */
    static final class ZhiHengDualSkill extends AbstractSkill {
        private final ShenDerivedSkills.JieZhiHengSkill oldImpl = new ShenDerivedSkills.JieZhiHengSkill();
        private final B2P02WuSkills.ZhiHengJieStandaloneSkill newImpl =
                new B2P02WuSkills.ZhiHengJieStandaloneSkill();

        ZhiHengDualSkill() {
            super("general-689", "制衡", 689, Set.of(SkillTag.ACTIVE, SkillTag.TRIGGERED), 20,
                    TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if ("sn_jlzhiheng".equals(ctx.getPurpose())
                    || (isJiLueHolder(ctx) && !"sn_b2p2_zhiheng".equals(ctx.getPurpose()))) {
                return oldImpl.canTrigger(ctx);
            }
            return newImpl.canTrigger(ctx);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if ("sn_jlzhiheng".equals(ctx.getPurpose())
                    || (isJiLueHolder(ctx) && !"sn_b2p2_zhiheng".equals(ctx.getPurpose()))) {
                oldImpl.onTrigger(ctx);
            } else {
                newImpl.onTrigger(ctx);
            }
        }
    }

    /** 719 双模：极略持有者走旧扣忍模拟鬼才，界司马懿走可打出装备区牌的界鬼才。 */
    static final class GuiCaiDualSkill extends AbstractSkill {
        private final ShenDerivedSkills.JieGuiCaiSkill oldImpl = new ShenDerivedSkills.JieGuiCaiSkill();
        private final B2P02WeiSkills.GuiCaiJieStandaloneSkill newImpl =
                new B2P02WeiSkills.GuiCaiJieStandaloneSkill();

        GuiCaiDualSkill() {
            super("general-719", "鬼才", 719, Set.of(SkillTag.TRIGGERED), 20, TriggerTiming.JUDGE_REPLACE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return isJiLueHolder(ctx) ? oldImpl.canTrigger(ctx) : newImpl.canTrigger(ctx);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (isJiLueHolder(ctx)) {
                oldImpl.onTrigger(ctx);
            } else {
                newImpl.onTrigger(ctx);
            }
        }
    }
}
