package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * 技能注册表：统一管理装备技能与武将/测试注入技能，装备离场自动摘除绑定。
 */
public final class SkillRegistry {
    private final List<SkillBinding> bindings = new ArrayList<>();

    public List<SkillBinding> getBindingsSnapshot() {
        return new ArrayList<>(bindings);
    }

    public SkillBinding register(int ownerSeatId, Skill skill, SkillOrigin origin, EquipSlot slot, int equipCardUid) {
        SkillBinding b = new SkillBinding(skill, ownerSeatId, origin, slot, equipCardUid, new SkillState());
        bindings.add(b);
        return b;
    }

    public boolean unregister(int ownerSeatId, String skillInstanceId) {
        return bindings.removeIf(b -> b.getOwnerSeatId() == ownerSeatId
                && b.getSkill().id().equals(skillInstanceId));
    }

    public void clear() {
        bindings.clear();
    }

    /** 按当前所有座位的 5 装备槽同步装备技能（幂等；相同装备卡保留原 SkillState）。 */
    public void syncEquipmentSkills(GameState state, Function<com.sgsreplica.core.sgs.model.Card, Skill> factory) {
        if (state == null || factory == null) {
            return;
        }
        Map<String, SkillBinding> existingByKey = new HashMap<>();
        for (SkillBinding b : new ArrayList<>(bindings)) {
            if (b.getOrigin() == SkillOrigin.EQUIPMENT) {
                String key = bindingKey(b.getOwnerSeatId(), b.getSlot(), b.getEquipCardUid());
                if (!existingByKey.containsKey(key)) {
                    existingByKey.put(key, b);
                } else {
                    bindings.remove(b);
                }
            }
        }
        Set<String> desiredKeys = new HashSet<>();
        List<SkillBinding> additions = new ArrayList<>();
        for (Player p : state.getSeats()) {
            for (EquipSlot slot : EquipSlot.values()) {
                java.util.Optional<Equipment> eqOpt = p.getEquipment(slot);
                if (eqOpt.isEmpty()) {
                    continue;
                }
                Equipment eq = eqOpt.get();
                String key = bindingKey(p.getSeatId(), slot, eq.getCard().getUid());
                desiredKeys.add(key);
                if (!existingByKey.containsKey(key)) {
                    Skill skill = factory.apply(eq.getCard());
                    if (skill != null) {
                        additions.add(new SkillBinding(skill, p.getSeatId(), SkillOrigin.EQUIPMENT,
                                slot, eq.getCard().getUid(), new SkillState()));
                    }
                }
            }
        }
        bindings.removeIf(b -> b.getOrigin() == SkillOrigin.EQUIPMENT
                && !desiredKeys.contains(bindingKey(b.getOwnerSeatId(), b.getSlot(), b.getEquipCardUid())));
        bindings.addAll(additions);
    }

    private static String bindingKey(int seatId, EquipSlot slot, int cardUid) {
        return seatId + ":" + (slot == null ? "NONE" : slot.name()) + ":" + cardUid;
    }
}
