package com.sgsreplica.core.m8;

/** 代金券收支明细单笔流水：方向（收入/支出）、来源或去向类别、明细、金额、交易后余额与模拟日。 */
public record VoucherLedgerEntry(long seq, String direction, String category, String detail,
                                 long amount, long balanceAfter, int dayIndex) {

    public String toTrace() {
        return seq + ":" + clean(direction) + ":" + clean(category) + ":" + clean(detail)
                + ":" + amount + ":" + balanceAfter + ":" + dayIndex;
    }

    private static String clean(String s) {
        if (s == null) {
            return "";
        }
        return s.replace('|', '_').replace(';', '_').replace('\n', '_').replace(':', '_');
    }
}
