package com.sgsreplica.core.sgs.ai;

import com.sgsreplica.core.sgs.model.Hero;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * B2 第 1 包「高山仰止」武将构建与新池（不改 B2-0 的 100 池方法语义）。
 * 王朗 508：客户端运行时 exType=71 高山仰止、魏(country=1)、hp=3、Spell [280,281]。
 * 刘徽 565：character/dianjiang/客户端 exType 均高山仰止、群(country=4)、hp=4、Spell [1986,1987,1988]。
 */
public final class B2Pack1Heroes {
    public static final int WANG_LANG_CID = 508;
    public static final int LIU_HUI_CID = 565;

    private B2Pack1Heroes() {
    }

    public static Hero wangLang() {
        return new Hero(WANG_LANG_CID, "王朗", 3, List.of(280, 281), 1, 1, 0);
    }

    public static Hero liuHui() {
        return new Hero(LIU_HUI_CID, "刘徽", 4, List.of(1986, 1987, 1988), 1, 4, 0);
    }

    /** 当前 B2 联调选将池：B2-0 的 100 池 + 第 1 包 2 将 = 102 池（神典韦/谋黄盖不重复加）。 */
    public static List<Hero> mixedPool102() {
        List<Hero> out = new ArrayList<>(B20Heroes.mixedPool100());
        out.add(wangLang());
        out.add(liuHui());
        return Collections.unmodifiableList(out);
    }
}
