package com.sgsreplica.core.m7;

import java.util.Map;
import java.util.TreeMap;

/** M7-6 吞噬进化（二次确认/防重入）与 M7-7 将灵装备、家园锻造和材料生产设施。 */
public final class SpiritDevourEquipOps {
    public final SpiritState state;
    public final SpiritConfig config;

    public SpiritDevourEquipOps(SpiritState state, SpiritConfig config) {
        this.state = state;
        this.config = config;
    }

    // ================= M7-6 吞噬进化 =================

    /** 预测吞噬结果品质；返回 null 表示材料非法、会重复解锁同一加成或无对应公式。 */
    public SpiritQuality previewDevourQuality(int selfUid, int materialUid) {
        SpiritInstance self = state.findSpirit(selfUid);
        SpiritInstance mat = state.findSpirit(materialUid);
        if (self == null || mat == null || self.uid == mat.uid) return null;
        // 仅 A 级以上（含 A、AA、S 及 S 复合品质）可作材料
        if (mat.baseRate != 'A' && mat.baseRate != 'S') return null;
        return nextQualityAfterDevour(self, mat.baseRate);
    }

    private SpiritQuality nextQualityAfterDevour(SpiritInstance self, char materialBaseRate) {
        boolean giveGameSkill = materialBaseRate == 'A';
        boolean giveCornSkill = materialBaseRate == 'S';
        if (self.baseRate == 'A') {
            if (!giveGameSkill || self.gameSkillExtra) return null;
            return SpiritQuality.AA; // A + A = AA
        }
        if (self.baseRate != 'S') return null;
        if (giveGameSkill && self.gameSkillExtra) return null; // 第二输出技能已解锁，防重复吞噬
        if (giveCornSkill && self.cornSkillExtra) return null; // 灵猎产出加成已解锁，防重复吞噬
        boolean g = self.gameSkillExtra || giveGameSkill;
        boolean c = self.cornSkillExtra || giveCornSkill;
        if (g && c) return SpiritQuality.SSA;
        if (c) return SpiritQuality.SS; // S + S（含 S 吃 SA）只加产出品质，不解锁第二输出技能
        if (g) return SpiritQuality.SA;
        return SpiritQuality.S;
    }

    /** 第一阶段：生成一次性二次确认令牌（纯内存可预览，不扣材料不改品质）。 */
    public String prepareDevour(int selfUid, int materialUid) {
        SpiritQuality after = previewDevourQuality(selfUid, materialUid);
        if (after == null) {
            state.lastDevourSummary = "PREPARE_REJECTED";
            return "";
        }
        String token = "DV" + state.seed + ":" + selfUid + ":" + materialUid + ":" + state.nextInt(1_000_000);
        state.pendingDevourToken = token;
        state.lastDevourSummary = "PREPARED:" + after.label;
        return token;
    }

    /** 第二阶段：confirmed=false 取消不消耗；token 不匹配或重入均拒绝；材料无论几级按 1 级处理、本体等级不变。 */
    public boolean confirmDevour(String token, boolean confirmed) {
        if (state.devourInProgress) return false;
        if (token == null || token.isEmpty() || !token.equals(state.pendingDevourToken)) return false;
        state.pendingDevourToken = "";
        if (!confirmed) {
            state.lastDevourSummary = "CANCELLED";
            state.lastAction = "devour_cancelled_no_consume";
            return false;
        }
        String[] parts = token.split(":");
        int selfUid = Integer.parseInt(parts[1]);
        int matUid = Integer.parseInt(parts[2]);
        SpiritInstance self = state.findSpirit(selfUid);
        SpiritInstance mat = state.findSpirit(matUid);
        SpiritQuality preview = previewDevourQuality(selfUid, matUid);
        if (self == null || mat == null || preview == null) return false;

        state.devourInProgress = true;
        try {
            // 材料装备先脱下归还背包（不丢失装备）
            for (int slot = 1; slot <= 3; slot++) {
                int eqUid = mat.slot(slot);
                if (eqUid != 0) {
                    SpiritEquipment eq = state.findEquip(eqUid);
                    if (eq != null) eq.equippedBy = 0;
                }
            }
            boolean addGame = mat.baseRate == 'A';
            int matOriginalLevel = mat.level;
            state.spirits.remove(mat);
            if (addGame) self.gameSkillExtra = true;
            else self.cornSkillExtra = true;
            // 本体等级不变；材料被吞统一按 1 级折算（materialLevelTreatedAsOneTotal 每吞 1 只恒 +1）
            state.materialLevelTreatedAsOneTotal += 1;
            state.devourCount++;
            if (self.quality() != preview) {
                throw new IllegalStateException("吞噬品质与预览不一致");
            }
            state.lastDevourSummary = "DEVOURED:" + self.baseId + ":" + self.quality().label
                    + ":selfLv=" + self.level + ":matOrigLv=" + matOriginalLevel + ":matAsLv1";
            state.lastAction = "devour_ok_" + self.quality().label;
            return true;
        } finally {
            state.devourInProgress = false;
        }
    }

    /** 【灵猎】解锁状态（神吕蒙 S 级吞噬 S 级材料获得 cornSkillExtra 即解锁 2021 灵猎）。 */
    public boolean isLinglieUnlocked(int spiritUid) {
        SpiritInstance s = state.findSpirit(spiritUid);
        return s != null && s.baseRate == 'S' && s.cornSkillExtra;
    }

    // ================= M7-7 装备与家园锻造 =================

    /** 客户端 OpenSpriteEquipmentSpriteGradeType = SAGTS：拥有 S 或 S 复合评级（S/SA/SS/SSA）将灵解锁装备栏。 */
    public boolean isEquipFeatureUnlocked() {
        for (SpiritInstance s : state.spirits) {
            if (s.isSingleOrCompositeS()) return true;
        }
        return false;
    }

    /** 刷新按熟练度解锁的锻造炉品质（客户端普通/稀有/史诗 IsOpen=BOTYes；传说炉客户端 BOTNo 默认未开放）。 */
    public void refreshFurnaceUnlock() {
        int best = 1;
        for (SpiritConfig.ForgeRule r : SpiritConfig.FORGE_RULES) {
            boolean open = r.openInClient() || (r.quality() == 4 && config.boolParam("forgeLegendOverrideOpen"));
            if (open && state.forgeProficiency >= r.unlockProficiency()) {
                best = Math.max(best, r.quality());
            }
        }
        state.maxUnlockedForgeQuality = best;
    }

    /** 锻造装备：消耗铁矿/布匹/玉石，暴击值满必出更高品质，普通炉权重走客户端配置，属性与词条数值本地仿真。 */
    public int forgeEquipment(int furnaceQuality, int equipType) {
        if (equipType < 1 || equipType > 3) return 0;
        refreshFurnaceUnlock();
        SpiritConfig.ForgeRule rule = SpiritConfig.forgeRule(furnaceQuality);
        boolean open = rule.openInClient() || (rule.quality() == 4 && config.boolParam("forgeLegendOverrideOpen"));
        if (!open || furnaceQuality > state.maxUnlockedForgeQuality) {
            state.lastAction = "forge_rejected_furnace_locked_" + furnaceQuality;
            return 0;
        }
        int matEach = rule.materialCostEach();
        String ik = SpiritConfig.itemKey(SpiritConfig.ID_IRON);
        String ck = SpiritConfig.itemKey(SpiritConfig.ID_CLOTH);
        String jk = SpiritConfig.itemKey(SpiritConfig.ID_JADE);
        if (state.itemCount(ik) < matEach || state.itemCount(ck) < matEach || state.itemCount(jk) < matEach) {
            return 0;
        }
        state.addItem(ik, -matEach);
        state.addItem(ck, -matEach);
        state.addItem(jk, -matEach);

        int outQuality;
        if (rule.critMax() > 0 && state.forgeCriticalValue >= rule.critMax()) {
            outQuality = rule.critTargetQuality();
            state.forgeCriticalValue -= rule.critMax();
            state.criticalHits++;
            state.lastAction = "forge_critical_hit_q" + outQuality;
        } else {
            int roll = state.nextInt(rule.commonAWeight() + rule.commonBWeight());
            outQuality = roll < rule.commonAWeight() ? rule.quality()
                    : (rule.commonBWeight() > 0 ? rule.critTargetQuality() : rule.quality());
            state.lastAction = "forge_normal_q" + outQuality;
        }
        int basePower = outQuality * 30 + equipType * 10; // 本地仿真基础属性数值
        SpiritEquipment eq = new SpiritEquipment(state.nextEquipUid++, equipType, outQuality, basePower);
        int affixCount = SpiritConfig.AFFIX_COUNT.getOrDefault(outQuality, 0); // 客户端词条数配置
        for (int i = 0; i < affixCount; i++) {
            int attrType = 1 + state.nextInt(3); // 1 攻击 / 2 防御 / 3 生命（本地仿真词条池）
            int val = outQuality * 5 + state.nextInt(8); // 本地仿真词条数值
            eq.affixes.add(attrType + ":" + val);
        }
        state.equips.add(eq);
        state.totalForged++;
        state.forgeProficiency += 25; // 本地仿真熟练度增量（阈值 100/500 为客户端原值）
        refreshFurnaceUnlock();
        return eq.equipUid;
    }

    /** 分解装备：加暴击值（客户端分解暴击配置 普通2/稀有5/史诗20/传说50）；已穿戴先自动卸下。 */
    public boolean decomposeEquipment(int equipUid) {
        SpiritEquipment eq = state.findEquip(equipUid);
        if (eq == null) return false;
        if (eq.equippedBy != 0) {
            SpiritInstance owner = state.findSpirit(eq.equippedBy);
            if (owner != null) owner.equipSlots.remove(eq.type);
            eq.equippedBy = 0;
        }
        state.equips.remove(eq);
        int addCrit = SpiritConfig.DECOMPOSE_CRIT.getOrDefault(eq.quality, 2);
        state.forgeCriticalValue += addCrit;
        state.totalDecomposed++;
        state.lastAction = "decompose_add_crit_" + addCrit;
        return true;
    }

    /** 穿戴：需已拥有 S 级将灵解锁功能、单栏 1 件、同件装备不可被多个将灵重复装备、客户端品质穿戴列表。 */
    public boolean equipOnSpirit(int spiritUid, int equipUid) {
        if (!isEquipFeatureUnlocked()) {
            state.lastAction = "equip_locked_no_S_spirit";
            return false;
        }
        SpiritInstance s = state.findSpirit(spiritUid);
        SpiritEquipment eq = state.findEquip(equipUid);
        if (s == null || eq == null) return false;
        if (eq.equippedBy != 0 && eq.equippedBy != spiritUid) {
            state.lastAction = "equip_rejected_already_worn_by_other";
            return false;
        }
        if (!config.canWearQuality(s.quality(), eq.quality)) {
            state.lastAction = "equip_rejected_quality_threshold_" + s.quality().label + "_" + eq.quality;
            return false;
        }
        // 同将灵同部位换穿：卸下旧件
        int oldUid = s.slot(eq.type);
        if (oldUid != 0 && oldUid != equipUid) {
            SpiritEquipment old = state.findEquip(oldUid);
            if (old != null) old.equippedBy = 0;
        }
        s.equipSlots.put(eq.type, equipUid);
        eq.equippedBy = spiritUid;
        state.lastAction = "equip_worn_slot" + eq.type + "_uid" + equipUid;
        return true;
    }

    public boolean unequipFromSpirit(int spiritUid, int slotId) {
        SpiritInstance s = state.findSpirit(spiritUid);
        if (s == null) return false;
        int oldUid = s.slot(slotId);
        if (oldUid == 0) return false;
        SpiritEquipment old = state.findEquip(oldUid);
        if (old != null) old.equippedBy = 0;
        s.equipSlots.remove(slotId);
        return true;
    }

    /** 出战生效属性汇总：仅统计当前出战将灵身上穿戴的装备（基础属性 + 随机附加属性）。 */
    public Map<String, Integer> activeSpiritBattleBonus() {
        Map<String, Integer> out = new TreeMap<>();
        out.put("power", 0);
        out.put("attack", 0);
        out.put("defense", 0);
        out.put("hp", 0);
        SpiritInstance active = state.findSpirit(state.activeSpiritUid);
        if (active == null) return out;
        for (int slot = 1; slot <= 3; slot++) {
            int eqUid = active.slot(slot);
            if (eqUid == 0) continue;
            SpiritEquipment eq = state.findEquip(eqUid);
            if (eq == null || eq.equippedBy != active.uid) continue;
            out.merge("power", eq.totalPower(), Integer::sum);
            for (String a : eq.affixes) {
                String[] p = a.split(":");
                if (p.length == 2) {
                    String key = switch (p[0]) {
                        case "1" -> "attack";
                        case "2" -> "defense";
                        default -> "hp";
                    };
                    out.merge(key, Integer.parseInt(p[1]), Integer::sum);
                }
            }
        }
        return out;
    }

    /** 家园材料生产设施（客户端解锁门槛 SAGTS；织布机/铁矿/货船对应布匹/铁矿/玉石，产出周期为本地仿真配置）。 */
    public int collectHomeMaterialProduction(long nowMinute) {
        SpiritQuality best = SpiritQuality.E;
        for (SpiritInstance s : state.spirits) {
            if (s.quality().code >= SpiritQuality.S.code && s.quality().clientDefined
                    && s.quality().code > best.code) {
                best = s.quality();
            }
        }
        if (best.code < SpiritQuality.S.code) {
            state.lastAction = "home_prod_locked_need_S";
            return 0;
        }
        long cycleMin = 60L; // 本地仿真生产周期（分钟）
        if (state.homeLastProduceMinute < 0) {
            state.homeLastProduceMinute = nowMinute;
            return 0;
        }
        long rounds = (nowMinute - state.homeLastProduceMinute) / cycleMin;
        if (rounds <= 0) return 0;
        state.homeLastProduceMinute += rounds * cycleMin;
        // 客户端 SpriteHomeProductionBaseConf：S=10、SA=11、SS=14 基础各材料数结构，此处取客户端基准并线性档位映射
        int baseNum = best == SpiritQuality.S ? 10 : best == SpiritQuality.SA ? 11 : best ==
                SpiritQuality.SS ? 14 : 16;
        long totalPerType = Math.min(999, rounds * baseNum);
        state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_IRON), (int) totalPerType);
        state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_CLOTH), (int) totalPerType);
        state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_JADE), (int) totalPerType);
        state.lastAction = "home_prod_collected_rounds_" + rounds;
        return (int) (totalPerType * 3);
    }
}
