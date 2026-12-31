package com.sgsreplica.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.sgsreplica.core.model.Workspace;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.Map;

/** assets_m2 优先、assets/web 兜底的 LRU 贴图缓存（上限 80 张）。 */
public final class M2TextureCache {
    private static final int MAX = 80;
    private final Workspace ws;
    private final LinkedHashMap<String, Texture> cache = new LinkedHashMap<>(32, 0.75f, true);
    private final Map<String, Boolean> existsCache = new HashMap<>();
    public int hits, misses;

    public M2TextureCache(Workspace ws) {
        this.ws = ws;
    }

    public Path file(String key) {
        Path p = ws.resolve("assets_m2/" + key);
        if (java.nio.file.Files.isRegularFile(p)) return p;
        String webPrefix = "res/assets/";
        if (key.startsWith(webPrefix)) {
            Path q = ws.resolve("assets/web/" + key.substring(webPrefix.length()));
            if (java.nio.file.Files.isRegularFile(q)) return q;
        }
        return p;
    }

    public boolean exists(String key) {
        return existsCache.computeIfAbsent(key, k -> java.nio.file.Files.isRegularFile(file(k)));
    }

    public TextureRegion region(String key) {
        if (key == null || key.isEmpty()) { misses++; return null; }
        Texture t = cache.get(key);
        if (t != null) { hits++; return new TextureRegion(t); }
        Path p = file(key);
        if (!exists(key)) { misses++; return null; }
        try {
            t = new Texture(Gdx.files.absolute(p.toString()));
            t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            cache.put(key, t);
            hits++;
            trim();
            return new TextureRegion(t);
        } catch (RuntimeException e) {
            misses++;
            existsCache.put(key, false);
            return null;
        }
    }

    private void trim() {
        while (cache.size() > MAX) {
            var it = cache.entrySet().iterator();
            Map.Entry<String, Texture> eldest = it.next();
            eldest.getValue().dispose();
            it.remove();
        }
    }

    public int cachedCount() { return cache.size(); }

    public void dispose() {
        for (Texture t : cache.values()) t.dispose();
        cache.clear();
    }
}
