package com.sgsreplica.core.sgs.skill;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * 武将技能工厂：按 datapack 基础 SpellId 创建武将技能实例（已注册标准包 26 将共 41 个技能 ID）。
 *
 * <p>工厂只负责把技能挂到 SkillEngine 总线，不在 GameEngine 中产生任何 heroId 分支。
 */
public final class GeneralSkillFactory {
    private static final Map<Integer, Function<Integer, Skill>> FACTORIES = new TreeMap<>();

    static {
        GeneralSkillRegistrar.registerAll();
    }

    private GeneralSkillFactory() {
    }

    public static void register(int skillId, Function<Integer, Skill> factory) {
        FACTORIES.put(skillId, factory);
    }

    public static boolean supports(int skillId) {
        return FACTORIES.containsKey(skillId);
    }

    public static Skill create(int skillId) {
        Function<Integer, Skill> f = FACTORIES.get(skillId);
        return f == null ? null : f.apply(skillId);
    }

    public static Map<Integer, Function<Integer, Skill>> registeredView() {
        return Collections.unmodifiableMap(FACTORIES);
    }
}
