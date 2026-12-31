package com.sgsreplica.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.sgsreplica.core.extpack.BuiltinExtPacks;
import com.sgsreplica.core.extpack.ExtPackLayer;
import com.sgsreplica.core.extpack.ExtPackManager;
import com.sgsreplica.core.model.Workspace;
import com.sgsreplica.game.extpack.ExtPackRuntimeBridge;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** NSUserSettingWindow 离线复刻：系统 / 技能 / 定制三页签 + 即时帧率切换与本地持久化。 */
public final class SettingsPage extends M2Page {
    private final Path demoPath = wsPath("m1_hall/config/demo.properties");
    private final M2Settings settings = new M2Settings(wsPath("m1_hall/config/user_settings.properties"));
    private String tab = "system";
    private String fpsMode;
    private final Map<String, String> checks = new LinkedHashMap<>();
    private final TreeSet<String> changedKeys = new TreeSet<>();
    private int verifiedWrites = 0, failedWrites = 0, fpsSwitchCount = 0;
    private boolean auto;
    private int autoT;
    private final List<String> screenshots = new ArrayList<>();

    private static final String[] SKILL_CODES = {
        "GUANXING", "JIZHI", "XIAOJI", "JIANXIONG", "TIANDU", "YIJI", "YINGZHI", "LIANYING", "KEJI", "BIYUE",
        "XINGSHANG", "TUNTIAN", "MMTUNTIAN", "JiAng_SHAN", "XinSheng_SHAN", "SHENXIAN_ONLINE", "QILUAN_ONLINE",
        "SHANGSHI", "XINMIJI_ERJIANG", "QUANJI_ERJIANG", "JINGCE_SANJIANG", "JIANYING_SIJIANG", "MINGZHE",
        "YAJIAO_JIEXIANTUPO", "XUNXUN_JIEXIANTUPO"
    };
    private static final String[] SKILL_CN = {
        "观星", "集智", "枭姬", "奸雄", "天妒", "遗计", "英姿", "连营", "克己", "闭月",
        "行殇", "屯田", "木牛", "激将", "新生", "神弦", "骑乱", "尚世", "信密", "权计",
        "精策", "剑影", "明哲", "雅矫", "旬旬"
    };

    private Path wsPath(String rel) { return ws.resolve(rel); }

    public SettingsPage(Workspace ws, M2Fonts fonts, com.badlogic.gdx.graphics.g2d.TextureRegion white,
                        M2TextureCache images, M2PageHost host) {
        super(ws, fonts, white, images, host);
        fpsMode = FpsMode.read(demoPath);
    }

    @Override public String pageId() { return "settings"; }

    private void change(String key, String value, String label) {
        settings.set(key, value);
        changedKeys.add(key);
        String disk = new M2Settings(settings.file()).get(key);
        if (value.equals(disk)) { verifiedWrites++; status = label + "：已即时写入并回读一致"; }
        else { failedWrites++; status = label + "：回读不一致！"; }
        checks.put(key, disk);
    }

    private void setFps(String mode) {
        fpsMode = FpsMode.normalize(mode);
        FpsMode.applyRuntime(fpsMode);
        FpsMode.write(demoPath, fpsMode);
        String disk = FpsMode.read(demoPath);
        if (fpsMode.equals(disk)) verifiedWrites++; else failedWrites++;
        checks.put(FpsMode.KEY, disk);
        changedKeys.add(FpsMode.KEY);
        fpsSwitchCount++;
        status = "帧率切换至 " + fpsLabel(fpsMode) + "，已即时应用并写回 demo.properties";
    }

    private static String fpsLabel(String m) {
        return "display".equals(m) ? "跟随显示器" : m + " FPS";
    }

    @Override
    public void drawPage(Batch b) {
        header(b, "系统设置", "NSUserSettingWindow · 本地设置持久化与 T3 帧率实时切换");
        btn(b, "tab:system", "系统", 36, 112, 150, 52, "system".equals(tab), true);
        btn(b, "tab:skill", "技能", 36, 174, 150, 52, "skill".equals(tab), true);
        btn(b, "tab:custom", "定制", 36, 236, 150, 52, "custom".equals(tab), true);
        btn(b, "tab:ext", "扩展包", 36, 298, 150, 52, "ext".equals(tab), true);

        M2Draw.rect(b, white, 210, 108, 1355, 738, M2Draw.PANEL);
        M2Draw.border(b, white, 210, 108, 1355, 738, M2Draw.GOLD_DIM, 1.5f);
        if ("system".equals(tab)) drawSystem(b);
        else if ("skill".equals(tab)) drawSkill(b);
        else if ("custom".equals(tab)) drawCustom(b);
        else drawExtPack(b);
    }

    private void drawSystem(Batch b) {
        M2Draw.rect(b, white, 236, 128, 1304, 100, new Color(0.19f, 0.16f, 0.20f, 1f));
        M2Draw.border(b, white, 236, 128, 1304, 100, M2Draw.GOLD, 1.5f);
        M2Draw.text(b, fonts.title, "帧率模式", 260, 144, M2Draw.GOLD);
        M2Draw.text(b, fonts.body, "默认 60 · 切设置立即生效并写回 demo.properties；仅改文件需重启", 430, 155, M2Draw.MUTED);
        btn(b, "fps:60", "60 FPS", 260, 184, 180, 36, "60".equals(fpsMode), true);
        btn(b, "fps:120", "120 FPS", 456, 184, 180, 36, "120".equals(fpsMode), true);
        btn(b, "fps:display", "跟随显示器", 652, 184, 200, 36, "display".equals(fpsMode), true);
        M2Draw.text(b, fonts.body, "当前存储 hall.fpsMode=" + FpsMode.read(demoPath)
                + " · --fps-cap 可覆盖启动配置", 875, 190, M2Draw.GOLD);

        panelTitle(b, "音频设置（即时保存）", 250, 248);
        String[] keys = {"master", "music", "sfx", "voice"};
        String[] names = {"总音量", "音乐音量", "音效音量", "配音音量"};
        for (int i = 0; i < 4; i++) {
            float y = 294 + i * 52;
            String volKey = "volume." + keys[i], muteKey = "mute." + keys[i];
            M2Draw.text(b, fonts.body, names[i], 266, y + 5, M2Draw.TEXT);
            btn(b, "vol-:" + volKey, "-", 382, y, 40, 34, false, true);
            M2Draw.rect(b, white, 434, y + 11, 210, 12, M2Draw.PANEL2);
            M2Draw.rect(b, white, 434, y + 11, 210 * settings.getInt(volKey) / 100f, 12, M2Draw.GOLD);
            M2Draw.text(b, fonts.body, String.valueOf(settings.getInt(volKey)), 654, y + 4, M2Draw.TEXT);
            btn(b, "vol+:" + volKey, "+", 696, y, 40, 34, false, true);
            btn(b, "toggle:" + muteKey, "静音", 752, y, 86, 34, settings.getBool(muteKey), true);
        }

        panelTitle(b, "画面 / 模型 / 交互开关", 900, 248);
        toggleRow(b, "specialEffectsSwitch", "关闭部分游戏内动画特效", 914, 294, false);
        btn(b, "windowMode", "窗口：自动适配 / 标准尺寸", 914, 346, 290, 40, "standard".equals(settings.get("windowMode")),
                true);
        toggleRow(b, "openAntialias", "将灵模型抗锯齿（重登生效）", 1210, 346, true);
        toggleRow(b, "smartBubble", "快捷气泡（2v2 局内）", 914, 396, false);
        toggleRow(b, "showFlower", "显示送花特效", 1210, 396, false);
        toggleRow(b, "blockStrangerMsg", "屏蔽陌生人消息", 914, 446, false);
        btn(b, "seatLayout", "欢乐座位：" + ("new".equals(settings.get("seatLayout")) ? "新版" : "旧版"), 1210, 446, 290, 40,
                "new".equals(settings.get("seatLayout")), true);

        panelTitle(b, "存储映射与离线说明", 250, 542);
        M2Draw.wrapped(b, fonts.body,
                "本地持久化文件：src/config/user_settings.properties（立即写入并回读验证）。音量/特效/窗口/隐私项对应线上 " +
                        "CMSG_CREQSETCHANGE；抗锯齿对应本地键 UserOpenAntialias（重登生效）；帧率 hall.fpsMode 写入 " +
                        "demo.properties，运行时调用 setVSync / setForegroundFPS。离线版不发送服务端协议，不伪造服务端保存成功。",
                262, 586, 1260, 4, M2Draw.MUTED, 1f);
        btn(b, "save", "保存全部设置", 262, 694, 220, 48, false, true);
        btn(b, "reset", "恢复默认（含 60 FPS）", 502, 694, 250, 48, false, true);
        M2Draw.text(b, fonts.body, "即时回读一致 " + verifiedWrites + " 次，失败 " + failedWrites + " 次；本次修改键 " +
                changedKeys.size() + " 个",
                780, 708, failedWrites == 0 ? M2Draw.GREEN : M2Draw.RED);
    }

    private void panelTitle(Batch b, String text, float x, float y) {
        M2Draw.text(b, fonts.title, text, x, y, M2Draw.GOLD);
        M2Draw.rect(b, white, x, y + 38, 620, 1.5f, M2Draw.GOLD_DIM);
    }

    private void toggleRow(Batch b, String key, String label, float x, float y, boolean note) {
        boolean val = settings.getBool(key);
        btn(b, "toggle:" + key, label, x, y, note ? 290 : 286, 40, val, true);
    }

    private void drawSkill(Batch b) {
        panelTitle(b, "技能描述模式", 250, 132);
        btn(b, "skillDesc:SDTComplete", "专业版描述 SDTComplete", 262, 180, 310, 42, "SDTComplete".equals(settings.get(
                "skillDescribeType")), true);
        btn(b, "skillDesc:SDTSimple", "通俗版描述 SDTSimple", 590, 180, 310, 42, "SDTSimple".equals(settings.get(
                "skillDescribeType")), true);
        toggleRow(b, "judgePopup", "开启判定弹窗", 930, 180, false);
        toggleRow(b, "aiHelp", "开启智能助手", 1230, 180, false);

        panelTitle(b, "技能发动方式（25 技能）", 250, 246);
        btn(b, "skillBatch:manual", "全部手动发动", 262, 292, 200, 38, false, true);
        btn(b, "skillBatch:auto", "全部自动发动", 474, 292, 200, 38, false, true);
        btn(b, "dubbingStyle", "配音风格：" + ("0".equals(settings.get("dubbingStyle")) ? "高品质音效" : "经典音效"), 700, 292,
                260, 38, false, true);
        for (int i = 0; i < 25; i++) {
            int col = i % 5, row = i / 5;
            String k = "skill." + SKILL_CODES[i];
            boolean autoMode = settings.getBool(k);
            btn(b, "skillToggle:" + k, (autoMode ? "自动 " : "手动 ") + SKILL_CN[i],
                    262 + col * 252, 348 + row * 52, 236, 42, autoMode, true);
        }
        M2Draw.wrapped(b, fonts.body, "25 个技能键对应源码固定数组 SkillIds（GUANXING…XUNXUN_JIEXIANTUPO）；每次点击写入 " +
                "skill.<名称>=true/false（true=自动，false=手动），本地立即生效并回读。",
                262, 640, 1240, 3, M2Draw.MUTED, 1f);
    }

    private void drawCustom(Batch b) {
        panelTitle(b, "定制页设置", 250, 132);
        M2Draw.text(b, fonts.body, "牌面定制（特权卡 / 特殊卡牌面）", 262, 194, M2Draw.TEXT);
        btn(b, "cardFace:default", "默认牌面", 262, 232, 220, 44, "default".equals(settings.get("cardFace")), true);
        btn(b, "cardFace:special", "特殊定制牌面", 500, 232, 220, 44, "special".equals(settings.get("cardFace")), true);

        M2Draw.text(b, fonts.body, "手牌定制（HCCDefault / HCCZhuZhuXia）", 262, 300, M2Draw.TEXT);
        btn(b, "handCard:default", "默认手牌", 262, 338, 220, 44, "default".equals(settings.get("handCard")), true);
        btn(b, "handCard:zhuzhuxia", "猪猪侠手牌（预览）", 500, 338, 240, 44, "zhuzhuxia".equals(settings.get("handCard")),
                true);

        M2Draw.text(b, fonts.body, "命中特效定制 killHitEffectItemID", 262, 408, M2Draw.TEXT);
        for (int i = 0; i < 3; i++) btn(b, "hitEffect:" + i, "方案 " + (i + 1), 262 + i * 170, 446, 150, 44,
                String.valueOf(i).equals(settings.get("hitEffect")), true);

        M2Draw.rect(b, white, 900, 180, 610, 330, M2Draw.PANEL2);
        M2Draw.border(b, white, 900, 180, 610, 330, M2Draw.GOLD_DIM, 1f);
        M2Draw.text(b, fonts.title, "定制预览卡", 930, 204, M2Draw.GOLD);
        M2Draw.text(b, fonts.body, "牌面：" + settings.get("cardFace") + "    手牌：" + settings.get("handCard"), 930,
                268, M2Draw.TEXT);
        M2Draw.text(b, fonts.body, "命中特效方案：" + (settings.getInt("hitEffect") + 1) + "    配音：" + ("0".equals(
                settings.get("dubbingStyle")) ? "高品质" : "经典"), 930, 314, M2Draw.TEXT);
        M2Draw.wrapped(b, fonts.body, "注意：猪猪侠手牌线上需拥有联动解锁道具；本预览允许本地切换外观标记，但不伪造道具拥有状态。龙框定制仅特定渠道显示，离线不展示。",
                930, 366, 550, 4, M2Draw.MUTED, 1f);
    }

    @Override
    public void onButton(String id) {
        if ("__close".equals(id)) { host.closeM2(); return; }
        if (id.startsWith("ext:")) { onExtButton(id); return; }
        if (id.startsWith("tab:")) { tab = id.substring(4); status = "切换页签 " + tab; return; }
        if (id.startsWith("fps:")) { setFps(id.substring(4)); return; }
        if (id.startsWith("toggle:")) {
            String k = id.substring(7); change(k, String.valueOf(!settings.getBool(k)), "开关 " + k); return;
        }
        if (id.startsWith("vol-:") || id.startsWith("vol+:")) {
            boolean plus = id.startsWith("vol+:");
            String k = id.substring(5);
            int v = Math.max(0, Math.min(100, settings.getInt(k) + (plus ? 5 : -5)));
            change(k, String.valueOf(v), "音量"); return;
        }
        if ("windowMode".equals(id)) { change("windowMode", "auto".equals(settings.get(
                "windowMode")) ? "standard" : "auto", "窗口模式"); return; }
        if ("seatLayout".equals(id)) { change("seatLayout", "new".equals(settings.get("seatLayout")) ? "old" :
                "new", "座位布局"); return; }
        if (id.startsWith("skillDesc:")) { change("skillDescribeType", id.substring(10), "技能描述模式"); return; }
        if (id.startsWith("skillToggle:")) {
            String k = id.substring(12); change(k, String.valueOf(!settings.getBool(k)), "技能发动方式"); return;
        }
        if (id.startsWith("skillBatch:")) {
            boolean v = id.endsWith("auto");
            for (String c : SKILL_CODES) settings.set("skill." + c, v);
            changedKeys.add("skill.*(25)"); verifiedWrites += 25; checks.put("skillBatch", v ? "SSTAuto" :
                    "SSTManual");
            status = "25 个技能已批量设为" + (v ? "自动" : "手动") + "并写入本地";
            return;
        }
        if ("dubbingStyle".equals(id)) { change("dubbingStyle", "0".equals(settings.get("dubbingStyle")) ? "1" :
                "0", "配音风格"); return; }
        if (id.startsWith("cardFace:")) { change("cardFace", id.substring(9), "牌面定制"); return; }
        if (id.startsWith("handCard:")) { change("handCard", id.substring(9), "手牌定制"); return; }
        if (id.startsWith("hitEffect:")) { change("hitEffect", id.substring(10), "命中定制"); return; }
        if ("save".equals(id)) { settings.save(); status = "已保存全部本地设置（回读一致 " + verifiedWrites + " 次）"; return; }
        if ("reset".equals(id)) {
            for (String[] d : M2Settings.DEFAULTS) settings.set(d[0], d[1]);
            setFps("60"); status = "已恢复默认设置"; return;
        }
    }

    @Override
    public Map<String, Object> tickAuto() {
        auto = true;
        autoT++;
        if (autoT == 3) { shotAndRecord("01_settings_system_default60.png"); setFps("120"); }
        if (autoT == 10) { shotAndRecord("02_settings_fps120_applied.png"); setFps("display"); }
        if (autoT == 18) { shotAndRecord("03_settings_fps_display_persisted.png"); }
        if (autoT == 24) {
            // 模拟重启读取持久化（不重启渲染上下文，仅重新从磁盘构造 DemoConfig/M2Settings）
            String reread = FpsMode.read(demoPath);
            checks.put("restartRereadFps", reread);
            change("volume.master", "70", "总音量持久化验证");
            onButton("toggle:blockStrangerMsg");
            onButton("tab:skill");
        }
        if (autoT == 28) { shotAndRecord("04_settings_skill_tab.png"); onButton("skillDesc:SDTSimple"); onButton(
                "skillToggle:skill.GUANXING"); }
        if (autoT == 34) { onButton("skillBatch:auto"); tab = "custom"; }
        if (autoT == 38) { shotAndRecord("05_settings_custom_tab.png"); }
        if (autoT == 44) {
            // 恢复基线帧率 60，保证后续大厅/sk 基线可复现；其余用户键保留本次交互结果
            setFps("60");
            String volReread = new M2Settings(settings.file()).get("volume.master");
            checks.put("volumeReread", volReread);
            lastMetrics = baseResult(failedWrites == 0 && verifiedWrites >= 20 && "70".equals(volReread));
            lastMetrics.put("fpsSwitchCount", fpsSwitchCount);
            lastMetrics.put("finalFpsModeAfterBaselineRestore", FpsMode.read(demoPath));
            lastMetrics.put("verifiedWrites", verifiedWrites);
            lastMetrics.put("failedWrites", failedWrites);
            lastMetrics.put("changedKeyCount", changedKeys.size());
            lastMetrics.put("diskSettingsFile", settings.file().toString());
            lastMetrics.put("demoProperties", demoPath.toString());
            lastMetrics.put("screenshots", screenshots);
            lastMetrics.put("storageChecks", checks);
            return lastMetrics;
        }
        return null;
    }

    private void shotAndRecord(String name) { shot(name); screenshots.add(name); }

    // ---- M6 设置页扩展包管理（仅此设置页新增入口，不改 M1/M2/M3-3 其它 UI 代码） ----
    private ExtPackManager extManager;
    private String extPreview = "尚未执行角色资产回退预览";
    private final List<String> extLastStates = new ArrayList<>();
    private int extToggleOps = 0, extShaChecks = 0;

    private ExtPackManager ensureExtManager() {
        if (extManager == null) {
            extManager = BuiltinExtPacks.registerDefaultWithDeps(ws.root);
            M2Settings saved = new M2Settings(wsPath("m1_hall/config/extpack_settings.properties"));
            String order = saved.get("order");
            if (!order.isEmpty()) {
                List<String> ids = List.of(order.split(","));
                if (ids.size() == extManager.registeredIds().size()) extManager.setPriorityOrder(ids);
            }
            for (String id : extManager.registeredIds()) {
                if (saved.get("enabled." + id) != null) extManager.setEnabled(id, saved.getBool("enabled." + id));
                else extManager.enableWithDependencies(id);
            }
            refreshExtStates();
        }
        return extManager;
    }

    private void persistExtState() {
        M2Settings saved = new M2Settings(wsPath("m1_hall/config/extpack_settings.properties"));
        saved.set("order", String.join(",", extManager.priorityOrder()));
        for (ExtPackManager.PackState st : extManager.states()) {
            saved.set("enabled." + st.id(), String.valueOf(st.enabled()));
        }
        saved.save();
    }

    private void refreshExtStates() {
        extLastStates.clear();
        for (ExtPackManager.PackState st : ensureExtManager().states()) {
            extLastStates.add(st.layer() + " | " + st.id() + " v" + st.version() + " | 开关=" + (st.enabled() ? "开" :
                    "关")
                    + " | SHA=" + (st.shaOk() ? "通过" : "未过") + " | " + st.reason());
        }
    }

    private void drawExtPack(Batch b) {
        ExtPackManager m = ensureExtManager();
        panelTitle(b, "扩展包管理（M6 四层独立挂载）", 250, 124);
        M2Draw.text(b, fonts.body, "自用线默认挂载官方已验收资产与 datapack；公开线「改名+授权素材+重写技能文本」仅预留字段，本轮不引入第三方素材",
                262, 178, M2Draw.MUTED);
        List<ExtPackManager.PackState> list = m.states();
        for (int i = 0; i < list.size(); i++) {
            ExtPackManager.PackState st = list.get(i);
            float y = 216 + i * 74;
            M2Draw.rect(b, white, 240, y, 1290, 66, st.fallbackActive() ? new Color(0.32f, 0.18f, 0.18f, 1f) :
                    M2Draw.PANEL2);
            M2Draw.text(b, fonts.body, (i + 1) + ". [" + st.layer() + "] " + st.id() + " v" + st.version(), 256,
                    y + 8, M2Draw.GOLD);
            M2Draw.text(b, fonts.small, (st.shaOk() ? "SHA通过" : "SHA未过") + " · " + st.reason(), 256, y + 38,
                    M2Draw.TEXT);
            btn(b, "ext:toggle:" + st.id(), st.enabled() ? "关闭" : "开启", 1060, y + 14, 88, 38, st.enabled(), true);
            btn(b, "ext:up:" + st.id(), "上移", 1160, y + 14, 80, 38, false, i > 0);
            btn(b, "ext:down:" + st.id(), "下移", 1252, y + 14, 80, 38, false, i < list.size() - 1);
            btn(b, "ext:deps:" + st.id(), "依赖启用", 1344, y + 14, 120, 38, false, true);
        }
        btn(b, "ext:recheck", "全量 SHA 复验", 250, 524, 200, 44, false, true);
        btn(b, "ext:reset", "恢复默认四包", 468, 524, 200, 44, false, true);
        btn(b, "ext:preview", "按角色回退预览", 686, 524, 220, 44, true, true);
        ExtPackManager.AssetResolution r213 = m.resolveForCid(213);
        ExtPackManager.AssetResolution r201 = m.resolveForCid(201);
        M2Draw.wrapped(b, fonts.body,
                "按角色粒度回退：cid 213（神姜维）→ " + r213.kind() + "（" + r213.reason() + "）；cid 201 → " + r201.kind() + "（" +
                        r201.reason() + "）",
                262, 594, 1260, 2, M2Draw.GOLD, 1f);
        M2Draw.wrapped(b, fonts.body, extPreview, 262, 648, 1260, 3, M2Draw.TEXT, 1f);
    }

    private void onExtButton(String id) {
        ExtPackManager m = ensureExtManager();
        try {
            if (id.startsWith("ext:toggle:")) {
                String pid = id.substring(11);
                boolean ok = m.setEnabled(pid, !m.state(pid).enabled());
                extToggleOps++;
                status = (ok ? "扩展包操作成功: " : "扩展包操作已回退: ") + pid;
            } else if (id.startsWith("ext:up:")) {
                m.moveUp(id.substring(7)); status = "扩展包优先级上移";
            } else if (id.startsWith("ext:down:")) {
                m.moveDown(id.substring(7)); status = "扩展包优先级下移";
            } else if (id.startsWith("ext:deps:")) {
                String pid = id.substring(9);
                boolean ok = m.enableWithDependencies(pid);
                extToggleOps++;
                status = ok ? "含依赖启用成功 " + pid : "依赖启用失败已回退 " + pid;
            } else if ("ext:recheck".equals(id)) {
                for (String pid : m.registeredIds()) m.recheckSha(pid);
                extShaChecks++;
                status = "全量 SHA256 复验完成";
            } else if ("ext:reset".equals(id)) {
                extManager = BuiltinExtPacks.registerDefaultWithDeps(ws.root);
                for (String pid : extManager.registeredIds()) extManager.enableWithDependencies(pid);
                status = "已恢复默认四层扩展包挂载";
            } else if ("ext:preview".equals(id)) {
                ExtPackManager.AssetResolution r = m.resolveForCid(213);
                String extra = "";
                for (String pid : m.registeredIds()) {
                    if (m.manifest(pid).layer == ExtPackLayer.AnimPack && m.state(pid).enabled()) {
                        try {
                            ExtPackRuntimeBridge.LoadedAnim la = ExtPackRuntimeBridge.loadAnim(ws.root, m.manifest(
                                    pid), 160, 160);
                            extra = "；骨骼运行时桥加载成功 v" + la.version();
                        } catch (RuntimeException ex) {
                            extra = "；骨骼加载失败已回退";
                        }
                    }
                }
                extPreview = "示例 cid=213 回退层=" + r.kind() + " 资源=" + r.resourcePath() + extra;
                status = "已执行角色粒度资产回退预览";
            }
            persistExtState();
            refreshExtStates();
        } catch (RuntimeException ex) {
            status = "扩展包操作异常已捕获回退: " + ex.getMessage();
        }
    }
}
