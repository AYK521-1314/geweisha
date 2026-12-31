package com.sgsreplica.core.m7;

import com.sgsreplica.core.m5.M52LotteryState;
import com.sgsreplica.core.m5.M5ShopState;

/** M7 与 M5-2/M5-3 假道具/假货币接口直接桥接（共享底层 Map 引用，不返工、不复制隔离）。 */
public final class SpiritM5Bridge {
    private SpiritM5Bridge() {}

    /** 直接以 M5-2 抽奖状态 items Map 作为 M7 共享道具仓库（同一引用双向可见）。 */
    public static SpiritState fromM52(M52LotteryState m52) {
        SpiritState st = new SpiritState(m52.seed, m52.dayIndex, m52.items);
        st.yuanbao = m52.yuanbao;
        return st;
    }

    public static void syncYuanbaoFromM52(SpiritState st, M52LotteryState m52) {
        st.yuanbao = m52.yuanbao;
    }

    public static void syncYuanbaoToM52(SpiritState st, M52LotteryState m52) {
        m52.yuanbao = st.yuanbao;
    }

    /** 直接以 M5-3 商城状态 items Map 作为共享道具仓库，并同步元宝余额引用。 */
    public static SpiritState fromM53(M5ShopState shop) {
        SpiritState st = new SpiritState(shop.seed, shop.dayIndex, shop.items);
        st.yuanbao = shop.yuanbao;
        return st;
    }

    public static void syncYuanbaoToM53(SpiritState st, M5ShopState shop) {
        shop.yuanbao = st.yuanbao;
    }

    /** 如意签大奖发放 S 级将灵转生丹（本地映射高级转生丹 700034 + 转生丹 700026 组合）与 B 级将灵福袋（201236）。 */
    public static void grantRuyiSignGrandPrize(SpiritState st) {
        st.addItem(SpiritConfig.itemKey(SpiritConfig.ID_TURNSHENG_DAN), 1);
        st.addItem(SpiritConfig.itemKey(SpiritConfig.ID_HIGH_TURNSHENG_DAN), 1);
        st.addItem(SpiritConfig.itemKey(SpiritConfig.ID_B_FORTUNE_BAG), 1);
    }

    /** M5-3 战令/月卡兑换清单发放唤灵宝箱、灵韵与进化灵石（纯假道具，无真实支付）。 */
    public static void grantBattlePassSpiritBundle(SpiritState st, int bundleCount) {
        for (int i = 0; i < bundleCount; i++) {
            st.addItem(SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX), 1);
            st.addItem(SpiritConfig.itemKey(SpiritConfig.ID_LINGYUN), 100);
            st.addItem(SpiritConfig.itemKey(SpiritConfig.ID_EVOLVE_STONE), 1);
        }
    }
}
