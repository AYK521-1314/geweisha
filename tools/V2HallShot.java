import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.utils.ScreenUtils;
import com.sgsreplica.game.AndroidHallGame;
import java.io.File;

/** 样张 v2 全页面真实 libGDX 渲染与可玩性验收（Xvfb 桌面后端，使用 Android 相同源码）。 */
public final class V2HallShot {
    private static final String OUT_DIR = "/workspace/docs/shots/v2";

    public static void main(String[] args) throws Exception {
        new File(OUT_DIR).mkdirs();
        final String[] stages = {"hall", "more", "themes", "codex", "skins", "battle", "legacy"};
        Lwjgl3ApplicationConfiguration cfg = new Lwjgl3ApplicationConfiguration();
        cfg.setTitle("Geweisha V2 Hall Shot");
        cfg.setWindowedMode(1920, 1080);
        cfg.setForegroundFPS(60);
        cfg.setBackBufferConfig(8, 8, 8, 8, 16, 0, 0);
        new Lwjgl3Application(new ApplicationListener() {
            private AndroidHallGame game;
            private int frames = 0;
            private int stage = 0;
            private int stageFrames = 0;
            private boolean battleStarted = false;

            @Override public void create() {
                game = new AndroidHallGame();
                game.create();
            }

            @Override public void render() {
                game.render();
                frames++;
                stageFrames++;
                if (stage >= stages.length) {
                    System.out.println("V2_SHOT_ALL_OK stages=" + stages.length + " frames=" + frames);
                    Gdx.app.exit();
                    return;
                }
                String name = stages[stage];
                if (stage == 5) {
                    if (!battleStarted && stageFrames == 3) {
                        boolean ok = game.debugStartBattle("排位赛", 5);
                        battleStarted = true;
                        System.out.println("BATTLE_START ok=" + ok + " status=" + game.debugBattleStatus());
                    }
                    // 经 UI 交互链路投递真实意图：选牌 → 确定 → 结束出牌
                    if (stageFrames == 8) {
                        String before = game.debugBattleStatus();
                        game.debugBattleTapCard(0);
                        game.debugBattleConfirm();
                        System.out.println("BATTLE_INTENT_SELECT_CONFIRM before=" + before + " after=" + game.debugBattleStatus());
                    }
                    if (stageFrames == 16) {
                        game.debugBattleEndTurn();
                        System.out.println("BATTLE_INTENT_END_TURN status=" + game.debugBattleStatus());
                    }
                    if (stageFrames == 26) {
                        game.debugBattleAuto();
                    }
                }
                if (stageFrames == 24) {
                    int w = Gdx.graphics.getWidth(), h = Gdx.graphics.getHeight();
                    byte[] rgba = ScreenUtils.getFrameBufferPixels(0, 0, w, h, true);
                    Pixmap pm = new Pixmap(w, h, Pixmap.Format.RGBA8888);
                    pm.getPixels().put(rgba, 0, rgba.length);
                    pm.getPixels().flip();
                    String out = OUT_DIR + "/" + name + ".png";
                    PixmapIO.writePNG(new com.badlogic.gdx.files.FileHandle(out), pm);
                    pm.dispose();
                    System.out.println("SHOT_OK " + name + " page=" + game.debugPage()
                            + " status=" + game.debugBattleStatus() + " " + w + "x" + h);
                }
                if (stageFrames >= 30) {
                    stage++;
                    stageFrames = 0;
                    switch (stage) {
                        case 1: game.debugGo("MORE"); break;
                        case 2: game.debugGo("THEMES"); break;
                        case 3: game.debugGo("CODEX"); break;
                        case 4: game.debugGo("SKINS"); break;
                        case 5: break; // battle started above
                        case 6: game.debugSetTheme("palm_hall"); break;
                        default: break;
                    }
                }
            }

            @Override public void resize(int w, int h) { if (game != null) game.resize(w, h); }
            @Override public void pause() { if (game != null) game.pause(); }
            @Override public void resume() { if (game != null) game.resume(); }
            @Override public void dispose() { if (game != null) game.dispose(); }
        }, cfg);
    }
}
