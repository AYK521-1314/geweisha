package com.sgsreplica.game;

import java.nio.file.Path;

/** 启动参数。 */
public final class LaunchOptions {
    /** 非 null 时执行自动化序列并在该目录输出截图，随后做性能采样并退出。 */
    public final Path autoDir;
    /** hall（默认）、anim 或 sk。 */
    public final String screen;
    /** 帧率上限（无垂直同步时由 libGDX 限帧）。 */
    public final int fpsCap;
    /** 是否显式传入 --fps-cap（显式传入时优先于 demo.properties 的 hall.fpsMode）。 */
    public final boolean fpsCapExplicit;
    /** 性能采样时长（秒）。 */
    public final int perfSeconds;
    /** 每张截图前等待的帧数。 */
    public final int settleFrames;
    /** sk 分步验收步骤：0=完整流程，1/2/3=单步。 */
    public final int skStep;
    /** B3 大厅 startBtn 动画验收模式（配合 --auto 输出三张整屏截图与交互回归后退出）。 */
    public final boolean hallB3;
    /** M2 跨页或启动直达参数（如 item:611630100、gen:1）。 */
    public final String m2Arg;

    public LaunchOptions(String[] args) {
        Path auto = null;
        String screen = "hall";
        int cap = 60;
        boolean fpsExplicit = false;
        int perf = 8;
        int settle = 45;
        int skStep = 0;
        boolean hallB3 = false;
        String m2Arg = null;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--auto": auto = Path.of(args[++i]); break;
                case "--screen": screen = args[++i]; break;
                case "--fps-cap": cap = Integer.parseInt(args[++i]); fpsExplicit = true; break;
                case "--perf-seconds": perf = Integer.parseInt(args[++i]); break;
                case "--settle-frames": settle = Integer.parseInt(args[++i]); break;
                case "--sk-step": skStep = Integer.parseInt(args[++i]); break;
                case "--hall-b3": hallB3 = true; break;
                case "--m2-arg": m2Arg = args[++i]; break;
                case "--skin-item": m2Arg = "item:" + args[++i]; break;
                default: break;
            }
        }
        this.autoDir = auto;
        this.screen = screen;
        this.fpsCap = cap;
        this.fpsCapExplicit = fpsExplicit;
        this.perfSeconds = perf;
        this.settleFrames = settle;
        this.skStep = skStep;
        this.hallB3 = hallB3;
        this.m2Arg = m2Arg;
    }
}
