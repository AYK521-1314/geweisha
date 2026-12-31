package com.sgsreplica.game.resource;

import com.sgsreplica.game.resource.ResourceDownloader.SourceConfig;
import com.sgsreplica.game.resource.ResourceDownloader.SourceKind;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/**
 * 戈帷杀 M20C 分层分发调度器（纯 JDK，无 Android 依赖）。
 *
 * <p>按 L1 WorkBuddy 0 元单包镜像 → L1b 免费香港 ECS → L2 Cloudflare R2 的顺序探测，
 * 前一级不可用即自动回落下一级，不弹「下载失败」中断。源地址留空或未启用时直接跳过，
 * 绝不伪造地址；切换源不改变已校验分片与整包 SHA256 基线。
 */
public final class TieredSourceResolver {

    /** R2 国内免费通道的保守估算速率（0.5 MB/s），仅用于展示预计时间，不承诺速率。 */
    public static final long FREE_SLOW_BYTES_PER_SEC = 512L * 1024L;

    private final List<SourceConfig> ordered;
    private final Predicate<SourceConfig> probe;

    public TieredSourceResolver(List<SourceConfig> ordered, Predicate<SourceConfig> probe) {
        this.ordered = ordered == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(ordered));
        this.probe = probe == null ? s -> true : probe;
    }

    /** 返回首个已启用、地址非空且连通性探测通过的源；全部不可用返回 null。 */
    public SourceConfig resolve() {
        for (SourceConfig s : ordered) {
            if (!s.enabled() || s.baseUrl() == null || s.baseUrl().isBlank()) {
                continue;
            }
            boolean ok;
            try {
                ok = probe.test(s);
            } catch (RuntimeException ex) {
                ok = false; // 探测异常视作该级不可用，继续回落
            }
            if (ok) {
                return s;
            }
        }
        return null;
    }

    /** 回落时的用户可见提示：不中断下载，明确说明免费慢速通道并引导按需分包。 */
    public String fallbackNotice(long remainingBytes) {
        SourceConfig chosen = resolve();
        if (chosen == null) {
            return "免费源暂不可用，可只下所需分包（十几 MB～几百 MB），无需下载 15.9 GiB 全量包。";
        }
        if (isSlowTier(chosen.kind())) {
            long minutes = Math.max(1L, (remainingBytes + FREE_SLOW_BYTES_PER_SEC * 60L - 1L)
                    / (FREE_SLOW_BYTES_PER_SEC * 60L));
            return "当前走免费慢速通道（" + chosen.id() + "），预计约 " + minutes
                    + " 分钟，可只下所需分包。";
        }
        return "当前走免费高速通道（" + chosen.id() + "）。";
    }

    /**
     * 由源 baseUrl 与文件名组装实际请求 URL。
     * 若 baseUrl 带查询串（如分享链接的 sharecode 访问凭据），文件名插在路径与查询串之间，
     * 确保凭据完整保留；不带查询串时直接追加路径。
     */
    public static String fileUrl(SourceConfig source, String fileName) {
        if (source == null || source.baseUrl() == null || source.baseUrl().isBlank()) {
            throw new IllegalArgumentException("源地址未配置");
        }
        String base = source.baseUrl().trim();
        String file = fileName == null ? "" : fileName.replaceAll("^/+", "");
        int q = base.indexOf('?');
        String head = q < 0 ? base : base.substring(0, q);
        String tail = q < 0 ? "" : base.substring(q);
        return (head.endsWith("/") ? head : head + "/") + file + tail;
    }

    private static boolean isSlowTier(SourceKind kind) {
        return kind == SourceKind.CLOUDFLARE_R2 || kind == SourceKind.HK_ECS;
    }
}
