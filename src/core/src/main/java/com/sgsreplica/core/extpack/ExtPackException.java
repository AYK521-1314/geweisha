package com.sgsreplica.core.extpack;

/** 扩展包清单/校验/加载失败异常（上层负责捕获并触发回退，不向 UI 传播卡死）。 */
public class ExtPackException extends RuntimeException {
    public ExtPackException(String message) { super(message); }
}
