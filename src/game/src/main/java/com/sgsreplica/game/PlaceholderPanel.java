package com.sgsreplica.game;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.sgsreplica.core.model.HallControl;

/** 点击大厅按钮后弹出的占位面板：纯色底 + 标题 + 关闭钮。 */
public final class PlaceholderPanel extends Group {
    public static final int PANEL_W = 660;
    public static final int PANEL_H = 340;
    private final Label title;
    private final Label body;
    private final Button closeBtn;
    private HallControl current;
    private final Button activityEntryBtn;
    private final Button spiritEntryBtn;
    private Runnable onOpenActivity;
    private Runnable onOpenSpirit;

    public PlaceholderPanel(TextureRegion white, Fonts fonts) {
        setSize(PANEL_W, PANEL_H);
        setVisible(false);

        Image bg = new Image(white);
        bg.setSize(PANEL_W, PANEL_H);
        bg.setColor(new Color(0.11f, 0.13f, 0.19f, 0.97f));
        addActor(bg);
        DashedRect border = new DashedRect(white, 0, 0, PANEL_W, PANEL_H, PANEL_H, 10, 6, 2);
        border.setColor(new Color(0.87f, 0.73f, 0.54f, 1f));
        addActor(border);

        title = new Label("", new Label.LabelStyle(fonts.title, new Color(0.99f, 0.86f, 0.54f, 1f)));
        title.setPosition(28, PANEL_H - 66);
        addActor(title);

        body = new Label("", new Label.LabelStyle(fonts.body, Color.LIGHT_GRAY));
        body.setPosition(28, 96);
        addActor(body);

        Drawable up = new TextureRegionDrawable(white).tint(new Color(0.36f, 0.25f, 0.2f, 1f));
        Drawable over = new TextureRegionDrawable(white).tint(new Color(0.72f, 0.42f, 0.25f, 1f));
        closeBtn = new Button(up, over);
        closeBtn.setName("closeBtn");
        closeBtn.setSize(40, 36);
        closeBtn.setPosition(PANEL_W - 56, PANEL_H - 56);
        Label x = new Label("×", new Label.LabelStyle(fonts.close, Color.WHITE));
        x.setFillParent(true);
        closeBtn.addActor(x);
        closeBtn.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float px, float py) {
                close("closeBtn");
            }
        });
        addActor(closeBtn);

        activityEntryBtn = new Button(up, over);
        activityEntryBtn.setName("activityEntryBtn");
        activityEntryBtn.setSize(240, 42);
        activityEntryBtn.setPosition(28, 24);
        Label label = new Label("活动中心 / 签到福利", new Label.LabelStyle(fonts.body, Color.WHITE));
        label.setFillParent(true);
        activityEntryBtn.addActor(label);
        activityEntryBtn.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float px, float py) {
                triggerActivityEntry();
            }
        });
        addActor(activityEntryBtn);

        spiritEntryBtn = new Button(up, over);
        spiritEntryBtn.setName("spiritEntryBtn");
        spiritEntryBtn.setSize(220, 42);
        spiritEntryBtn.setPosition(280, 24);
        Label spLabel = new Label("将灵", new Label.LabelStyle(fonts.body, Color.WHITE));
        spLabel.setFillParent(true);
        spiritEntryBtn.addActor(spLabel);
        spiritEntryBtn.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float px, float py) {
                triggerSpiritEntry();
            }
        });
        addActor(spiritEntryBtn);
    }

    public void setOnOpenActivity(Runnable r) { this.onOpenActivity = r; }

    public void triggerActivityEntry() {
        if (onOpenActivity != null) onOpenActivity.run(); else close("activityEntryBtn");
    }

    public Button activityEntryBtn() { return activityEntryBtn; }

    public void setOnOpenSpirit(Runnable r) { this.onOpenSpirit = r; }

    public void triggerSpiritEntry() {
        if (onOpenSpirit != null) onOpenSpirit.run(); else close("spiritEntryBtn");
    }

    public Button spiritEntryBtn() { return spiritEntryBtn; }

    public boolean isOpen() {
        return isVisible();
    }

    public HallControl current() {
        return current;
    }

    public Button closeBtn() {
        return closeBtn;
    }

    public void open(HallControl c) {
        current = c;
        title.setText("占位面板：" + c.id);
        String handler = c.events.isEmpty() ? "（无直接绑定）" : c.events.get(0).describe();
        body.setText("由按钮 [" + c.id + "] 的点击事件打开\n网页端 handler：" + handler + "\n（M1 仅为交互占位，无业务逻辑）");
        setVisible(true);
    }

    public void close(String reason) {
        System.out.println("[PANEL] 关闭占位面板（" + reason + "），原按钮=" + (current == null ? "-" : current.id));
        current = null;
        setVisible(false);
    }
}
