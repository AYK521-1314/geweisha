package com.sgsreplica.core.sgs.skill;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Skill 基类：封装不可变元数据（id、名称、skillId、类型标签、监听时机与微阶段）。
 */
public abstract class AbstractSkill implements Skill {
    private final String id;
    private final String name;
    private final int skillId;
    private final Set<SkillTag> tags;
    private final Set<TriggerTiming> timings;
    private final int microPhase;

    protected AbstractSkill(String id, String name, int skillId, Set<SkillTag> tags,
                            int microPhase, TriggerTiming... timings) {
        this.id = id == null ? "" : id;
        this.name = name == null ? "" : name;
        this.skillId = skillId;
        this.tags = tags == null || tags.isEmpty()
                ? Set.of()
                : Collections.unmodifiableSet(EnumSet.copyOf(tags));
        this.microPhase = microPhase;
        Set<TriggerTiming> timingSet = timings == null || timings.length == 0
                ? new LinkedHashSet<>() : EnumSet.copyOf(Arrays.asList(timings));
        this.timings = Collections.unmodifiableSet(timingSet);
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public int skillId() {
        return skillId;
    }

    @Override
    public Set<SkillTag> tags() {
        return tags;
    }

    @Override
    public Set<TriggerTiming> timings() {
        return timings;
    }

    @Override
    public int microPhase() {
        return microPhase;
    }
}
