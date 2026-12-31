package com.sgsreplica.core.m11;

import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** M11-3a 皮肤与骨骼动画全量状态：官方 6 档品质、原皮/已拥有切换、动态水晶与主题切换，入 stateTrace()。 */
public final class M11SkinState {
    public static final String ORIGINAL_SKIN = "ORIGINAL";
    public static final String BASELINE_THEME = "fuqinyizhou-hall-default";
    public static final String NEW_VISUAL_THEME = "m11-sanguo-gold-v1";

    /** 官方品质分级（普通/稀有/史诗/传说/限定/限定动态）。 */
    public enum SkinGrade {
        COMMON("普通"), RARE("稀有"), EPIC("史诗"), LEGEND("传说"),
        LIMIT("限定"), LIMIT_DYNAMIC("限定动态");

        private final String label;

        SkinGrade(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public long seed;
    public int dayIndex;
    public boolean skipDrawAnim;
    public int dynamicCrystal;
    public String activeThemeId = BASELINE_THEME;
    public String lastAction = "INIT";

    public final TreeSet<String> ownedSkins = new TreeSet<>();
    public final TreeSet<String> freeUseSkins = new TreeSet<>();
    public final TreeSet<String> equippedAnimAssets = new TreeSet<>();
    public final Map<Integer, String> selectedSkinByGeneral = new TreeMap<>();
    public final Map<String, String> skinGrades = new TreeMap<>();

    public M11SkinState(long seed, int dayIndex) {
        this.seed = seed;
        this.dayIndex = dayIndex;
    }

    public String stateTrace() {
        StringBuilder sb = new StringBuilder("M11SKIN|seed=").append(seed)
                .append(",day=").append(dayIndex).append(",skipAnim=").append(skipDrawAnim)
                .append(",crystal=").append(dynamicCrystal)
                .append(",theme=").append(activeThemeId)
                .append(",lastAction=").append(lastAction)
                .append("|owned=").append(ownedSkins)
                .append("|freeUse=").append(freeUseSkins)
                .append("|anim=").append(equippedAnimAssets)
                .append("|selected=").append(selectedSkinByGeneral)
                .append("|grades=").append(skinGrades);
        return sb.toString();
    }
}
