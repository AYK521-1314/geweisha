package com.sgsreplica.core.sgs.model;

/** 局内天气（M3-0 仅建模普通与浓雾）。 */
public enum Weather {
    /** 普通天气。 */
    NORMAL,
    /** 浓雾（对应 Weather.GWTHeavyFog）。 */
    GWT_HEAVY_FOG
}
