package com.sgsreplica.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.utils.ScreenUtils;

import java.io.File;
import java.nio.ByteBuffer;

/** 从帧缓冲保存 PNG 截图。 */
public final class Screenshot {
    private Screenshot() {
    }

    /** 调用点须在 render() 内、本帧绘制完成之后；把 GL 的左下原点逐行翻转为图片的左上原点。 */
    public static void save(File file) {
        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        byte[] gl = ScreenUtils.getFrameBufferPixels(0, 0, w, h, false); // 原始帧缓冲：首行为画面最底行
        Pixmap pm = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        ByteBuffer out = pm.getPixels();
        int row = w * 4;
        for (int y = 0; y < h; y++) {
            out.position(y * row);
            out.put(gl, (h - 1 - y) * row, row);
        }
        out.position(0);
        File abs = file.getAbsoluteFile();
        //noinspection ResultOfMethodCallIgnored
        abs.getParentFile().mkdirs();
        PixmapIO.writePNG(Gdx.files.absolute(abs.getPath()), pm);
        pm.dispose();
    }
}
