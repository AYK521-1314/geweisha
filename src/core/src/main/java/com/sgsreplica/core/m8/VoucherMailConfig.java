package com.sgsreplica.core.m8;

import com.sgsreplica.core.m7.SpiritConfig;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/** M8 首邮「GM 启航礼」独立配置（与产券配置分离；数量全部标注本地仿真数值）。 */
public final class VoucherMailConfig {
    public static final String DEFAULT_TITLE = "GM 启航礼";
    public static final long DEFAULT_VOUCHER_AMOUNT = 10_000L;

    /** 首邮道具展示名（key 与 M5 道具键或 M7 官方客户端道具 ID 键对齐）。 */
    public static final Map<String, String> ITEM_LABELS = new TreeMap<>();

    static {
        ITEM_LABELS.put("recruit_ticket", "武将招募令");
        ITEM_LABELS.put("skin_pack", "皮肤包");
        ITEM_LABELS.put(SpiritConfig.itemKey(SpiritConfig.ID_LINGYUN), "灵韵");
        ITEM_LABELS.put("rare_seal_box", "稀有将印宝箱");
        ITEM_LABELS.put("silver", "银两");
        ITEM_LABELS.put("hand_luck_card", "手气卡");
        ITEM_LABELS.put("swap_card", "换将卡");
        ITEM_LABELS.put(SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX), "唤灵宝箱");
        ITEM_LABELS.put(SpiritConfig.itemKey(SpiritConfig.ID_TURNSHENG_DAN), "转生丹");
    }

    private final String title;
    private final long voucherAmount;
    private final Map<String, Integer> items;
    private final String sourceTag;

    public VoucherMailConfig() {
        this(DEFAULT_TITLE, DEFAULT_VOUCHER_AMOUNT, defaultItems(),
                "本地仿真数值 / 离线自用线机制（结构参考 x.sanguosha.com 2026 官方公告）");
    }

    public VoucherMailConfig(String title, long voucherAmount, Map<String, Integer> items, String sourceTag) {
        this.title = title;
        this.voucherAmount = voucherAmount;
        this.items = Collections.unmodifiableMap(new LinkedHashMap<>(items));
        this.sourceTag = sourceTag;
    }

    public static Map<String, Integer> defaultItems() {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put("recruit_ticket", 10);
        m.put("skin_pack", 3);
        m.put(SpiritConfig.itemKey(SpiritConfig.ID_LINGYUN), 2_000);
        m.put("rare_seal_box", 1);
        m.put("silver", 200);
        m.put("hand_luck_card", 5);
        m.put("swap_card", 5);
        m.put(SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX), 10);
        m.put(SpiritConfig.itemKey(SpiritConfig.ID_TURNSHENG_DAN), 1);
        return m;
    }

    public String title() {
        return title;
    }

    public long voucherAmount() {
        return voucherAmount;
    }

    public Map<String, Integer> items() {
        return items;
    }

    public String sourceTag() {
        return sourceTag;
    }
}
