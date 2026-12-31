package com.sgsreplica.game;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.ImageButton;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.sgsreplica.core.model.HallControl;
import com.sgsreplica.core.model.HallLayout;
import com.sgsreplica.core.model.Workspace;
import com.sgsreplica.core.rule.JumpButtonRule;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 大厅场景：按 hall_layout.json 以 1600×900 设计坐标绝对定位还原 26 个控件。
 *
 * <p>坐标换算：Laya 的 y 轴向下，libGDX 向上，绘制位置 y = 设计高 − abs_y − 控件高。
 */
public final class HallScene extends Stage {
    private final HallLayout layout;
    private final TextureAtlas hallAtlas;
    private final TextureAtlas baseAtlas;
    private final TextureRegion white;
    private final Fonts fonts;
    private final Workspace.DemoConfig config;
    private final PlaceholderPanel panel;
    private final Map<String, Button> buttons = new LinkedHashMap<>();
    private final List<HallControl> rendered = new ArrayList<>();
    private StartBtnSkActor startBtnAnim;
    private int dashedPlaceholders;
    private int textActors;
    private int imageActors;

    public HallScene(CountingBatch batch, Viewport viewport, TextureAtlas hallAtlas, TextureAtlas baseAtlas,
                     TextureRegion white, Fonts fonts, HallLayout layout, Workspace.DemoConfig config) {
        super(viewport, batch);
        this.layout = layout;
        this.hallAtlas = hallAtlas;
        this.baseAtlas = baseAtlas;
        this.white = white;
        this.fonts = fonts;
        this.config = config;
        build();
        panel = new PlaceholderPanel(white, fonts);
        panel.setPosition((layout.designWidth - PlaceholderPanel.PANEL_W) / 2f,
                (layout.designHeight - PlaceholderPanel.PANEL_H) / 2f);
        addActor(panel);
    }

    private void build() {
        int h = layout.designHeight;
        boolean jumpVisible = JumpButtonRule.create().visible(config);
        for (HallControl c : layout.controls) {
            if (c.componentRoot) {
                if ("startBtn".equals(c.id)) {
                    // B3：替换 M1 虚线静态占位为 .sk 实播，矩形与 hall_layout.json 一致
                    float sx = c.absX, sy = h - c.absY - c.h;
                    startBtnAnim = new StartBtnSkActor(
                            System.getProperty("sk.json", "/workspace/sk_b1.json"),
                            System.getProperty("sk.png", "/workspace/assets/web/animate/fuqinyizhou/SF_fuqin_kaishi.png"),
                            sx, sy, c.w, c.h);
                    addActor(startBtnAnim);
                    // 透明命中按钮：不改变视觉，走既有 bind 占位面板与点击特效；位于动画之上、面板之下
                    ImageButton hit = new ImageButton(new ImageButton.ImageButtonStyle());
                    hit.setName(c.id);
                    hit.setSize(c.w, c.h);
                    hit.setPosition(sx, sy);
                    bind(hit, c);
                    hit.addListener(new ClickListener() {
                        @Override
                        public void clicked(InputEvent event, float x, float y) {
                            startBtnAnim.playClick();
                        }
                    });
                    addActor(hit);
                    buttons.put(c.id, hit);
                    rendered.add(c);
                    continue;
                }
                // 其他子组件外框：预览 HTML 为 1px 虚线框
                addActor(new DashedRect(white, c.absX, c.absY, c.w, c.h, h));
                dashedPlaceholders++;
                rendered.add(c);
            } else if (c.isButton()) {
                if ("jumpBtn".equals(c.id) && !jumpVisible) {
                    System.out.println("[NODE] 跳过 jumpBtn（hall.jumpBtn.visible=false）");
                    continue;
                }
                addActor(button(c, overSkin(c)));
                rendered.add(c);
            } else if (c.isText()) {
                if (config.debugLabels || "timeTxt".equals(c.id)) {
                    // 预览 HTML 仅给 timeTxt 一个占位文案；其余 13 个 SgsText 的文案在运行期写入，静态还原为空
                    String text = "timeTxt".equals(c.id) ? "活动时间(动态)" : c.id;
                    Color color = "timeTxt".equals(c.id) ? new Color(0xDE / 255f, 0xBA / 255f, 0x89 / 255f, 1f) : Color.YELLOW;
                    Label label = new Label(text, new Label.LabelStyle(config.debugLabels ? fonts.debug : fonts.text24, color));
                    label.setSize(c.w, c.h);
                    label.setPosition(c.absX, h - c.absY - c.h);
                    addActor(label);
                    textActors++;
                }
                rendered.add(c);
            } else {
                HallControl.ResourceDetail skin = c.firstSkin();
                if (skin != null) {
                    TextureRegion region = region(skin);
                    ImageButton.ImageButtonStyle style = new ImageButton.ImageButtonStyle();
                    style.imageUp = new TextureRegionDrawable(region);
                    ImageButton img = new ImageButton(style);
                    img.setSize(c.w, c.h);
                    img.setPosition(c.absX, h - c.absY - c.h);
                    if (!c.events.isEmpty()) {
                        bind(img, c);
                        buttons.put(c.id, img);
                    }
                    addActor(img);
                    imageActors++;
                }
                rendered.add(c);
            }
        }
    }

    private Button button(HallControl c, TextureRegion over) {
        ImageButton.ImageButtonStyle style = new ImageButton.ImageButtonStyle();
        style.imageUp = new TextureRegionDrawable(region(c.firstSkin()));
        if (over != null) {
            style.imageOver = new TextureRegionDrawable(over);
            style.imageDown = new TextureRegionDrawable(over);
        }
        ImageButton b = new ImageButton(style);
        b.setName(c.id);
        b.setSize(c.w, c.h);
        b.setPosition(c.absX, layout.designHeight - c.absY - c.h);
        bind(b, c);
        buttons.put(c.id, b);
        return b;
    }

    private void bind(Button b, HallControl c) {
        b.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                if (c.events.isEmpty()) {
                    // 例：switchBtn 在 FQYZEnemyPropView.createChildren 中无直接 .on 绑定（绑定位置 = TODO）
                    System.out.println("[CLICK] " + c.id + " | 无直接 .on 绑定（hall_layout.json events 为空），不弹面板");
                    return;
                }
                HallControl.EventBinding binding = c.events.get(0);
                System.out.println("[CLICK] " + c.id + " | 事件=" + binding.event + " | handler="
                        + binding.handler + " @ main.pretty.js:" + binding.handlerPrettyLine
                        + " (" + binding.source + ")");
                panel.open(c);
            }
        });
    }

    private TextureRegion overSkin(HallControl c) {
        for (int i = 1; i < c.resources.size(); i++) {
            if (c.resources.get(i).hasFrame()) {
                return region(c.resources.get(i));
            }
        }
        return null;
    }

    private TextureRegion region(HallControl.ResourceDetail r) {
        TextureAtlas atlas = r.atlasLocal.endsWith("fqyzBase.atlas") ? baseAtlas : hallAtlas;
        TextureRegion region = atlas.findRegion(r.skin);
        if (region == null) {
            throw new IllegalStateException("图集中找不到皮肤 " + r.skin + "（" + r.atlasLocal + "）");
        }
        if (region.getRegionWidth() != r.fw || region.getRegionHeight() != r.fh) {
            throw new IllegalStateException("皮肤 " + r.skin + " 帧尺寸不符: 图集 "
                    + region.getRegionWidth() + "x" + region.getRegionHeight() + " ≠ 布局 " + r.fw + "x" + r.fh);
        }
        return region;
    }

    public Button button(String id) {
        return buttons.get(id);
    }

    public StartBtnSkActor startBtnAnim() {
        return startBtnAnim;
    }

    @Override
    public void dispose() {
        super.dispose();
        if (startBtnAnim != null) startBtnAnim.dispose();
    }

    public PlaceholderPanel panel() {
        return panel;
    }

    public Map<String, Button> buttons() {
        return buttons;
    }

    public int buttonCount() {
        return buttons.size();
    }

    public Map<String, Integer> stats() {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put("nodes_total", layout.controls.size());
        m.put("nodes_rendered", rendered.size());
        m.put("buttons", buttons.size());
        m.put("images", imageActors);
        m.put("texts", textActors);
        m.put("dashed_placeholders", dashedPlaceholders);
        return m;
    }
}
