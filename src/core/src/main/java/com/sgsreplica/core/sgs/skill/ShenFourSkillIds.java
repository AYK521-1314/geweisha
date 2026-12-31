package com.sgsreplica.core.sgs.skill;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** B1-3b 线上神武 13 将的 35 个去重初始 SpellId 与 2 个觉醒/派生 SpellId（336 摧心、511 立世）。 */
public final class ShenFourSkillIds {
    public static final int TIAN_REN = 322;
    public static final int JIU_FA = 323;
    public static final int PING_XIANG = 324;
    public static final int SHOU_LI = 325;
    public static final int HENG_WU = 326;
    public static final int SHEN_CAI = 327;
    public static final int XUN_SHI = 328;
    public static final int YI_ZHAO = 329;
    public static final int SAN_SHOU = 330;
    public static final int SI_JUN = 331;
    public static final int TIAN_JIE = 332;
    public static final int TUO_YU = 333;
    public static final int XIAN_JIN = 334;
    public static final int QI_JING = 335;
    public static final int CUI_XIN_DERIVED = 336;
    public static final int JUAN_JIA = 337;
    public static final int QIE_XIE = 338;
    public static final int CUI_JUE = 339;
    public static final int ZHENG_QING = 340;
    public static final int ZHUANG_PO = 341;
    public static final int JING_YU = 342;
    public static final int LV_XIN = 343;
    public static final int HUAN_DAO = 344;
    public static final int LIE_QIONG = 345;
    public static final int ZHAN_JUE = 346;
    public static final int LUAN_SUO = 347;
    public static final int FENG_LIAO = 348;
    public static final int KUN_YU = 349;
    public static final int LIN_JIE = 508;
    public static final int DU_ZHANG = 509;
    public static final int JIANG_HUO = 510;
    public static final int LI_SHI_DERIVED = 511;
    public static final int CANG_MING = 3764;
    public static final int CHOU_XI = 3765;
    public static final int JI_CHAO = 3766;
    public static final int YIN_ZHI = 3864;
    public static final int KE_MING = 3865;

    public static final List<Integer> INITIAL_LIST = List.of(
            322, 323, 324, 325, 326, 327, 328, 329, 330, 331, 332, 333, 334, 335,
            337, 338, 339, 340, 341, 342, 343, 344, 345, 346, 347, 348, 349,
            508, 509, 510, 3764, 3765, 3766, 3864, 3865);
    public static final Set<Integer> INITIAL = new TreeSet<>(INITIAL_LIST);
    public static final Set<Integer> DERIVED = Set.of(CUI_XIN_DERIVED, LI_SHI_DERIVED);
    public static final Set<Integer> ALL = buildAll();

    private ShenFourSkillIds() {
    }

    private static Set<Integer> buildAll() {
        Set<Integer> s = new TreeSet<>(INITIAL);
        s.addAll(DERIVED);
        return java.util.Collections.unmodifiableSet(s);
    }

    public static boolean containsInitial(int skillId) {
        return INITIAL.contains(skillId);
    }
}
