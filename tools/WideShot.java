import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.utils.ScreenUtils;
import com.sgsreplica.game.AndroidHallGame;

/**
 * 宽屏铺满验收：在任意宽高比窗口下渲染原生对局页 / 旧主题页，确认无黑边、UI 居中。
 * 用法：java WideShot <宽> <高> <输出目录>
 */
public final class WideShot {
    public static void main(String[] args) throws Exception {
        final int wfx = Integer.parseInt(args[0]);
        final int hfx = Integer.parseInt(args[1]);
        final String outDir = args[2];
        Lwjgl3ApplicationConfiguration cfg = new Lwjgl3ApplicationConfiguration();
        cfg.setTitle("Geweisha Wide Shot");
        cfg.setWindowedMode(wfx, hfx);
        cfg.setForegroundFPS(60);
        cfg.setBackBufferConfig(8, 8, 8, 8, 16, 0, 0);
        new Lwjgl3Application(new ApplicationListener() {
            private AndroidHallGame game;
            private int stage = 0;
            private int stageFrames = 0;
            private boolean started = false;

            @Override public void create() { game = new AndroidHallGame(); game.create(); }

            @Override public void render() {
                game.render();
                stageFrames++;
                if (stage == 0 && stageFrames == 3) {
                    started = game.debugStartBattle("排位赛", 5);
                }
                if (stage == 0 && stageFrames == 20) capture("battle");
                if (stage == 0 && stageFrames == 26) {
                    game.debugSetTheme("palm_hall");
                    game.debugGo("LEGACY");
                    stage = 1; stageFrames = 0;
                }
                if (stage == 1 && stageFrames == 18) capture("legacy");
                if (stage == 1 && stageFrames == 24) {
                    System.out.println("WIDE_SHOT_OK " + wfx + "x" + hfx);
                    Gdx.app.exit();
                }
            }

            private void capture(String name) {
                int w = Gdx.graphics.getWidth(), h = Gdx.graphics.getHeight();
                byte[] rgba = ScreenUtils.getFrameBufferPixels(0, 0, w, h, true);
                Pixmap pm = new Pixmap(w, h, Pixmap.Format.RGBA8888);
                pm.getPixels().put(rgba, 0, rgba.length);
                pm.getPixels().flip();
                PixmapIO.writePNG(new com.badlogic.gdx.files.FileHandle(outDir + "/" + name + "_" + w + "x" + h + ".png"), pm);
                pm.dispose();
                System.out.println("SHOT_OK " + name + " " + w + "x" + h + " started=" + started);
            }

            @Override public void resize(int w, int h) { if (game != null) game.resize(w, h); }
            @Override public void pause() { if (game != null) game.pause(); }
            @Override public void resume() { if (game != null) game.resume(); }
            @Override public void dispose() { if (game != null) game.dispose(); }
        }, cfg);
    }
}
