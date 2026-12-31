package com.sgsreplica.core.m8;

import java.io.IOException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

/** M8 钱包状态 UTF-8 key=value 落盘器（字符串字段 URL 编码防分隔符冲突，重读 stateTrace 逐字一致）。 */
public final class VoucherStateStore {
    private VoucherStateStore() {}

    public static void save(Path file, VoucherState s) {
        StringBuilder sb = new StringBuilder("# M8 voucher wallet offline state v1\n");
        put(sb, "seed", s.seed);
        put(sb, "rngState", s.rngState);
        put(sb, "dayIndex", s.dayIndex);
        put(sb, "balance", s.balance);
        put(sb, "mailDelivered", s.mailDelivered);
        put(sb, "mailUnread", s.mailUnread);
        put(sb, "mailClaimed", s.mailClaimed);
        put(sb, "mailTitle", enc(s.mailTitle));
        put(sb, "totalIncome", s.totalIncome);
        put(sb, "totalExpense", s.totalExpense);
        put(sb, "nextLedgerSeq", s.nextLedgerSeq);
        put(sb, "dailyTotalIncome", s.dailyTotalIncome);
        put(sb, "gamesToday", s.gamesToday);
        put(sb, "spiritUseToday", s.spiritUseToday);
        put(sb, "atlasOpenToday", s.atlasOpenToday);
        put(sb, "matchFirstWinDone", s.matchFirstWinDone);
        put(sb, "pveRewardsLeft", s.pveRewardsLeft);
        put(sb, "lastAction", enc(s.lastAction));
        put(sb, "items", encMap(s.items));
        put(sb, "dailyChannelIncome", encMap(s.dailyChannelIncome));
        put(sb, "dailyActivityBought", encMap(s.dailyActivityBought));
        put(sb, "claimedTasks", joinEnc(s.claimedTasks));
        put(sb, "activityOnceClaimed", joinEnc(s.activityOnceClaimed));
        put(sb, "ledgerCount", s.ledger.size());
        for (int i = 0; i < s.ledger.size(); i++) {
            VoucherLedgerEntry e = s.ledger.get(i);
            put(sb, "ledger." + i, String.join("|", String.valueOf(e.seq()), enc(e.direction()),
                    enc(e.category()), enc(e.detail()), String.valueOf(e.amount()),
                    String.valueOf(e.balanceAfter()), String.valueOf(e.dayIndex())));
        }
        put(sb, "matchCount", s.matchRecords.size());
        for (int i = 0; i < s.matchRecords.size(); i++) {
            put(sb, "match." + i, enc(s.matchRecords.get(i)));
        }
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("M8 钱包状态保存失败: " + e.getMessage(), e);
        }
    }

    public static VoucherState load(Path file, long defaultSeed, int defaultDay,
                                    Map<String, Integer> sharedItems) {
        if (!Files.isRegularFile(file)) {
            return new VoucherState(defaultSeed, defaultDay, sharedItems);
        }
        Map<String, String> kv = new TreeMap<>();
        try {
            for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int eq = line.indexOf('=');
                if (eq > 0) {
                    kv.put(line.substring(0, eq), line.substring(eq + 1));
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("M8 钱包状态读取失败: " + e.getMessage(), e);
        }
        VoucherState s = new VoucherState(lng(kv, "seed", defaultSeed), num(kv, "dayIndex", defaultDay),
                sharedItems);
        s.rngState = lng(kv, "rngState", s.rngState);
        s.balance = lng(kv, "balance", 0L);
        s.mailDelivered = bool(kv, "mailDelivered");
        s.mailUnread = bool(kv, "mailUnread");
        s.mailClaimed = bool(kv, "mailClaimed");
        s.mailTitle = dec(kv.getOrDefault("mailTitle", enc(VoucherMailConfig.DEFAULT_TITLE)));
        s.totalIncome = lng(kv, "totalIncome", 0L);
        s.totalExpense = lng(kv, "totalExpense", 0L);
        s.nextLedgerSeq = lng(kv, "nextLedgerSeq", 1L);
        s.dailyTotalIncome = lng(kv, "dailyTotalIncome", 0L);
        s.gamesToday = num(kv, "gamesToday", 0);
        s.spiritUseToday = num(kv, "spiritUseToday", 0);
        s.atlasOpenToday = num(kv, "atlasOpenToday", 0);
        s.matchFirstWinDone = bool(kv, "matchFirstWinDone");
        s.pveRewardsLeft = num(kv, "pveRewardsLeft", 2);
        s.lastAction = dec(kv.getOrDefault("lastAction", ""));
        if (sharedItems != null) {
            s.items.clear();
            decMap(kv.getOrDefault("items", ""), s.items);
        }
        decMap(kv.getOrDefault("dailyChannelIncome", ""), s.dailyChannelIncome);
        decMap(kv.getOrDefault("dailyActivityBought", ""), s.dailyActivityBought);
        loadSet(kv.getOrDefault("claimedTasks", ""), s.claimedTasks);
        loadSet(kv.getOrDefault("activityOnceClaimed", ""), s.activityOnceClaimed);
        s.ledger.clear();
        int lc = num(kv, "ledgerCount", 0);
        for (int i = 0; i < lc; i++) {
            String raw = kv.get("ledger." + i);
            if (raw == null) {
                continue;
            }
            String[] p = raw.split("\\|", -1);
            if (p.length == 7) {
                s.ledger.add(new VoucherLedgerEntry(Long.parseLong(p[0]), dec(p[1]), dec(p[2]),
                        dec(p[3]), Long.parseLong(p[4]), Long.parseLong(p[5]), Integer.parseInt(p[6])));
            }
        }
        s.matchRecords.clear();
        int mc = num(kv, "matchCount", 0);
        for (int i = 0; i < mc; i++) {
            String raw = kv.get("match." + i);
            if (raw != null) {
                s.matchRecords.add(dec(raw));
            }
        }
        return s;
    }

    private static void put(StringBuilder sb, String k, Object v) {
        sb.append(k).append('=').append(v).append('\n');
    }

    private static String enc(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8);
    }

    private static String dec(String s) {
        return URLDecoder.decode(s, StandardCharsets.UTF_8);
    }

    private static String joinEnc(java.util.Collection<String> set) {
        StringBuilder sb = new StringBuilder();
        for (String s : set) {
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(enc(s));
        }
        return sb.toString();
    }

    private static void loadSet(String raw, java.util.Set<String> out) {
        out.clear();
        if (raw.isBlank()) {
            return;
        }
        for (String p : raw.split(";")) {
            if (!p.isBlank()) {
                out.add(dec(p));
            }
        }
    }

    private static String encMap(Map<String, Integer> m) {
        StringBuilder sb = new StringBuilder();
        for (var e : new TreeMap<>(m).entrySet()) {
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(enc(e.getKey())).append('=').append(e.getValue());
        }
        return sb.toString();
    }

    private static void decMap(String raw, Map<String, Integer> out) {
        out.clear();
        for (String entry : raw.split(";")) {
            int eq = entry.indexOf('=');
            if (entry.isBlank() || eq <= 0) {
                continue;
            }
            out.merge(dec(entry.substring(0, eq)), Integer.parseInt(entry.substring(eq + 1)), Integer::sum);
        }
    }

    private static long lng(Map<String, String> m, String k, long def) {
        try {
            return m.containsKey(k) ? Long.parseLong(m.get(k)) : def;
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static int num(Map<String, String> m, String k, int def) {
        try {
            return m.containsKey(k) ? Integer.parseInt(m.get(k)) : def;
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static boolean bool(Map<String, String> m, String k) {
        return Boolean.parseBoolean(m.getOrDefault(k, "false"));
    }
}
