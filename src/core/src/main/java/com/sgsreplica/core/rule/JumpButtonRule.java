package com.sgsreplica.core.rule;

import com.sgsreplica.core.model.Workspace;

/**
 * jumpBtn 显示规则。
 *
 * <p>原网页端条件为 FuQinYiZhouConfiger.GetInstance().CheckShowOpenChestBoxBtn()
 * （hall_layout.json 中 jumpBtn.conditional），其真实取值依赖服务端/活动状态，尚未反解。
 * M1 用配置项 hall.jumpBtn.visible 代替；默认 true 的理由：与 hall_layout_preview.html
 * 的静态还原保持一致。真实条件 = TODO。
 */
public final class JumpButtonRule {
    public boolean visible(Workspace.DemoConfig config) {
        return config.showJumpBtn;
    }

    private JumpButtonRule() {
    }

    public static JumpButtonRule create() {
        return new JumpButtonRule();
    }
}
