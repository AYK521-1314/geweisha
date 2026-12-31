package com.sgsreplica.core.sgs.session;

import com.sgsreplica.core.sgs.ai.StandardHeroes;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Identity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** M3-3 身份局开局配置：人数（默认 5，可选 4/5/6/8）、种子、选将与真人座位（不可变对象）。 */
public final class MatchSetup {
    public static final int DEFAULT_PLAYER_COUNT = 5;
    public static final long DEFAULT_SEED = 20261228L;

    private final int playerCount;
    private final long seed;
    private final List<Integer> selectedGeneralIds;
    private final int viewerSeatIndex;
    private final boolean hiddenAi;

    public MatchSetup(int playerCount, long seed, List<Integer> selectedGeneralIds,
                      int viewerSeatIndex, boolean hiddenAi) {
        if (playerCount != 4 && playerCount != 5 && playerCount != 6 && playerCount != 8) {
            throw new IllegalArgumentException("身份局支持人数 4/5/6/8，当前: " + playerCount);
        }
        if (viewerSeatIndex < 0 || viewerSeatIndex >= playerCount) {
            throw new IllegalArgumentException("真人座位索引越界: " + viewerSeatIndex);
        }
        this.playerCount = playerCount;
        this.seed = seed;
        this.selectedGeneralIds = selectedGeneralIds == null
                ? List.of() : List.copyOf(new LinkedHashSet<>(selectedGeneralIds));
        this.viewerSeatIndex = viewerSeatIndex;
        this.hiddenAi = hiddenAi;
    }

    public static MatchSetup defaults() {
        return new MatchSetup(DEFAULT_PLAYER_COUNT, DEFAULT_SEED, List.of(), 0, true);
    }

    public MatchSetup withPlayerCount(int count) {
        return new MatchSetup(count, seed, selectedGeneralIds, Math.min(viewerSeatIndex, count - 1), hiddenAi);
    }

    public MatchSetup withSeed(long newSeed) {
        return new MatchSetup(playerCount, newSeed, selectedGeneralIds, viewerSeatIndex, hiddenAi);
    }

    public MatchSetup withSelectedGeneralIds(List<Integer> ids) {
        return new MatchSetup(playerCount, seed, ids, viewerSeatIndex, hiddenAi);
    }

    public MatchSetup withViewerSeatIndex(int idx) {
        return new MatchSetup(playerCount, seed, selectedGeneralIds, idx, hiddenAi);
    }

    public MatchSetup withHiddenAi(boolean hidden) {
        return new MatchSetup(playerCount, seed, selectedGeneralIds, viewerSeatIndex, hidden);
    }

    /** 身份局预设：4 人（1主1忠1反1内）、5 人标准、6 人（1主1忠3反1内）、8 人（1主2忠4反1内）。 */
    public static GameConfig gameConfig(int playerCount, long seed) {
        switch (playerCount) {
            case 4:
                return GameConfig.preset4(seed);
            case 5:
                return GameConfig.standard5(seed);
            case 6:
                return new GameConfig(6, List.of(Identity.LORD, Identity.LOYALIST, Identity.REBEL,
                        Identity.REBEL, Identity.REBEL, Identity.TRAITOR), 4, 1, 2, 1, seed);
            case 8:
                return new GameConfig(8, List.of(Identity.LORD, Identity.LOYALIST, Identity.LOYALIST,
                        Identity.REBEL, Identity.REBEL, Identity.REBEL, Identity.REBEL, Identity.TRAITOR),
                        4, 1, 2, 1, seed);
            default:
                throw new IllegalArgumentException("不支持的身份局人数: " + playerCount);
        }
    }

    /** 选将后开局：保留玩家选将顺序，未选满人数时按种子从标准 26 将余下武将确定性补满。 */
    public static List<Hero> resolveHeroes(List<Integer> pickedGeneralIds, int playerCount, long seed) {
        gameConfig(playerCount, seed);
        List<Hero> pool = StandardHeroes.all();
        // 可上场全池：标准 26 + 风/火/林/山/阴/雷/神 + B2 扩展 379 池（客户端选将统一从这里取）
        List<Hero> lookupPool = playablePool();
        List<Hero> picked = new ArrayList<>();
        Set<Integer> used = new LinkedHashSet<>();
        if (pickedGeneralIds != null) {
            for (Integer id : pickedGeneralIds) {
                if (id == null || !used.add(id) || picked.size() >= playerCount) {
                    continue;
                }
                for (Hero h : lookupPool) {
                    if (h.getGeneralId() == id) {
                        picked.add(h);
                        break;
                    }
                }
            }
        }
        // 先标准 26 将，再用扩展池补满（选将后余位确定性补齐）
        List<Hero> remaining = new ArrayList<>();
        for (Hero h : pool) {
            if (!used.contains(h.getGeneralId())) {
                remaining.add(h);
            }
        }
        Collections.shuffle(remaining, new Random(seed ^ 0x5DEECE66DL));
        List<Hero> extra = new ArrayList<>();
        for (Hero h : lookupPool) {
            if (!used.contains(h.getGeneralId()) && !containsId(remaining, h.getGeneralId())
                    && !containsId(picked, h.getGeneralId())) {
                extra.add(h);
            }
        }
        Collections.shuffle(extra, new Random(seed ^ 0x9E3779B97F4A7C15L));
        for (Hero h : remaining) {
            if (picked.size() >= playerCount) {
                break;
            }
            picked.add(h);
        }
        for (Hero h : extra) {
            if (picked.size() >= playerCount) {
                break;
            }
            picked.add(h);
        }
        if (picked.size() != playerCount) {
            throw new IllegalStateException("可上场武将池不足以填满人数 " + playerCount);
        }
        return picked;
    }

    private static boolean containsId(List<Hero> list, int id) {
        for (Hero h : list) {
            if (h.getGeneralId() == id) {
                return true;
            }
        }
        return false;
    }

    /** 客户端选将 / 图鉴用可上场全池（标准 26 + 风火林山阴雷神 + B2 扩展池，按 generalId 去重）。 */
    public static List<Hero> playablePool() {
        List<Hero> out = new ArrayList<>();
        Set<Integer> seen = new LinkedHashSet<>();
        List<Hero> all = new ArrayList<>();
        all.addAll(StandardHeroes.all());
        all.addAll(com.sgsreplica.core.sgs.ai.FengHuoHeroes.all());
        all.addAll(com.sgsreplica.core.sgs.ai.LinShanHeroes.all());
        all.addAll(com.sgsreplica.core.sgs.ai.YinLeiHeroes.all());
        all.addAll(com.sgsreplica.core.sgs.ai.ShenHeroes.all());
        all.addAll(com.sgsreplica.core.sgs.ai.ShenHeroes.shenWu13());
        all.addAll(com.sgsreplica.core.sgs.ai.B2Pack9Heroes.mixedPool379());
        for (Hero h : all) {
            if (seen.add(h.getGeneralId())) {
                out.add(h);
            }
        }
        return Collections.unmodifiableList(out);
    }

    public int getPlayerCount() {
        return playerCount;
    }

    public long getSeed() {
        return seed;
    }

    public List<Integer> getSelectedGeneralIds() {
        return selectedGeneralIds;
    }

    public int getViewerSeatIndex() {
        return viewerSeatIndex;
    }

    public boolean isHiddenAi() {
        return hiddenAi;
    }
}
