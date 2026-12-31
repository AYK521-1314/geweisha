package com.sgsreplica.core.sgs.resolution;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.skill.DamageContext;

/**
 * 伤害后技能触发子帧：入栈顺序在 DyingFrame 之前压入（栈顶后压 Dying），从而保证濒死求桃结束后才触发 DAMAGE_AFTER。
 */
public final class DamageAfterFrame extends AbstractResolutionFrame {
    private final DamageContext damage;
    private boolean fired;

    public DamageAfterFrame(DamageContext damage) {
        this.damage = damage;
    }

    @Override
    public String frameKind() {
        return "DamageAfter";
    }

    @Override
    public boolean step(GameEngine engine) {
        if (!fired) {
            fired = true;
            engine.fireDamageAfter(damage);
        }
        return true;
    }
}
