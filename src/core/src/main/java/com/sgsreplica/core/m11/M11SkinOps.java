package com.sgsreplica.core.m11;

import com.sgsreplica.core.extpack.M11UiTheme;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * M11-3a/M11-5 皮肤切换与 Spine(.skel/.atlas) + Laya(.sk) 双格式骨骼动画资源校验。
 *
 * <p>纯 Java 校验，不依赖 LibGDX；联动皮肤标记「免费使用、随时切回原皮」，
 * 主题通过 M6 UiThemePack 切换，回归用基线主题、自用线默认新视觉主题。
 */
public final class M11SkinOps {
    private static final Set<String> SPINE_EXT = Set.of(".skel", ".atlas");
    private static final String LAYA_EXT = ".sk";

    public final M11SkinState state;

    public M11SkinOps(M11SkinState state) {
        this.state = state;
    }

    public void ownSkin(String skinItemId, M11SkinState.SkinGrade grade) {
        if (skinItemId == null || skinItemId.isEmpty() || grade == null) {
            return;
        }
        state.ownedSkins.add(skinItemId);
        state.skinGrades.put(skinItemId, grade.label());
        state.lastAction = "m11_own_skin_" + skinItemId + "_" + grade.label();
    }

    /** 联动皮肤：免费使用、随时切回原皮，不计入 ownedSkins。 */
    public boolean markFreeUse(String skinItemId, M11SkinState.SkinGrade grade) {
        if (skinItemId == null || skinItemId.isEmpty() || grade == null) {
            return false;
        }
        state.freeUseSkins.add(skinItemId);
        state.skinGrades.put(skinItemId, grade.label());
        state.lastAction = "m11_free_skin_" + skinItemId;
        return true;
    }

    public boolean canSwitch(int cid, String skinItemId, String mode) {
        if (M11SkinState.ORIGINAL_SKIN.equals(skinItemId)) {
            return true;
        }
        return state.ownedSkins.contains(skinItemId) || state.freeUseSkins.contains(skinItemId)
                || ("练习".equals(mode) && state.ownedSkins.contains(skinItemId));
    }

    public boolean switchSkin(int cid, String skinItemId, String mode) {
        if (!canSwitch(cid, skinItemId, mode)) {
            return false;
        }
        if (M11SkinState.ORIGINAL_SKIN.equals(skinItemId)) {
            state.selectedSkinByGeneral.remove(cid);
        } else {
            state.selectedSkinByGeneral.put(cid, skinItemId);
        }
        state.lastAction = "m11_switch_" + cid + "_" + skinItemId;
        return true;
    }

    /** 骨骼动画资源校验：Spine 需 .skel 与 .atlas 成对且非空，Laya 需 .sk 非空。 */
    public boolean validateSkeletonAssets(Path root, String basePath, String format) {
        if (root == null || basePath == null || format == null) {
            return false;
        }
        String key = basePath + "|" + format;
        if (state.equippedAnimAssets.contains(key)) {
            return true;
        }
        boolean ok;
        if ("spine".equalsIgnoreCase(format)) {
            ok = nonEmpty(root.resolve(basePath + ".skel"))
                    && nonEmpty(root.resolve(basePath + ".atlas"));
        } else if ("laya".equalsIgnoreCase(format)) {
            ok = nonEmpty(root.resolve(basePath + LAYA_EXT));
        } else {
            ok = false;
        }
        if (ok) {
            state.equippedAnimAssets.add(key);
            state.lastAction = "m11_anim_ok_" + key;
        }
        return ok;
    }

    private static boolean nonEmpty(Path p) {
        if (!Files.isRegularFile(p)) {
            return false;
        }
        try {
            return Files.size(p) > 0;
        } catch (java.io.IOException e) {
            return false;
        }
    }

    /** 动态水晶与「跳过动画」按钮。 */
    public boolean grantDynamicCrystal(int amount) {
        if (amount <= 0) {
            return false;
        }
        state.dynamicCrystal += amount;
        state.lastAction = "m11_crystal_" + amount;
        return true;
    }

    public void setSkipDrawAnim(boolean skip) {
        state.skipDrawAnim = skip;
        state.lastAction = "m11_skip_anim_" + skip;
    }

    /** 回归测试切回基线主题验证 6/6 MAD=0；自用线默认启用新视觉主题。 */
    public void setTheme(boolean baseline) {
        state.activeThemeId = baseline ? M11SkinState.BASELINE_THEME : M11UiTheme.THEME_ID;
        state.lastAction = "m11_theme_" + state.activeThemeId;
    }

    public List<String> equippedAssetsSnapshot() {
        return List.copyOf(state.equippedAnimAssets);
    }
}
