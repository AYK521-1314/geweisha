package com.sgsreplica.core.event;

import com.sgsreplica.core.model.HallControl;

/** 大厅按钮点击事件：携带控件与网页端 handler 的 文件:行号 出处。 */
public final class HallClickEvent {
    public final HallControl control;
    public final HallControl.EventBinding binding;

    public HallClickEvent(HallControl control, HallControl.EventBinding binding) {
        this.control = control;
        this.binding = binding;
    }

    public interface Listener {
        void onClick(HallClickEvent event);
    }
}
