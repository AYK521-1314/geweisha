package com.sgsreplica.core.m14;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 6.5.2 同步独立补丁层（只读登记，不回改已验收规则语义与旧 traceHash）。
 *
 * <p>来源：2026-12-29《12月30日6.5.2版本停服更新公告》
 * （`docs/realtime_6_5_1/announcements/20261229_6.5.2.txt` 与 `yjcmgg` 103 条公告一致）。
 * 维护窗口 2026-12-30 04:00–09:00；补丁文本逐字对齐公告，规则执行层保持已验收基线不变。
 */
public final class M652SyncPatch {
    public static final String VERSION = "6.5.2";
    public static final String MAINTENANCE_WINDOW = "2026-12-30 04:00-09:00";
    public static final String SOURCE = "x.sanguosha.com/news/20261229_5721_4211.html";

    public static final List<String> NEW_FEATURES = List.of(
            "武将指引：任务界面新增页签，展示当前可获得的未拥有武将及获取进度",
            "谋系列武将攻略：武将攻略界面可查看",
            "冒险场新手教学：基本牌/锦囊牌/装备牌/武将技能四类关卡",
            "限时玩法2v2金豆场：2026-12-30更新后至2027-01-17 23:59:59，金票商城兑换");

    public static final List<String> OPTIMIZATIONS = List.of(
            "一键领取全部已达成奖励", "创建房间禁将新增冥势力页签",
            "双端武将突破当前/默认切换优化", "统一双端动态皮肤形态切换按钮显示",
            "商城荣耀返场底部显示更替时间", "PC排位秀自选赛宝箱已拥有标识",
            "PC牌局技能预览可滑动", "PC发送信件后发件界面立即刷新",
            "双端包裹PVE活动场道具新增使用入口", "自走棋青釭剑移除技能特效提示",
            "双端武将调整页签新增体力变化显示", "手牌超上限显示红色",
            "PC对局详情MVP高光图标更新", "斗地主确定身份后选将显示本场身份及图标");

    public static final Map<String, String> HERO_ADJUSTMENTS = new LinkedHashMap<>();

    static {
        HERO_ADJUSTMENTS.put("1638", "谋陆逊：体力3->4；绽炎3715调整后为恢复所有体力并横置所有对你造成过伤害的角色，"
                + "然后选择任意名横置的其他角色，所选角色同时展示一张手牌，你可弃置相同花色牌并造成1点火焰伤害");
        HERO_ADJUSTMENTS.put("1119", "向宠：睦阵2749调整后为将一种类型的至多三张牌交给一名其他角色(每种类型限一次)，"
                + "选择弃置/获得场上/展示牌堆顶，第三项该角色获得同类型牌、你获得剩余牌");
    }

    private M652SyncPatch() {
    }

    public static boolean isPatchedCid(int cid) {
        return HERO_ADJUSTMENTS.containsKey(String.valueOf(cid));
    }

    /** 独立补丁层的体力调整查询；不改写已验收角色初始数据。 */
    public static int adjustedHp(int cid, int baselineHp) {
        return cid == 1638 ? 4 : baselineHp;
    }

    public static String adjustmentText(int cid) {
        return HERO_ADJUSTMENTS.get(String.valueOf(cid));
    }

    public static String stateTrace() {
        StringBuilder sb = new StringBuilder("M652PATCH|ver=").append(VERSION)
                .append(",window=").append(MAINTENANCE_WINDOW)
                .append(",new=").append(NEW_FEATURES.size())
                .append(",opt=").append(OPTIMIZATIONS.size())
                .append(",heroes=").append(HERO_ADJUSTMENTS.keySet())
                .append(",sha256=").append(patchHash());
        return sb.toString();
    }

    public static String patchHash() {
        String payload = String.join("|", NEW_FEATURES) + "#" + String.join("|", OPTIMIZATIONS)
                + "#" + HERO_ADJUSTMENTS.toString();
        try {
            byte[] d = MessageDigest.getInstance("SHA-256")
                    .digest(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(64);
            for (byte b : d) {
                sb.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            return "NO_SHA256";
        }
    }
}
