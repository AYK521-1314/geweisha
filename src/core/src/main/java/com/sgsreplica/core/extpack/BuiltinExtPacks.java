package com.sgsreplica.core.extpack;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * 自用线默认四层扩展包：挂载当前已验收官方资产与 datapack 规则包（只读文件清单，SHA256 钉死）。
 * 不引入任何第三方/社区素材；公开线「改名+原创/逐包授权素材+重写技能文本」仅预留 publicLine 字段。
 */
public final class BuiltinExtPacks {
    private BuiltinExtPacks() {}

    public static ExtPackManifest rulePack() {
        return ExtPackManifest.builder("builtin-rule-official-86", ExtPackLayer.RulePack)
                .version("1.0.0")
                .addFile("data/datapack/config/app.config.character.json", 616909L,
                        "5477400640ce000a182b24f7b7e1432be9d40bd07db68e1bdb20848daa8832c9")
                .addFile("data/skills.tsv", 1562354L,
                        "39f2441a0032cfeac1701be28a411986171976fa107144dd79863dfc011ea8a5")
                .addLedger("datapack-official-config", "official-client-datapack", "游卡桌游", "官方自有资产（仅自用离线复刻）",
                        "https://x.sanguosha.com", "一将成名官方客户端配置表")
                .rulepackConfig(Map.of("heroPool", 86, "spellRegistered", 141, "deck", "160-junzheng",
                        "modes", List.of("身份模式", "欢乐成双")))
                .build();
    }

    public static ExtPackManifest portraitPack() {
        return ExtPackManifest.builder("builtin-portrait-official-hall", ExtPackLayer.PortraitPack)
                .version("1.0.0")
                .addFile("assets/web/modeGame/fuqinyizhou/fqyzHall.png", 280948L,
                        "1ea80b86f92378c6e130a66efee47103fe31f975353c8bd435225e4c113247fd")
                .addLedger("hall-background-png", "official-cdn", "游卡桌游", "官方自有资产（仅自用离线复刻）",
                        "https://x.sanguosha.com", "已交接大厅背景素材；武将立绘缺口见 P0 A2")
                .portraitPath("assets/web/modeGame/fuqinyizhou/fqyzHall.png")
                .build();
    }

    public static ExtPackManifest animPack() {
        return ExtPackManifest.builder("builtin-anim-official-sk", ExtPackLayer.AnimPack)
                .version("1.0.0")
                .addFile("assets/web/animate/fuqinyizhou/SF_fuqin_kaishi.sk", 142546L,
                        "f04dd1e4a7fa632be9977bb671e9f8bbf00d94eae130b046f01f4fbfecbc1113")
                .addLedger("SF_fuqin_kaishi.sk", "official-cdn", "游卡桌游", "官方自有资产（仅自用离线复刻）",
                        "https://x.sanguosha.com", "Laya .sk 骨骼动画（startBtn play/play2/play3）")
                .animFormat("laya_sk")
                .spineVersion("LAYAANIMATION:1.6.0")
                .skeletonRoot("assets/web/animate/fuqinyizhou/SF_fuqin_kaishi.sk")
                .putAttach("startBtnRoot", "root", 0, 0, 1.0, 0)
                .build();
    }

    public static ExtPackManifest uiThemePack() {
        return ExtPackManifest.builder("builtin-ui-official-hall", ExtPackLayer.UiThemePack)
                .version("1.0.0")
                .addFile("data/hall_layout.json", 43393L,
                        "7230239f1572ff8b0e006c55e1b013aa10d3d0e2cdf2a183f936dd40150209d8")
                .addFile("assets/web/modeGame/fuqinyizhou/fqyzHall.atlas", 9324L,
                        "925d7d1221018a951c7e3cb5c394caa1f31044334dada769c8eb734414491db3")
                .addLedger("hall-layout-and-atlas", "official-datapack-layout", "游卡桌游", "官方自有资产（仅自用离线复刻）",
                        "https://x.sanguosha.com", "大厅布局与图集索引")
                .themeId("fuqinyizhou-hall-default")
                .build();
    }

    /** 注册并默认启用四层内置包（依赖关系：AnimPack 依赖 RulePack，UiThemePack 依赖 RulePack）。 */
    public static ExtPackManager registerDefault(Path workspaceRoot) {
        ExtPackManager m = new ExtPackManager("data/sk_b1.json");
        m.register(rulePack(), workspaceRoot);
        m.register(portraitPack(), workspaceRoot);
        m.register(animPack(), workspaceRoot);
        m.register(uiThemePack(), workspaceRoot);
        return m;
    }

    /** 含依赖声明的内置四包版本（供测试与运行时默认挂载使用）。 */
    public static ExtPackManager registerDefaultWithDeps(Path workspaceRoot) {
        ExtPackManager m = new ExtPackManager("data/sk_b1.json");
        m.register(rulePack(), workspaceRoot);
        m.register(portraitPack(), workspaceRoot);
        ExtPackManifest anim = ExtPackManifest.fromMap(withDep(animPack().toMap(), "builtin-rule-official-86",
                "^1.0.0"));
        ExtPackManifest ui = ExtPackManifest.fromMap(withDep(uiThemePack().toMap(), "builtin-rule-official-86",
                "^1.0.0"));
        m.register(anim, workspaceRoot);
        m.register(ui, workspaceRoot);
        return m;
    }

    private static Map<String, Object> withDep(Map<String, Object> src, String depId, String range) {
        Map<String, Object> copy = new java.util.LinkedHashMap<>(src);
        copy.put("dependencies", List.of(Map.of("id", depId, "versionRange", range)));
        return copy;
    }
}
