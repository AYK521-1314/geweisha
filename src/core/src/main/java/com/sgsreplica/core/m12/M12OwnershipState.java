package com.sgsreplica.core.m12;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * M12-2 拥有权与卡池全量状态：实现 ≠ 解锁。
 *
 * <p>379 将规则数据全部保留为可抽取卡池，本类只记录已拥有/临时试用/限免/会员试用集合；
 * 身份、2v2、排位仅允许已拥有出战，练习可临时试用并标「练习试用」；
 * 等级限免池与会员试用永不写入 ownedGenerals。全部可持久字段纳入 stateTrace()。
 */
public final class M12OwnershipState {
    public static final String MODE_IDENTITY = "身份";
    public static final String MODE_2V2 = "2v2";
    public static final String MODE_RANK = "排位";
    public static final String MODE_PRACTICE = "练习";

    public static final String LABEL_OWNED = "已拥有";
    public static final String LABEL_LOCKED = "未拥有";
    public static final String LABEL_TRIAL = "练习试用";
    public static final String LABEL_LEVEL_FREE = "等级限免";
    public static final String LABEL_MEMBER_TRIAL = "会员试用";

    public static final Set<String> STRICT_MODES = Set.of(MODE_IDENTITY, MODE_2V2, MODE_RANK);

    /** 官方口径：等级 15/35/45/60/75/90 解锁当月限免武将池；此处 cid 映射为本地仿真数值。 */
    public static final Map<Integer, List<Integer>> LEVEL_FREE_POOL = new TreeMap<>();

    static {
        LEVEL_FREE_POOL.put(15, List.of(5, 25));
        LEVEL_FREE_POOL.put(35, List.of(2, 3));
        LEVEL_FREE_POOL.put(45, List.of(1682));
        LEVEL_FREE_POOL.put(60, List.of(209));
        LEVEL_FREE_POOL.put(75, List.of(6, 27));
        LEVEL_FREE_POOL.put(90, List.of(1682, 209));
    }

    public long seed;
    public int dayIndex;
    public int playerLevel = 35;
    public boolean memberActive;
    public int memberSinceDay = -1;
    public int memberLoginDays;
    public int lastMemberLoginDay = -1;
    public String lastAction = "INIT";

    public final TreeSet<Integer> ownedGenerals = new TreeSet<>();
    public final TreeSet<Integer> trialGenerals = new TreeSet<>();
    public final TreeSet<Integer> levelFreeGenerals = new TreeSet<>();
    public final TreeSet<Integer> memberTrialGenerals = new TreeSet<>();

    public M12OwnershipState(long seed, int dayIndex) {
        this.seed = seed;
        this.dayIndex = dayIndex;
        syncLevelFree();
    }

    /** 按当前等级重算等级限免池（可试用但不入 ownedGenerals）。 */
    public void syncLevelFree() {
        levelFreeGenerals.clear();
        for (Map.Entry<Integer, List<Integer>> e : LEVEL_FREE_POOL.entrySet()) {
            if (playerLevel >= e.getKey()) {
                levelFreeGenerals.addAll(e.getValue());
            }
        }
    }

    public boolean setPlayerLevel(int level) {
        if (level < 1 || level == playerLevel) {
            return false;
        }
        playerLevel = level;
        syncLevelFree();
        lastAction = "m12_level_" + level;
        return true;
    }

    public boolean activateMember(int today, long voucherCost,
                                  com.sgsreplica.core.m8.VoucherEconomy wallet) {
        if (memberActive || voucherCost <= 0 || !wallet.spend(voucherCost, "商城", "永久会员本地仿真")) {
            return false;
        }
        memberActive = true;
        memberSinceDay = today;
        memberTrialGenerals.addAll(LEVEL_FREE_POOL.get(90));
        lastAction = "m12_member_active_" + today;
        return true;
    }

    /** 会员累计登录：3/5 天领招募令/稀有将印宝箱，由上层发放道具；限免试用不计拥有。 */
    public boolean recordMemberLogin(int today) {
        if (!memberActive || lastMemberLoginDay == today) {
            return false;
        }
        lastMemberLoginDay = today;
        memberLoginDays++;
        lastAction = "m12_member_login_" + memberLoginDays;
        return true;
    }

    public boolean grantOwned(int cid) {
        boolean added = ownedGenerals.add(cid);
        trialGenerals.remove(cid);
        if (added) {
            lastAction = "m12_owned_" + cid;
        }
        return added;
    }

    public int grantOwnedAll(Collection<Integer> cids) {
        int added = 0;
        for (int cid : cids) {
            if (grantOwned(cid)) {
                added++;
            }
        }
        return added;
    }

    public boolean addTrial(int cid) {
        if (owns(cid) || !canTrial(cid)) {
            return false;
        }
        boolean added = trialGenerals.add(cid);
        if (added) {
            lastAction = "m12_trial_" + cid;
        }
        return added;
    }

    public boolean canTrial(int cid) {
        return true;
    }

    public void clearTrial() {
        trialGenerals.clear();
        lastAction = "m12_trial_cleared";
    }

    public boolean owns(int cid) {
        return ownedGenerals.contains(cid);
    }

    public boolean canDeploy(int cid, String mode) {
        if (STRICT_MODES.contains(mode)) {
            return owns(cid);
        }
        if (MODE_PRACTICE.equals(mode)) {
            return owns(cid) || trialGenerals.contains(cid)
                    || levelFreeGenerals.contains(cid) || memberTrialGenerals.contains(cid);
        }
        return false;
    }

    /** 网格两态与来源标签：已拥有/未拥有；练习模式下可试用的另标练习试用/等级限免/会员试用。 */
    public String deployLabel(int cid, String mode) {
        if (owns(cid)) {
            return LABEL_OWNED;
        }
        if (MODE_PRACTICE.equals(mode)) {
            if (trialGenerals.contains(cid)) {
                return LABEL_TRIAL;
            }
            if (levelFreeGenerals.contains(cid)) {
                return LABEL_LEVEL_FREE;
            }
            if (memberTrialGenerals.contains(cid)) {
                return LABEL_MEMBER_TRIAL;
            }
        }
        return LABEL_LOCKED;
    }

    public List<Integer> ownedSnapshot() {
        return new ArrayList<>(ownedGenerals);
    }

    public String stateTrace() {
        StringBuilder sb = new StringBuilder("M12OWN|seed=").append(seed)
                .append(",day=").append(dayIndex).append(",level=").append(playerLevel)
                .append(",member=").append(memberActive).append(",memberSince=").append(memberSinceDay)
                .append(",memberLoginDays=").append(memberLoginDays)
                .append(",lastMemberLogin=").append(lastMemberLoginDay)
                .append(",lastAction=").append(lastAction)
                .append("|owned=").append(ownedGenerals)
                .append("|trial=").append(trialGenerals)
                .append("|levelFree=").append(levelFreeGenerals)
                .append("|memberTrial=").append(memberTrialGenerals);
        return sb.toString();
    }
}
