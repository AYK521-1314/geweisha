package com.sgsreplica.core.sgs.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * 玩家座位：座位号、行动索引、身份、体力、手牌、5 个装备槽、独立判定区 judgeArea、技能/状态集合。
 */
public final class Player {
    private final int seatId;
    private final int actionIndex;
    private Identity identity;
    private int hp;
    private int maxHp;
    private final Hero hero;
    private final List<Card> hand = new ArrayList<>();
    private final Map<EquipSlot, Equipment> equipment = new EnumMap<>(EquipSlot.class);
    private final List<Card> judgeArea = new ArrayList<>();
    private final Set<String> skills = new HashSet<>();
    private final Set<String> states = new HashSet<>();
    private final Set<Integer> juZhanTargets = new HashSet<>();
    private final TurnFlags turnFlags = new TurnFlags();
    private boolean dead;
    private boolean hidden;
    private boolean empty;
    private boolean gdt1;
    private boolean chained;
    private boolean faceDown;
    private int flipCount;
    private final Map<String, Integer> marks = new TreeMap<>();
    private final List<Card> outsideCards = new ArrayList<>();
    private final List<Card> extraWeapons = new ArrayList<>();
    private final Map<Integer, List<Card>> outsideBySkill = new TreeMap<>();
    private final Set<Integer> faceDownOutsideGroups = new TreeSet<>();
    private final Map<Integer, String> timedSkillExpiries = new TreeMap<>();
    private final Set<EquipSlot> abolishedEquipSlots = EnumSet.noneOf(EquipSlot.class);
    private boolean judgeZoneAbolished;
    private final Set<String> turnUsedCardKinds = new TreeSet<>();
    private int turnUsedCardCount;
    private final List<Integer> avatarOwnedGeneralIds = new ArrayList<>();
    private final List<Integer> avatarRemainingPool = new ArrayList<>();
    private Integer genderOverride;
    private Integer countryOverride;
    private int avatarRevealedGeneralId;
    private int avatarRevealedSkillId;
    private final List<Integer> activeGeneralSkillIds;

    public Player(int seatId, int actionIndex, Hero hero, int maxHp) {
        this.seatId = seatId;
        this.actionIndex = actionIndex;
        this.hero = hero;
        this.maxHp = maxHp;
        this.hp = maxHp;
        this.activeGeneralSkillIds = new ArrayList<>(hero != null ? hero.getSkillIds() : List.of());
    }

    /** 当前武将牌是否背面朝上（翻面状态，独立于横置 chained）。 */
    public boolean isFaceDown() {
        return faceDown;
    }

    public void setFaceDown(boolean faceDown) {
        this.faceDown = faceDown;
    }

    public int getFlipCount() {
        return flipCount;
    }

    public void incFlipCount() {
        this.flipCount++;
    }

    /** 当前有效武将技能 ID 列表（觉醒/缠怨等改变技能列表时同步更新；初始等于 hero.skillIds）。 */
    public List<Integer> getActiveGeneralSkillIds() {
        return activeGeneralSkillIds;
    }

    /** 武将牌上的标记牌（如周泰“创”牌），不属于手牌/装备/判定区。 */
    public List<Card> getOutsideCards() {
        return outsideCards;
    }

    /** 加入按技能分组的外挂牌（同步并入总 outsideCards 供既有创/牌堆守恒统计读取）。 */
    public void addOutsideCard(int skillGroupId, Card card) {
        if (card == null) {
            return;
        }
        if (outsideCards.stream().noneMatch(c -> c.getUid() == card.getUid())) {
            outsideCards.add(card);
        }
        List<Card> group = outsideBySkill.computeIfAbsent(skillGroupId, k -> new ArrayList<>());
        if (group.stream().noneMatch(c -> c.getUid() == card.getUid())) {
            group.add(card);
        }
    }

    public List<Card> getOutsideCardsForSkill(int skillGroupId) {
        return List.copyOf(outsideBySkill.getOrDefault(skillGroupId, List.of()));
    }

    public boolean removeOutsideCard(int skillGroupId, Card card) {
        if (card == null) {
            return false;
        }
        List<Card> group = outsideBySkill.get(skillGroupId);
        boolean removed = group != null && group.removeIf(c -> c.getUid() == card.getUid());
        if (group != null && group.isEmpty()) {
            outsideBySkill.remove(skillGroupId);
            faceDownOutsideGroups.remove(skillGroupId);
        }
        outsideCards.removeIf(c -> c.getUid() == card.getUid());
        return removed;
    }

    public void removeOutsideCardAnyGroup(Card card) {
        if (card == null) {
            return;
        }
        for (Integer g : new ArrayList<>(outsideBySkill.keySet())) {
            removeOutsideCard(g, card);
        }
        outsideCards.removeIf(c -> c.getUid() == card.getUid());
    }

    /** 额外援外武器栏中的武器牌（337/338 神典韦；离开即销毁，不进弃牌堆）。 */
    public List<Card> getExtraWeapons() {
        return extraWeapons;
    }

    /** 设置外挂牌组是否背面朝上（七星【星】；状态进 toTraceString 的 :outFd=）。 */
    public void setOutsideGroupFaceDown(int skillGroupId, boolean faceDown) {
        if (faceDown) {
            faceDownOutsideGroups.add(skillGroupId);
        } else {
            faceDownOutsideGroups.remove(skillGroupId);
        }
    }

    public boolean isOutsideGroupFaceDown(int skillGroupId) {
        return faceDownOutsideGroups.contains(skillGroupId);
    }

    public List<Card> removeOutsideGroup(int skillGroupId) {
        List<Card> group = outsideBySkill.remove(skillGroupId);
        faceDownOutsideGroups.remove(skillGroupId);
        if (group == null || group.isEmpty()) {
            return List.of();
        }
        List<Card> copy = new ArrayList<>(group);
        for (Card c : copy) {
            outsideCards.removeIf(x -> x.getUid() == c.getUid());
        }
        return copy;
    }

    public Map<Integer, String> getTimedSkillExpiries() {
        return timedSkillExpiries;
    }

    /** 已废除装备栏（按 EquipSlot 枚举序），废除后任何装备置入路径均须拒绝。 */
    public Set<EquipSlot> getAbolishedEquipSlots() {
        return Collections.unmodifiableSet(abolishedEquipSlots);
    }

    public boolean isEquipSlotAbolished(EquipSlot slot) {
        return slot != null && abolishedEquipSlots.contains(slot);
    }

    public void abolishEquipSlot(EquipSlot slot) {
        if (slot != null) {
            abolishedEquipSlots.add(slot);
        }
    }

    public void restoreEquipSlot(EquipSlot slot) {
        if (slot != null) {
            abolishedEquipSlots.remove(slot);
        }
    }

    /** 四类装备区域（武器/防具/坐骑/宝物）是否全部废除；坐骑按 -1/+1 两槽同时计。 */
    public boolean isEquipZoneFullyAbolished() {
        return abolishedEquipSlots.containsAll(EnumSet.allOf(EquipSlot.class));
    }

    public boolean isJudgeZoneAbolished() {
        return judgeZoneAbolished;
    }

    public void setJudgeZoneAbolished(boolean abolished) {
        this.judgeZoneAbolished = abolished;
    }

    /** 本回合已使用牌的类别集合（BASIC/TRICK/EQUIP）与张数，仅非默认时进 trace。 */
    public Set<String> getTurnUsedCardKinds() {
        return Collections.unmodifiableSet(turnUsedCardKinds);
    }

    public int getTurnUsedCardCount() {
        return turnUsedCardCount;
    }

    public void recordTurnUsedCard(String kind) {
        turnUsedCardCount++;
        if (kind != null && !kind.isEmpty()) {
            turnUsedCardKinds.add(kind);
        }
    }

    public void clearTurnUsedCardStats() {
        turnUsedCardCount = 0;
        turnUsedCardKinds.clear();
    }

    public void setGenderCountryOverride(int gender, int country) {
        this.genderOverride = gender;
        this.countryOverride = country;
    }

    public void clearGenderCountryOverride() {
        this.genderOverride = null;
        this.countryOverride = null;
    }

    public List<Integer> getAvatarOwnedGeneralIds() {
        return avatarOwnedGeneralIds;
    }

    public List<Integer> getAvatarRemainingPool() {
        return avatarRemainingPool;
    }

    public int getAvatarRevealedGeneralId() {
        return avatarRevealedGeneralId;
    }

    public void setAvatarRevealedGeneralId(int avatarRevealedGeneralId) {
        this.avatarRevealedGeneralId = avatarRevealedGeneralId;
    }

    public int getAvatarRevealedSkillId() {
        return avatarRevealedSkillId;
    }

    public void setAvatarRevealedSkillId(int avatarRevealedSkillId) {
        this.avatarRevealedSkillId = avatarRevealedSkillId;
    }

    public Map<String, Integer> getMarks() {
        return java.util.Collections.unmodifiableMap(marks);
    }

    public int getMark(String key) {
        return marks.getOrDefault(key, 0);
    }

    /** 增减标记数量，最低截断为 0（归零移除键）。 */
    public int addMark(String key, int delta) {
        return setMark(key, getMark(key) + delta);
    }

    public int setMark(String key, int value) {
        int v = Math.max(0, value);
        if (v == 0) {
            marks.remove(key);
        } else {
            marks.put(key, v);
        }
        return v;
    }

    public void removeMark(String key) {
        marks.remove(key);
    }

    public int getSeatId() {
        return seatId;
    }

    public int getActionIndex() {
        return actionIndex;
    }

    public Identity getIdentity() {
        return identity;
    }

    public void setIdentity(Identity identity) {
        this.identity = identity;
    }

    public int getHp() {
        return hp;
    }

    public void setHp(int hp) {
        this.hp = hp;
    }

    public int getMaxHp() {
        return maxHp;
    }

    public void setMaxHp(int maxHp) {
        if (maxHp <= 0) {
            throw new IllegalArgumentException("体力上限必须为正数");
        }
        this.maxHp = maxHp;
    }

    public Hero getHero() {
        return hero;
    }

    /** 武将性别（datapack gender：1男、2女），供雌雄双股剑等判断。 */
    public int getGender() {
        return genderOverride != null ? genderOverride : (hero != null ? hero.getGender() : 1);
    }

    /** 武将势力编码（1魏2蜀3吴4群；0 表示未指定；左慈化身覆盖优先于武将牌原势力）。 */
    public int getCountry() {
        return countryOverride != null ? countryOverride : (hero != null ? hero.getCountry() : 0);
    }

    public List<Card> getHand() {
        return hand;
    }

    public List<Card> getJudgeArea() {
        return judgeArea;
    }

    /** 返回 5 个装备槽只读视图；判定区绝不在其中。 */
    public Map<EquipSlot, Equipment> getEquipmentSlots() {
        return java.util.Collections.unmodifiableMap(equipment);
    }

    public int getEquipmentCount() {
        return equipment.size();
    }

    public Optional<Equipment> getEquipment(EquipSlot slot) {
        return Optional.ofNullable(equipment.get(slot));
    }

    /** 穿上/替换装备到对应槽位，返回被替换下来的旧装备（若有）。 */
    public Optional<Equipment> equip(Equipment item) {
        if (item == null) {
            throw new IllegalArgumentException("装备不能为空");
        }
        Equipment prev = equipment.put(item.getSlot(), item);
        hand.remove(item.getCard());
        return Optional.ofNullable(prev);
    }

    public Optional<Equipment> equip(Card card, EquipSlot slot, int attackRange) {
        return equip(new Equipment(card, slot, attackRange, 0, 0));
    }

    /** 卸下指定槽位装备，返回卸下的装备（宝物槽空时返回 Optional.empty()）。 */
    public Optional<Equipment> unequip(EquipSlot slot) {
        return Optional.ofNullable(equipment.remove(slot));
    }

    /** 攻击范围：有武器取武器 attackRange，无武器默认 1。 */
    public int getAttackRange() {
        Equipment w = equipment.get(EquipSlot.WEAPON);
        return w != null ? w.getAttackRange() : 1;
    }

    /** 进攻距离修正（对应 -1 马等 countRange type=2）。 */
    public int getAttackDistance() {
        int sum = 0;
        for (Equipment e : equipment.values()) {
            sum += e.getAttackDistance();
        }
        return sum;
    }

    /** 防御距离修正（对应 +1 马等 countRange type=3）。 */
    public int getDefenseDistance() {
        int sum = 0;
        for (Equipment e : equipment.values()) {
            sum += e.getDefenseDistance();
        }
        return sum;
    }

    public Set<String> getSkills() {
        return skills;
    }

    public Set<String> getStates() {
        return states;
    }

    public Set<Integer> getJuZhanTargets() {
        return juZhanTargets;
    }

    public TurnFlags getTurnFlags() {
        return turnFlags;
    }

    public boolean isDead() {
        return dead;
    }

    public void setDead(boolean dead) {
        this.dead = dead;
    }

    public boolean isHidden() {
        return hidden;
    }

    public void setHidden(boolean hidden) {
        this.hidden = hidden;
    }

    public boolean isEmpty() {
        return empty;
    }

    public void setEmpty(boolean empty) {
        this.empty = empty;
    }

    public boolean isGdt1() {
        return gdt1;
    }

    public void setGdt1(boolean gdt1) {
        this.gdt1 = gdt1;
    }

    public boolean isChained() {
        return chained;
    }

    public void setChained(boolean chained) {
        this.chained = chained;
    }

    /** 座位槽有效判定（R01）：存在且未死亡、非空、未隐藏。 */
    public boolean isSlotActive() {
        return !dead && !empty && !hidden;
    }

    /** 可出座位（R08 的 getCanUseSeats 参考）：存活、非空、未隐藏。 */
    public boolean isCanUseSeat() {
        return isSlotActive();
    }

    public boolean hasSkill(String skillKey) {
        return skills.contains(skillKey);
    }

    public boolean hasState(String stateKey) {
        return states.contains(stateKey);
    }

    public boolean hasJuZhanTarget(int selfSeatId) {
        return juZhanTargets.contains(selfSeatId);
    }

    /** 确定性摘要（用于一致性比对）。 */
    public String toTraceString() {
        StringBuilder sb = new StringBuilder();
        sb.append(seatId).append('@').append(actionIndex).append(':').append(identity)
                .append(':').append(hp).append('/').append(maxHp).append(":dead=").append(dead)
                .append(":hand=").append(hand.stream().map(Card::toTraceString).sorted().toList())
                .append(":judge=").append(judgeArea.stream().map(Card::toTraceString).toList())
                .append(":chained=").append(chained);
        if (faceDown || flipCount > 0) {
            sb.append(":fd=").append(faceDown).append(":fc=").append(flipCount);
        }
        if (!extraWeapons.isEmpty()) {
            sb.append(":xwp=").append(extraWeapons.stream().map(Card::toTraceString).sorted().toList());
        }
        if (!marks.isEmpty()) {
            sb.append(":marks=").append(marks);
        }
        if (!outsideCards.isEmpty()) {
            sb.append(":out=").append(outsideCards.stream().map(Card::toTraceString).sorted().toList());
        }
        if (!outsideBySkill.isEmpty()) {
            TreeMap<Integer, String> groups = new TreeMap<>();
            for (Map.Entry<Integer, List<Card>> en : outsideBySkill.entrySet()) {
                groups.put(en.getKey(), en.getValue().stream().map(c -> String.valueOf(c.getUid()))
                        .sorted().reduce((a, b) -> a + "," + b).orElse(""));
            }
            sb.append(":og=").append(groups);
        }
        if (!faceDownOutsideGroups.isEmpty()) {
            sb.append(":outFd=").append(new TreeSet<>(faceDownOutsideGroups));
        }
        if (genderOverride != null || countryOverride != null) {
            sb.append(":gc=").append(getGender()).append(',').append(getCountry());
        }
        if (!timedSkillExpiries.isEmpty()) {
            sb.append(":texp=").append(timedSkillExpiries);
        }
        if (!abolishedEquipSlots.isEmpty()) {
            sb.append(":ab=").append(abolishedEquipSlots.stream().map(Enum::name).toList());
        }
        if (judgeZoneAbolished) {
            sb.append(":ja=true");
        }
        if (turnUsedCardCount > 0 || !turnUsedCardKinds.isEmpty()) {
            sb.append(":uc=").append(turnUsedCardCount).append(':').append(turnUsedCardKinds);
        }
        if (avatarRevealedGeneralId > 0 || avatarRevealedSkillId > 0 || !avatarOwnedGeneralIds.isEmpty()) {
            sb.append(":hs=").append(avatarRevealedGeneralId).append(',').append(avatarRevealedSkillId)
                    .append(":o=").append(avatarOwnedGeneralIds).append(":p=").append(avatarRemainingPool);
        }
        return sb.toString();
    }
}
