package com.sgsreplica.core.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * hall_layout.json 中的一个控件节点（26 个之一）。纯 Java 数据类，不含任何渲染依赖。
 */
public final class HallControl {
    public final String id;
    public final String owner;
    public final String parentContainer;
    public final String controlType;
    public final String factory;
    public final boolean componentRoot;
    public final int x;
    public final int y;
    public final int w;
    public final int h;
    public final int absX;
    public final int absY;
    public final String sizeSource;
    public final String conditional;
    public final List<ResourceDetail> resources = new ArrayList<>();
    public final List<EventBinding> events = new ArrayList<>();
    public final String sourceRef;

    /** 图集皮肤：皮肤名 → 图集中的帧矩形。 */
    public static final class ResourceDetail {
        public final String skin;
        public final String atlasLocal;
        public final String imageLocal;
        public final String imageCdnUrl;
        public final int fx;
        public final int fy;
        public final int fw;
        public final int fh;

        ResourceDetail(Map<String, Object> m) {
            this.skin = str(m, "skin");
            this.atlasLocal = str(m, "atlas_local");
            this.imageLocal = str(m, "image_local");
            this.imageCdnUrl = str(m, "image_cdn_url");
            @SuppressWarnings("unchecked") Map<String, Object> f = (Map<String, Object>) m.get("frame");
            this.fx = f == null ? 0 : ((Number) f.get("x")).intValue();
            this.fy = f == null ? 0 : ((Number) f.get("y")).intValue();
            this.fw = f == null ? 0 : ((Number) f.get("w")).intValue();
            this.fh = f == null ? 0 : ((Number) f.get("h")).intValue();
        }

        public boolean hasFrame() {
            return fw > 0 && fh > 0;
        }
    }

    /** 事件绑定：事件名 + handler 的 文件:行号 出处。 */
    public static final class EventBinding {
        public final String event;
        public final String handler;
        public final int handlerPrettyLine;
        public final String source;

        EventBinding(Map<String, Object> m) {
            this.event = str(m, "event");
            this.handler = str(m, "handler");
            Long line = (Long) m.get("handler_pretty_line");
            this.handlerPrettyLine = line == null ? 0 : line.intValue();
            this.source = str(m, "source");
        }

        /** 例：onGeneralBtnClick @ main.pretty.js:331850 (main.min.js char 17017276) */
        public String describe() {
            return handler + " @ main.pretty.js:" + handlerPrettyLine + " (" + source + ")";
        }
    }

    @SuppressWarnings("unchecked")
    HallControl(Map<String, Object> m) {
        this.id = str(m, "id");
        this.owner = str(m, "owner");
        this.parentContainer = str(m, "parent_container");
        this.controlType = str(m, "control_type");
        this.factory = str(m, "factory");
        this.componentRoot = Boolean.TRUE.equals(m.get("is_component_root"));
        this.x = num(m, "x");
        this.y = num(m, "y");
        this.w = num(m, "w");
        this.h = num(m, "h");
        this.absX = num(m, "abs_x");
        this.absY = num(m, "abs_y");
        this.sizeSource = str(m, "size_source");
        this.conditional = str(m, "conditional");
        Map<String, Object> src = (Map<String, Object>) m.get("source");
        this.sourceRef = "main.pretty.js:" + (src == null ? "?" : src.get("pretty_line"))
                + " (" + str(m, "id") + " 创建于 " + (src == null ? "?" : src.get("method")) + ")";
        for (Map<String, Object> r : list(m, "resource_detail")) {
            resources.add(new ResourceDetail(r));
        }
        for (Map<String, Object> e : list(m, "events")) {
            events.add(new EventBinding(e));
        }
    }

    public boolean isText() {
        return "SgsText".equals(controlType);
    }

    public boolean isButton() {
        return "SgsFlatButton".equals(controlType);
    }

    /** 按首皮肤 = background.texture 规则取图（SgsFlatButton.InitSkins）。 */
    public ResourceDetail firstSkin() {
        for (ResourceDetail r : resources) {
            if (r.hasFrame()) {
                return r;
            }
        }
        return null;
    }

    private static String str(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v == null ? "" : String.valueOf(v);
    }

    private static int num(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v instanceof Number ? ((Number) v).intValue() : 0;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> list(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v instanceof List ? (List<Map<String, Object>>) v : new ArrayList<>();
    }
}
