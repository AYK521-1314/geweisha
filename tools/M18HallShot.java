import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.utils.ScreenUtils;
import com.sgsreplica.game.AndroidHallGame;
import java.lang.reflect.Field;

/** M18 大厅原型真实 libGDX 1.14.2 渲染截图（Xvfb 桌面后端，使用相同 AndroidHallGame 源码）。 */
public final class M18HallShot {
    private static final String OUT_ORIG = "/workspace/docs/shots/m18/hall_orig_1600x900.png";
    private static final String OUT_KEEP = "/workspace/docs/shots/m18/hall_keep_theme_1600x900.png";

    public static void main(String[] args) throws Exception {
        final String mode = args.length > 0 ? args[0] : "orig";
        final String out = "keep".equals(mode) ? OUT_KEEP : OUT_ORIG;
        Lwjgl3ApplicationConfiguration cfg = new Lwjgl3ApplicationConfiguration();
        cfg.setTitle("Geweisha M18 Hall Shot");
        cfg.setWindowedMode(1600, 900);
        cfg.setForegroundFPS(60);
        cfg.setBackBufferConfig(8, 8, 8, 8, 16, 0, 0);
        new Lwjgl3Application(new ApplicationListener() {
            private AndroidHallGame hall;
            private boolean captured = false;
            private int frames = 0;

            @Override public void create() {
                // Android 端 internal 路径映射到 APK assets 根；桌面后端同样映射到 assets 根
                hall = new AndroidHallGame();
                hall.create();
                if ("keep".equals(mode)) {
                    try {
                        Field f = AndroidHallGame.class.getDeclaredField("theme");
                        f.setAccessible(true);
                        f.set(hall, "palm_hall");
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                }
            }
            @Override public void render() {
                hall.render();
                frames++;
                if (!captured && frames > 12) {
                    captured = true;
                    int w = Gdx.graphics.getWidth(), h = Gdx.graphics.getHeight();
                    byte[] rgba = ScreenUtils.getFrameBufferPixels(0, 0, w, h, true);
                    Pixmap pm = new Pixmap(w, h, Pixmap.Format.RGBA8888);
                    pm.getPixels().put(rgba, 0, rgba.length);
                    pm.getPixels().flip();
                    PixmapIO.writePNG(new com.badlogic.gdx.files.FileHandle(out), pm);
                    pm.dispose();
                    System.out.println("SHOT_OK " + out + " " + w + "x" + h + " frames=" + frames);
                    Gdx.app.exit();
                }
            }
            @Override public void resize(int w, int h) { hall.resize(w, h); }
            @Override public void pause() { hall.pause(); }
            @Override public void resume() { hall.resume(); }
            @Override public void dispose() { hall.dispose(); }
        }, cfg);
    }
}
