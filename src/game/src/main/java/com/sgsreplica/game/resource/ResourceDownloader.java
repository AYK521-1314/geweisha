package com.sgsreplica.game.resource;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * 戈帷杀 M17 App 内分片续传资源下载器接口（方案阶段：仅接口与数据模型，不含实现）。
 *
 * <p>APK 只含核心程序 JAR、默认掌中群英大厅与基础资源（BASE）；其余五层由本接口按
 * HTTP Range 分片、断点续传、双层 SHA256 校验与流式解压拉取，不需要电脑或手动合并分卷。
 * 配置见 {@code docs/resource_downloader_config.json}，设计见
 * {@code docs/m17_resource_downloader_design.md}。
 */
public interface ResourceDownloader {

    /** 资源分层：BASE 随 APK 安装，其余层按需增量或一键全部下载。 */
    enum LayerId {
        BASE, HALLS_UI, PORTRAITS, STATIC_SKINS, SKELETON_SKINS, VOICES
    }

    /** 资源源类型：M20C 分层免费源 + 历史分卷源 / 对象存储 / 用户自定义源。 */
    enum SourceKind {
        WORKBUDDY_MIRROR, HK_ECS, CLOUDFLARE_R2,
        GITHUB_RELEASES, OBJECT_STORAGE_CDN, CUSTOM
    }

    /** 传输与校验参数，字段与 docs/resource_downloader_config.json 对齐。 */
    record DownloadConfig(
        int chunkBytes,
        int maxConcurrency,
        int maxRetryAttempts,
        long baseRetryDelayMs,
        long maxRetryDelayMs,
        boolean wifiOnlyDefault,
        long wifiPromptThresholdBytes,
        boolean verifyChunkSha256,
        boolean verifyMergedSha256,
        boolean verifyZipEntryCrc32,
        boolean streamingExtract,
        boolean keepDownloadedVolumes,
        boolean keepMergedZip
    ) {
        public static DownloadConfig defaults() {
            return new DownloadConfig(
                8 * 1024 * 1024, 3, 5, 1000L, 30000L,
                true, 200L * 1024 * 1024,
                true, true, true,
                true, false, false
            );
        }
    }

    /** 可切换的源配置；baseUrl 为空表示尚未部署，不得猜测或伪造地址。 */
    record SourceConfig(String id, SourceKind kind, String baseUrl, boolean enabled) {
    }

    /** 官网既有实测基线，合并总 SHA256 必须逐字节匹配。 */
    record Baseline(String name, long zipBytes, String sha256Hex) {
    }

    /** 单层下载进度，用于前台服务通知与设置页展示。 */
    record LayerProgress(
        LayerId layer,
        long completedBytes,
        long totalBytes,
        int completedChunks,
        int totalChunks,
        long speedBytesPerSec,
        long remainingBytes,
        long etaSeconds,
        String state,
        String currentSourceId
    ) {
        public double percent() {
            return totalBytes <= 0 ? 0d : Math.min(100d, completedBytes * 100d / totalBytes);
        }
    }

    /** 只读离线元数据与基线集合。 */
    Map<String, Baseline> baselines();

    /** 当前生效源。 */
    SourceConfig activeSource();

    /** 列出全部可切换源（含未启用但预留的自定义源）。 */
    List<SourceConfig> sources();

    /** 切换主源；已校验分片与总基线保持不变。 */
    boolean setActiveSource(String sourceId);

    /** 按默认策略或一键全部返回需要下载的层。 */
    List<LayerId> layers(boolean downloadAll);

    /** 启动/恢复分层下载；allowMobileData 为 Wi-Fi 二次确认结果。 */
    void download(List<LayerId> layers, boolean allowMobileData, boolean downloadAll);

    /** 暂停全部进行中的分片。 */
    void pause();

    /** 恢复已暂停的分片（从 SQLite 已校验 offset 续传）。 */
    void resume(boolean allowMobileData);

    /** 取消并清理未完成分片临时文件，已校验层不受影响。 */
    void cancel(List<LayerId> layers);

    /** 查询单层或全部层进度。 */
    List<LayerProgress> progress();

    /** 校验指定资源合并结果是否与官网基线一致。 */
    boolean verifyBaseline(String baselineName);

    /** 只读离线元数据快照路径（沿用三份既有台账）。 */
    List<Path> metadataFiles();
}
