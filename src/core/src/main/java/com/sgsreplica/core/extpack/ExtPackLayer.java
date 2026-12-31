package com.sgsreplica.core.extpack;

/** M6 四层独立扩展包层级：规则、立绘、骨骼动画、界面主题。 */
public enum ExtPackLayer {
    RulePack("RulePack"),
    PortraitPack("PortraitPack"),
    AnimPack("AnimPack"),
    UiThemePack("UiThemePack");

    private final String code;

    ExtPackLayer(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static ExtPackLayer fromCode(String s) {
        if (s != null) {
            for (ExtPackLayer l : values()) {
                if (l.code.equals(s.trim()) || l.name().equalsIgnoreCase(s.trim())) return l;
            }
        }
        throw new ExtPackException("未知扩展包层: " + s);
    }
}
