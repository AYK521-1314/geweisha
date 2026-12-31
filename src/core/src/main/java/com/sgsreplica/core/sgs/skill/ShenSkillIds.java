package com.sgsreplica.core.sgs.skill;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * B1-3a 经典神将 12 将（cid 201-212）的精确 SpellId 表：
 * 与 datapack app.config.character.json / spell_desc.json 及 Lua SkillId 常量逐项对齐。
 *
 * <p>仅用于纯预检、单测与文档核对；引擎不按 heroId 做分支，技能挂载统一走 GeneralSkillFactory。
 */
public final class ShenSkillIds {
    public static final int WU_SHEN = 3645;
    public static final int WU_HUN = 3646;
    public static final int SHE_LIE = 303;
    public static final int GONG_XIN = 304;
    public static final int QIN_YIN = 305;
    public static final int YE_YAN = 306;
    public static final int QI_XING = 307;
    public static final int KUANG_FENG = 308;
    public static final int DA_WU = 309;
    public static final int GUI_XIN = 310;
    public static final int FEI_YING = 311;
    public static final int KUANG_BAO = 312;
    public static final int WU_MOU = 313;
    public static final int WU_QIAN = 314;
    public static final int SHEN_FEN = 315;
    public static final int JUE_JING = 316;
    public static final int LONG_HUN = 317;
    public static final int REN_JIE = 318;
    public static final int BAI_YIN = 319;
    public static final int LIAN_PO = 320;
    public static final int LONG_NU = 3647;
    public static final int JIE_YING = 3648;
    public static final int JUN_LVE = 174;
    public static final int CUI_KE = 175;
    public static final int ZHAN_HUO = 176;
    public static final int DUO_RUI = 177;
    public static final int ZHI_TI = 178;
    public static final int CU_XI = 3932;
    public static final int PO_XI = 179;
    public static final int JIE_YING_NEW = 180;

    /** 极略派生与界版模拟技能 ID（均按 Lua JiLue.lua 参数映射）。 */
    public static final int JI_LUE = 321;
    public static final int JIE_GUI_CAI = 719;
    public static final int JIE_JI_ZHI = 687;
    public static final int JIE_ZHI_HENG = 689;

    public static final Set<Integer> INITIAL = Collections.unmodifiableSet(new LinkedHashSet<>(java.util.List.of(
            WU_SHEN, WU_HUN, SHE_LIE, GONG_XIN, QIN_YIN, YE_YAN,
            QI_XING, KUANG_FENG, DA_WU, GUI_XIN, FEI_YING,
            KUANG_BAO, WU_MOU, WU_QIAN, SHEN_FEN, JUE_JING, LONG_HUN,
            REN_JIE, BAI_YIN, LIAN_PO, LONG_NU, JIE_YING,
            JUN_LVE, CUI_KE, ZHAN_HUO, DUO_RUI, ZHI_TI, CU_XI, PO_XI, JIE_YING_NEW)));

    public static final Set<Integer> DERIVED = Collections.unmodifiableSet(new LinkedHashSet<>(java.util.List.of(
            JI_LUE, JIE_GUI_CAI, JIE_JI_ZHI, JIE_ZHI_HENG)));

    public static final Set<Integer> ALL = Collections.unmodifiableSet(union());

    private static Set<Integer> union() {
        Set<Integer> out = new LinkedHashSet<>(INITIAL);
        out.addAll(DERIVED);
        return out;
    }

    private ShenSkillIds() {
    }

    public static boolean isInitial(int skillId) {
        return INITIAL.contains(skillId);
    }

    public static boolean contains(int skillId) {
        return ALL.contains(skillId);
    }
}
