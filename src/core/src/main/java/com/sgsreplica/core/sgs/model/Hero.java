package com.sgsreplica.core.sgs.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 武将定义：武将 id、名称、基础体力上限与技能 id 列表。 */
public final class Hero {
    private final int generalId;
    private final String name;
    private final int hpLimit;
    private final List<Integer> skillIds;
    private final int gender;
    private final int country;
    private final int initialHp;

    public Hero(int generalId, String name, int hpLimit, List<Integer> skillIds) {
        this(generalId, name, hpLimit, skillIds, 1, 0);
    }

    /** 带 datapack 性别（1男/2女）与势力编码（1魏2蜀3吴4群）的扩展构造；原 4 参构造默认男性。 */
    public Hero(int generalId, String name, int hpLimit, List<Integer> skillIds, int gender, int country) {
        this(generalId, name, hpLimit, skillIds, gender, country, 0);
    }

    /** 含 datapack InitHP 的扩展构造：initialHp<=0 表示起始体力等于体力上限（含主公加成）。 */
    public Hero(int generalId, String name, int hpLimit, List<Integer> skillIds, int gender, int country,
                int initialHp) {
        if (hpLimit <= 0) {
            throw new IllegalArgumentException("武将体力上限必须为正数");
        }
        this.generalId = generalId;
        this.name = name == null ? "" : name;
        this.hpLimit = hpLimit;
        this.skillIds = Collections.unmodifiableList(new ArrayList<>(skillIds == null ? List.of() : skillIds));
        this.gender = gender;
        this.country = country;
        this.initialHp = Math.max(0, initialHp);
    }

    /** datapack InitHP（0 表示默认满体力开局）。 */
    public int getInitialHp() {
        return initialHp;
    }

    public int getGender() {
        return gender;
    }

    public int getCountry() {
        return country;
    }

    public int getGeneralId() {
        return generalId;
    }

    public String getName() {
        return name;
    }

    public int getHpLimit() {
        return hpLimit;
    }

    public List<Integer> getSkillIds() {
        return skillIds;
    }
}
