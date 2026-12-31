package com.sgsreplica.game;

import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;

import java.util.function.Supplier;

/** 宿主级设置页服务器时间状态覆盖层：不改 SettingsPage.java 文件与 SHA，显示「服务器状态与时间校准」。 */
public final class ServerTimeStatusOverlay extends Group {
    private final TextureRegion white;
    private final BitmapFont font;
    private final Supplier<String> statusLine;
    private final Runnable onOpen;
    private final float x = 1085f, y = 16f, w = 320f, h = 52f;

    public ServerTimeStatusOverlay(TextureRegion white, BitmapFont font, Supplier<String> statusLine,
                                   Runnable onOpen) {
        this.white = white;
        this.font = font;
        this.statusLine = statusLine;
        this.onOpen = onOpen;
        setBounds(0, 0, 1600, 900);
        setTouchable(Touchable.enabled);
        addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float px, float py) {
                float topDownY = getHeight() - py;
                if (px >= x && px <= x + w && topDownY >= y && topDownY <= y + h) {
                    onOpen.run();
                }
            }
        });
    }

    @Override
    public void draw(Batch b, float parentAlpha) {
        M2Draw.rect(b, white, x, y, w, h, M2Draw.PANEL2);
        M2Draw.border(b, white, x, y, w, h, M2Draw.GOLD_DIM, 1.2f);
        M2Draw.text(b, font, "服务器状态与时间校准", x + 12, y + 6, M2Draw.GOLD);
        M2Draw.text(b, font, statusLine.get(), x + 12, y + 27, M2Draw.TEXT);
    }
}
