package com.sgsreplica.m10.cloud;

import java.util.Map;
import java.util.TreeMap;

/** 云端环境变量读取：只读 env，不提供任何默认密钥值，toString 永不暴露变量值。 */
public final class CloudEnv {
    private CloudEnv() {}

    public static String optional(String key) {
        String v = System.getenv(key);
        return v == null ? "" : v.trim();
    }

    public static String require(String key) {
        String v = optional(key);
        if (v.isEmpty()) {
            throw new IllegalStateException("缺少必需环境变量：" + key);
        }
        return v;
    }

    public static boolean has(String key) {
        return !optional(key).isEmpty();
    }

    public static Map<String, Boolean> presenceSnapshot() {
        Map<String, Boolean> m = new TreeMap<>();
        for (String k : new String[]{"SUPABASE_URL", "SUPABASE_ANON_KEY", "RENDER_API_KEY",
                "M10_TIME_SIGN_SECRET", "CRON_TRIGGER_TOKEN"}) {
            m.put(k, has(k));
        }
        return m;
    }
}
