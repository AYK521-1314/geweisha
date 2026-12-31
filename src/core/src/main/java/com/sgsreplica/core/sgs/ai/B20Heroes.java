package com.sgsreplica.core.sgs.ai;

import com.sgsreplica.core.sgs.model.Hero;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * B2-0 免费 SSS 双将池扩展：谋黄盖（cid=1682，datapack hp=4 / country=3 吴 / Spell [2758,2759]）。
 * 神典韦 cid=218 已在 99 池，不重复加入；旧 mixedPool99() 原样保留不回改。
 */
public final class B20Heroes {
    public static final int MOU_HUANG_GAI_CID = 1682;
    public static final int SHEN_DIAN_WEI_CID = 218;

    private B20Heroes() {
    }

    public static Hero mouHuangGai() {
        return new Hero(MOU_HUANG_GAI_CID, "谋黄盖", 4, List.of(2758, 2759), 1, 3, 0);
    }

    /** 99 池 + 谋黄盖 = 100 池（神典韦 218 已在 99 池内）。 */
    public static List<Hero> mixedPool100() {
        List<Hero> out = new ArrayList<>(ShenHeroes.mixedPool99());
        out.add(mouHuangGai());
        return Collections.unmodifiableList(out);
    }
}
