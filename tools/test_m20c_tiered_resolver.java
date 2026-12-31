import com.sgsreplica.game.resource.ResourceDownloader.SourceConfig;
import com.sgsreplica.game.resource.ResourceDownloader.SourceKind;
import com.sgsreplica.game.resource.TieredSourceResolver;
import java.util.List;
import java.util.function.Predicate;

/** M20C 分层调度回落行为回归测试（纯 JDK，无 JUnit 依赖）。 */
public final class test_m20c_tiered_resolver {
    static void check(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
    }

    public static void main(String[] args) {
        SourceConfig l1 = new SourceConfig("l1-workbuddy-mirror", SourceKind.WORKBUDDY_MIRROR, "https://mirror.invalid/full", true);
        SourceConfig l1b = new SourceConfig("l1b-hk-ecs", SourceKind.HK_ECS, "https://ecs.invalid/full", true);
        SourceConfig l2 = new SourceConfig("l2-cloudflare-r2", SourceKind.CLOUDFLARE_R2, "https://r2.invalid/full", true);
        SourceConfig disabled = new SourceConfig("l3-paid-cdn", SourceKind.OBJECT_STORAGE_CDN, "", false);

        // 1) L1 可用：不回落
        TieredSourceResolver fast = new TieredSourceResolver(List.of(l1, l1b, l2), s -> true);
        check("l1-workbuddy-mirror".equals(fast.resolve().id()), "L1 可用时应选 L1");
        check(fast.fallbackNotice(300L * 1024 * 1024).contains("高速"), "L1 应为高速通道提示");

        // 2) L1 不可用 → 自动回落 L1b
        TieredSourceResolver mid = new TieredSourceResolver(List.of(l1, l1b, l2),
                (Predicate<SourceConfig>) s -> !s.id().equals("l1-workbuddy-mirror"));
        check("l1b-hk-ecs".equals(mid.resolve().id()), "L1 故障应回落 L1b");

        // 3) L1/L1b 不可用 → 回落 L2 并给出免费慢速通道提示与分钟估算
        TieredSourceResolver slow = new TieredSourceResolver(List.of(l1, l1b, l2),
                (Predicate<SourceConfig>) s -> s.id().equals("l2-cloudflare-r2"));
        check("l2-cloudflare-r2".equals(slow.resolve().id()), "L1/L1b 故障应回落 L2 兜底");
        String notice = slow.fallbackNotice(600L * 1024 * 1024);
        check(notice.contains("免费慢速通道"), "L2 应提示免费慢速通道: " + notice);
        check(notice.contains("可只下所需分包"), "L2 应引导按需分包: " + notice);
        check(notice.matches(".*预计约 \\d+ 分钟.*"), "应给出预计分钟数: " + notice);

        // 4) 未启用/空 baseUrl 的源不得被选中；全部不可用时不抛异常
        TieredSourceResolver none = new TieredSourceResolver(List.of(disabled, l1, l1b, l2), s -> false);
        check(none.resolve() == null, "全部源不可用时应返回 null");
        check(none.fallbackNotice(100L * 1024 * 1024).contains("所需分包"), "无可用源时仍应引导按需分包");

        // 5) 未配置地址的源即使 enabled=true 也不能作为候选（不伪造地址）
        SourceConfig emptyUrl = new SourceConfig("l2-cloudflare-r2", SourceKind.CLOUDFLARE_R2, "", true);
        TieredSourceResolver unconfigured = new TieredSourceResolver(List.of(emptyUrl), s -> true);
        check(unconfigured.resolve() == null, "空 baseUrl 不得被选为可用源");

        // 6) 分享链接（带 sharecode 查询串）拼文件名时不得破坏访问凭据
        SourceConfig shared = new SourceConfig("l1-workbuddy-mirror", SourceKind.WORKBUDDY_MIRROR,
                "https://af87faa5b813cc9b7.app.workbuddy.host/?sharecode=ZHPO33QJMH", true);
        check("https://af87faa5b813cc9b7.app.workbuddy.host/geweisha_full.bin?sharecode=ZHPO33QJMH"
                .equals(TieredSourceResolver.fileUrl(shared, "geweisha_full.bin")),
                "分享链接拼文件名时必须完整保留 sharecode");
        SourceConfig plain = new SourceConfig("l2-cloudflare-r2", SourceKind.CLOUDFLARE_R2,
                "https://r2.invalid/mirror", true);
        check("https://r2.invalid/mirror/m20c_chunk_index.json"
                .equals(TieredSourceResolver.fileUrl(plain, "/m20c_chunk_index.json")),
                "普通源应正常拼接路径");

        System.out.println("PASS: TieredSourceResolver 回落、提示与 URL 拼接 6 组断言全通过");
    }
}
