package com.sgsreplica.game;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.sgsreplica.core.m12.M12AcquisitionCatalog;
import com.sgsreplica.core.m12.M12OwnershipState;
import com.sgsreplica.core.sgs.ai.StandardHeroes;
import com.sgsreplica.core.sgs.model.Hero;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 身份局配置与选将界面（T1 后半段）：人数 4/5/6/8（默认 5）、种子、玩家选将（1 名自己的武将，其余系统补满）。
 * 纯视图与回调，不触碰规则引擎。
 */
public final class MatchSetupView {
    public interface Listener {
        void onStartMatch(int playerCount, long seed, List<Integer> pickedGeneralIds);
        void onBackToHall();
    }

    public enum Step { CONFIG, DRAFT }

    private final Batch batch;
    private final TextureRegion white;
    private final M2Fonts fonts;
    private final MatchAssets assets;
    private final Listener listener;
    private final OfficialUiPack ui;

    public Step step = Step.CONFIG;
    public int playerCount = 5;
    public long seed = 20261228L;
    /** M12-2 出战模式：身份/2v2/排位仅已拥有，练习可临时试用。 */
    public String mode = M12OwnershipState.MODE_IDENTITY;
    private M12OwnershipState ownership = defaultOwnership();
    private final Set<Integer> picked = new LinkedHashSet<>();

    /** 加载 M12 已拥有存档；未存档时用五虎+谋黄盖与少量常驻将作默认展示态。 */
    public static M12OwnershipState defaultOwnership() {
        M12OwnershipState o = new M12OwnershipState(20261230L, 1);
        try {
            com.sgsreplica.core.model.Workspace ws = com.sgsreplica.core.model.Workspace.detect();
            java.nio.file.Path p = ws.resolve("m1_hall/config/m12_owned_generals.txt");
            if (java.nio.file.Files.isRegularFile(p)) {
                String raw = java.nio.file.Files.readString(p).replace("[", "").replace("]", "");
                for (String part : raw.split(",")) {
                    String s = part.trim();
                    if (s.matches("\\d+")) {
                        o.grantOwned(Integer.parseInt(s));
                    }
                }
                if (!o.ownedGenerals.isEmpty()) {
                    return o;
                }
            }
        } catch (Exception ignored) {
            // 存档缺失或不可读时回退默认展示态
        }
        o.grantOwnedAll(List.of(2, 3, 5, 6, 27, 1682, 1, 4, 7, 8, 9, 10, 11, 12, 13, 14));
        return o;
    }

    public M12OwnershipState ownership() {
        return ownership;
    }

    public void setOwnership(M12OwnershipState state) {
        if (state != null) {
            ownership = state;
            picked.clear();
        }
    }

    public void setMode(String nextMode) {
        if (M12OwnershipState.STRICT_MODES.contains(nextMode)
                || M12OwnershipState.MODE_PRACTICE.equals(nextMode)) {
            mode = nextMode;
            picked.clear();
        }
    }

    private static final class Cell {
        float x, y, w, h;
        int action; // 0 无, 1 人数, 2 种子步进, 3 去选将, 4 直接开局, 5 选将格, 6 开局, 7 返回配置, 8 返回大厅
        int value;
        long longValue;
    }

    private final List<Cell> cells = new java.util.ArrayList<>();

    /** 选将网格内框（金色面板 x=90/w=1420 内侧留 20px 安全边距，绝不压外框线）。 */
    public static final float GRID_INNER_X = 110f;
    public static final float GRID_INNER_W = 1380f;
    public static final float GRID_TOP = 124f;
    public static final float GRID_AVAIL_H = 534f;
    public static final float GRID_GX = 6f;
    public static final float GRID_GY = 4f;

    /** 放大格选将：固定每页 8 列 × 6 行，滚轮/拖动/方向键按行向下浏览，避免随武将扩充越压越密。 */
    public static final int GRID_COLS = 8;
    public static final int GRID_VISIBLE_ROWS = 6;
    public static final float GRID_CELL_H = 80f;
    public static final float GRID_DRAG_PX_PER_ROW = 54f;

    /** 动态网格布局值（纯计算，与规则引擎/traceHash 无关）。 */
    public record GridLayout(int cols, int rowsPerPage, int pageSize, int totalPages, int currentPage,
                             float x, float y, float cw, float ch) {
        public float cellX(int indexInPage) {
            return x + (indexInPage % cols) * (cw + GRID_GX);
        }
        public float cellY(int indexInPage) {
            return y + (indexInPage / cols) * (ch + GRID_GY);
        }
        public float right() {
            return x + cols * cw + (cols - 1) * GRID_GX;
        }
        public float bottom() {
            int r = rowsPerPage;
            return y + r * ch + (r - 1) * GRID_GY;
        }
    }

    private int draftPage;
    /** 当前顶部可见行号（按行滚动，保证整行落在内框内不裁切）。 */
    public int scrollRow = 0;
    private float dragAccumPx = 0f;
    private java.util.Map<Integer, String> portraitResByGeneral;
    private final java.util.Map<Integer, com.badlogic.gdx.graphics.Texture> ownedPortraits =
            new java.util.HashMap<>();
    private final java.util.Set<Integer> ownedPortraitMisses = new java.util.HashSet<>();

    public MatchSetupView(Batch batch, TextureRegion white, M2Fonts fonts, MatchAssets assets,
                          Listener listener) {
        this.batch = batch;
        this.white = white;
        this.fonts = fonts;
        this.assets = assets;
        this.listener = listener;
        this.ui = new OfficialUiPack(com.sgsreplica.core.model.Workspace.detect());
    }

    public void resetToConfig() {
        step = Step.CONFIG;
        scrollRow = 0;
        dragAccumPx = 0f;
    }

    public void render() {
        cells.clear();
        // V7 官网逐控件复刻：官方 gameBg 全屏底图（0 自绘底）+ 官方窗口 RankWindowBg1
        ui.drawPngCover(batch, "res/assets/gameBg.png", 0, 0, 1600, 900);
        ui.drawFrameNinePatch(batch, "res/assets/baseUI/baseComp.atlas", "RankWindowBg1.png",
                90, 60, 1420, 780, 40, 60);
        if (step == Step.CONFIG) {
            renderConfig();
        } else {
            renderDraft();
        }
    }

    private void renderConfig() {
        M2Draw.text(batch, fonts.title, "身份局配置 · 标准包 26 将", 140, 96, M2Draw.GOLD);
        M2Draw.textScaled(batch, fonts.body, "标准包 26 将 / 41 技能已收口 · 当前默认 5 人身份局，可选人数", 140, 142, M2Draw.TEXT, 1f);

        M2Draw.textScaled(batch, fonts.body, "游戏人数（点击切换）：", 140, 210, M2Draw.GOLD, 1f);
        int[] counts = {4, 5, 6, 8};
        for (int i = 0; i < counts.length; i++) {
            int c = counts[i];
            addBtn(c + " 人" + (c == 5 ? "（默认）" : ""), 140 + i * 200, 250, 184, 54,
                    c == playerCount, 1, c, 0);
        }

        M2Draw.textScaled(batch, fonts.body, "对局种子（同种子同选将可复现）：" + seed, 140, 344, M2Draw.GOLD, 1f);
        addBtn("种子 -1000", 140, 384, 170, 46, false, 20, 0, -1000L);
        addBtn("恢复默认种子", 330, 384, 190, 46, false, 21, 0, 20261228L);
        addBtn("种子 +1000", 540, 384, 170, 46, false, 22, 0, 1000L);

        M2Draw.textScaled(batch, fonts.body, "对局模式（仅已拥有武将可出战，练习可临时试用）：" + mode,
                140, 448, M2Draw.GOLD, 0.95f);
        String[] modes = {M12OwnershipState.MODE_IDENTITY, M12OwnershipState.MODE_2V2,
                M12OwnershipState.MODE_RANK, M12OwnershipState.MODE_PRACTICE};
        for (int i = 0; i < modes.length; i++) {
            addBtn(modes[i], 140 + i * 170, 484, 154, 44, mode.equals(modes[i]), 9, i, 0);
        }
        M2Draw.textScaled(batch, fonts.body, "玩家座位：座位 1（其余座位由 AI 驱动，暗置 AI 不读他人身份）", 140, 548, M2Draw.MUTED, 1f);
        addBtn("进入选将（选自己的武将）", 140, 592, 330, 60, true, 3, 0, 0);
        addBtn("随机补满直接开局", 500, 592, 280, 60, true, 4, 0, 0);
        addBtn("返回大厅", 820, 592, 200, 60, false, 8, 0, 0);
    }

    /** 当前联动武将池（随 B2 批次增长；网格不压缩格子，靠纵向滚动浏览）。 */
    public static List<Hero> draftPool() {
        List<Hero> pool = new java.util.ArrayList<>(
                com.sgsreplica.core.sgs.ai.B2Pack2Heroes.mixedPool142());
        pool.addAll(com.sgsreplica.core.sgs.ai.B2Pack3Heroes.pack3All());
        pool.addAll(com.sgsreplica.core.sgs.ai.B2Pack4Heroes.pack4All());
        pool.addAll(com.sgsreplica.core.sgs.ai.B2Pack5Heroes.pack5All());
        pool.addAll(com.sgsreplica.core.sgs.ai.B2Pack6Heroes.pack6All());
        pool.addAll(com.sgsreplica.core.sgs.ai.B2Pack7Heroes.pack7All());
        pool.addAll(com.sgsreplica.core.sgs.ai.B2Pack8Heroes.pack8All());
        pool.addAll(com.sgsreplica.core.sgs.ai.B2Pack9Heroes.pack9All());
        return pool;
    }

    /** 固定 8 列 × 6 行大格布局；分页按 48 将一组，行滚动可平滑跨页。 */
    public static GridLayout computeGridLayout(int poolSize, int requestedPage) {
        int n = Math.max(0, poolSize);
        int cols = GRID_COLS;
        int rowsPerPage = GRID_VISIBLE_ROWS;
        int pageSize = cols * rowsPerPage;
        int totalPages = Math.max(1, (n + pageSize - 1) / pageSize);
        int page = Math.max(0, Math.min(totalPages - 1, requestedPage));
        float cw = (GRID_INNER_W - (cols - 1) * GRID_GX) / cols;
        float ch = Math.min(GRID_CELL_H,
                (GRID_AVAIL_H - (rowsPerPage - 1) * GRID_GY) / rowsPerPage);
        float gridW = cols * cw + (cols - 1) * GRID_GX;
        float startX = GRID_INNER_X + (GRID_INNER_W - gridW) / 2f;
        return new GridLayout(cols, rowsPerPage, pageSize, totalPages, page,
                startX, GRID_TOP, cw, ch);
    }

    /** 当前可滚动的最大顶部行号。 */
    public static int maxScrollRow(int poolSize) {
        GridLayout gl = computeGridLayout(poolSize, 0);
        int totalRows = (Math.max(0, poolSize) + gl.cols() - 1) / gl.cols();
        return Math.max(0, totalRows - gl.rowsPerPage());
    }

    /** 滚轮向上/向下按行滚动；返回 true 表示由选将页消费。 */
    public boolean handleScroll(float amountY) {
        if (step != Step.DRAFT) {
            return false;
        }
        int delta = amountY < 0f ? 1 : -1;
        scrollRow = Math.max(0, Math.min(maxScrollRow(draftPool().size()), scrollRow + delta));
        dragAccumPx = 0f;
        return true;
    }

    /** 拖拽累计像素达到阈值后按行滚动；仅在 DRAFT 生效。 */
    public boolean handleDragPixels(float deltaScreenY) {
        if (step != Step.DRAFT) {
            return false;
        }
        dragAccumPx += deltaScreenY;
        int rows = (int) (dragAccumPx / GRID_DRAG_PX_PER_ROW);
        if (rows != 0) {
            dragAccumPx -= rows * GRID_DRAG_PX_PER_ROW;
            scrollRow = Math.max(0, Math.min(maxScrollRow(draftPool().size()), scrollRow + rows));
        }
        return true;
    }

    private void renderDraft() {
        M2Draw.text(batch, fonts.title, "选将 · 已拥有 " + ownership.ownedGenerals.size() + " 将 / 卡池 "
                + draftPool().size() + " 将 · 已选 " + picked.size() + " 名（" + mode + "）",
                140, 90, M2Draw.GOLD);
        List<Hero> pool = draftPool();
        GridLayout gl = computeGridLayout(pool.size(), 0);
        int totalRows = (pool.size() + gl.cols() - 1) / gl.cols();
        scrollRow = Math.max(0, Math.min(maxScrollRow(pool.size()), scrollRow));
        draftPage = scrollRow / gl.rowsPerPage();
        int firstRow = scrollRow;
        int lastRow = Math.min(totalRows - 1, firstRow + gl.rowsPerPage() - 1);
        for (int r = firstRow; r <= lastRow; r++) {
            for (int c = 0; c < gl.cols(); c++) {
                int i = r * gl.cols() + c;
                if (i < pool.size()) {
                    renderHeroCell(pool.get(i), gl.cellX(c),
                            GRID_TOP + (r - firstRow) * (gl.ch() + GRID_GY), gl.cw(), gl.ch());
                }
            }
        }
        addBtn("确认开局", 140, 680, 220, 52, true, 6, 0, 0);
        addBtn("清空重选", 380, 680, 180, 52, false, 71, 0, 0);
        addBtn("返回人数配置", 580, 680, 220, 52, false, 72, 0, 0);
        String tip = "提示：已联动 " + pool.size() + " 将 · 灰格未拥有锁定 · 滚轮/拖动上下浏览 · 第 "
                + (firstRow + 1) + "-" + (lastRow + 1) + " 行 / 共 " + totalRows + " 行";
        M2Draw.textScaled(batch, fonts.small, tip, 830, 696, M2Draw.MUTED, 0.78f);
        addBtn("▲ 上翻", 1240, 680, 120, 52, false, 73, 0, 0);
        addBtn("▼ 下翻", 1372, 680, 120, 52, false, 74, 0, 0);
    }

    /** 已拥有彩色可选 / 未拥有灰锁定＋获取途径标签两态渲染，保持 8×6 大格尺寸不变。 */
    private void renderHeroCell(Hero h, float x, float y, float cw, float ch) {
        int cid = h.getGeneralId();
        String label = ownership.deployLabel(cid, mode);
        boolean locked = M12OwnershipState.LABEL_LOCKED.equals(label);
        boolean sel = picked.contains(cid);
        Color bg = sel ? new Color(0.36f, 0.29f, 0.16f, 1f)
                : locked ? new Color(0.10f, 0.11f, 0.14f, 1f) : M2Draw.PANEL;
        M2Draw.rect(batch, white, x, y, cw, ch, bg);
        ui.drawFrameNinePatch(batch, "res/assets/baseUI/baseUI.atlas", "DressShowBg.png",
                x, y, cw, ch, 12, 16);
        if (sel) M2Draw.border(batch, white, x, y, cw, ch, M2Draw.GOLD, 2.5f);
        TextureRegion img = gridPortrait(cid);
        float pw = Math.min(58f, cw * 0.34f);
        float ph = Math.min(70f, ch - 8f);
        if (img != null) {
            M2Draw.image(batch, img, x + 4, y + (ch - ph) / 2f, pw, ph);
            if (locked) {
                M2Draw.rect(batch, white, x + 4, y + (ch - ph) / 2f, pw, ph,
                        new Color(0.08f, 0.09f, 0.12f, 0.62f));
            }
        } else {
            M2Draw.rect(batch, white, x + 4, y + (ch - ph) / 2f, pw, ph, M2Draw.PANEL2);
            M2Draw.textScaled(batch, fonts.body, h.getName().substring(0, 1),
                    x + 12, y + ch * 0.55f, locked ? M2Draw.MUTED : M2Draw.GOLD, 1.1f);
        }
        float nameScale = Math.max(0.55f,
                Math.min(0.92f, (cw - pw - 16f) / Math.max(1f, h.getName().length() * 19f)));
        M2Draw.textScaled(batch, fonts.body, h.getName(), x + pw + 10, y + 32f,
                locked ? M2Draw.MUTED : M2Draw.TEXT, nameScale);
        String country = switch (h.getCountry()) {
            case 1 -> "魏";
            case 2 -> "蜀";
            case 3 -> "吴";
            case 5 -> "神";
            default -> "群";
        };
        M2Draw.textScaled(batch, fonts.small, country + " · " + h.getHpLimit() + "血",
                x + pw + 10, y + 54f, M2Draw.MUTED, 0.72f);
        String badge = locked ? "锁定·" + M12AcquisitionCatalog.acquisitionLabelFor(cid) : label;
        M2Draw.textScaled(batch, fonts.small, badge, x + pw + 10, y + 12f,
                locked ? M2Draw.MUTED : M2Draw.GOLD, 0.64f);
        Cell cell = new Cell();
        cell.x = x;
        cell.y = y;
        cell.w = cw;
        cell.h = ch;
        cell.action = 5;
        cell.value = cid;
        cells.add(cell);
    }

    /** 网格自持纹理缓存：避免通用贴图缓存 80 张 LRU 在 >80 格同屏时逐帧淘汰重建。 */
    private TextureRegion gridPortrait(int generalId) {
        if (ownedPortraits.containsKey(generalId)) {
            return new TextureRegion(ownedPortraits.get(generalId));
        }
        if (!ownedPortraitMisses.contains(generalId)) {
            try {
                if (portraitResByGeneral == null) {
                    portraitResByGeneral = new java.util.HashMap<>();
                    com.sgsreplica.core.model.Workspace ws = com.sgsreplica.core.model.Workspace.detect();
                    java.nio.file.Path tsv = ws.resolve("work/m2_data/general_ui.tsv");
                    if (java.nio.file.Files.isRegularFile(tsv)) {
                        for (String line : java.nio.file.Files.readAllLines(tsv)) {
                            String[] p = line.split("\t");
                            if (p.length >= 2 && p[0].trim().matches("\\d+")) {
                                portraitResByGeneral.put(Integer.parseInt(p[0].trim()), p[1].trim());
                            }
                        }
                    }
                }
                String res = portraitResByGeneral.getOrDefault(generalId, String.valueOf(generalId));
                com.sgsreplica.core.model.Workspace ws = com.sgsreplica.core.model.Workspace.detect();
                for (String dir : com.sgsreplica.game.MatchAssets.PORTRAIT_DIRS) {
                    String rel = "res/assets/runtime/general/" + dir + "/" + res + ".png";
                    java.nio.file.Path p = ws.resolve("assets_m2/" + rel);
                    if (!java.nio.file.Files.isRegularFile(p) && rel.startsWith("res/assets/")) {
                        p = ws.resolve("assets/web/" + rel.substring("res/assets/".length()));
                    }
                    if (java.nio.file.Files.isRegularFile(p)) {
                        com.badlogic.gdx.graphics.Texture t = new com.badlogic.gdx.graphics.Texture(
                                com.badlogic.gdx.Gdx.files.absolute(p.toString()));
                        t.setFilter(com.badlogic.gdx.graphics.Texture.TextureFilter.Linear,
                                com.badlogic.gdx.graphics.Texture.TextureFilter.Linear);
                        ownedPortraits.put(generalId, t);
                        return new TextureRegion(t);
                    }
                }
            } catch (Exception ignored) {
                // 回退到 MatchAssets 既有链
            }
            ownedPortraitMisses.add(generalId);
        }
        return assets.portrait(generalId);
    }

    /** 释放网格自持贴图（宿主销毁时或测试结束后调用）。 */
    public void disposeOwnedPortraits() {
        for (com.badlogic.gdx.graphics.Texture t : ownedPortraits.values()) {
            t.dispose();
        }
        ownedPortraits.clear();
        ownedPortraitMisses.clear();
    }

    private void addBtn(String label, float x, float y, float w, float h, boolean primary,
                        int action, int value, long longValue) {
        ui.drawFrameNinePatch(batch, "res/assets/baseUI/baseUI.atlas",
                primary ? "window_btn_over.png" : "window_btn_normal.png", x, y, w, h, 32, 10);
        M2Draw.textScaled(batch, fonts.body, label, x + 14, y + (h - 20) / 2f - 2, M2Draw.TEXT, 0.95f);
        Cell c = new Cell();
        c.x = x;
        c.y = y;
        c.w = w;
        c.h = h;
        c.action = action;
        c.value = value;
        c.longValue = longValue;
        cells.add(c);
    }

    public boolean handleLeft(float tx, float ty) {
        for (int i = cells.size() - 1; i >= 0; i--) {
            Cell c = cells.get(i);
            if (tx >= c.x && tx <= c.x + c.w && ty >= c.y && ty <= c.y + c.h) {
                onCell(c);
                return true;
            }
        }
        return false;
    }

    private void onCell(Cell c) {
        switch (c.action) {
            case 1 -> playerCount = c.value;
            case 9 -> {
                String[] modes = {M12OwnershipState.MODE_IDENTITY, M12OwnershipState.MODE_2V2,
                        M12OwnershipState.MODE_RANK, M12OwnershipState.MODE_PRACTICE};
                if (c.value >= 0 && c.value < modes.length) {
                    setMode(modes[c.value]);
                }
            }
            case 20 -> seed += c.longValue;
            case 21 -> seed = c.longValue;
            case 22 -> seed += c.longValue;
            case 3 -> { step = Step.DRAFT; draftPage = 0; scrollRow = 0; dragAccumPx = 0f; }
            case 4 -> listener.onStartMatch(playerCount, seed, List.of());
            case 5 -> {
                if (!ownership.canDeploy(c.value, mode)) {
                    return;
                }
                if (picked.contains(c.value)) {
                    picked.remove(c.value);
                } else {
                    picked.clear();
                    if (!ownership.owns(c.value)) {
                        ownership.addTrial(c.value);
                    }
                    picked.add(c.value);
                }
            }
            case 6 -> listener.onStartMatch(playerCount, seed, new java.util.ArrayList<>(picked));
            case 71 -> picked.clear();
            case 72 -> step = Step.CONFIG;
            case 73 -> scrollRow = Math.max(0, scrollRow - 1);
            case 74 -> scrollRow = Math.min(maxScrollRow(draftPool().size()), scrollRow + 1);
            case 8 -> listener.onBackToHall();
            default -> { }
        }
    }

    public boolean handleKey(int keycode, int keyEsc, int keyEnter) {
        if (step == Step.DRAFT) {
            int maxRow = maxScrollRow(draftPool().size());
            if (keycode == com.badlogic.gdx.Input.Keys.UP || keycode == com.badlogic.gdx.Input.Keys.PAGE_UP) {
                scrollRow = Math.max(0, scrollRow - 1);
                return true;
            }
            if (keycode == com.badlogic.gdx.Input.Keys.DOWN
                    || keycode == com.badlogic.gdx.Input.Keys.PAGE_DOWN) {
                scrollRow = Math.min(maxRow, scrollRow + 1);
                return true;
            }
        }
        if (keycode == keyEsc) {
            if (step == Step.DRAFT) {
                step = Step.CONFIG;
            } else {
                listener.onBackToHall();
            }
            return true;
        }
        if (keycode == keyEnter) {
            if (step == Step.CONFIG) {
                step = Step.DRAFT;
            } else {
                listener.onStartMatch(playerCount, seed, new java.util.ArrayList<>(picked));
            }
            return true;
        }
        return false;
    }
}
