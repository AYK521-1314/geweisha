package com.sgsreplica.core.extslot;

/** V1 扩展插槽异常（探测/安装/管理过程中的可读错误）。 */
public class ExtSlotException extends RuntimeException {
    public ExtSlotException(String message) {
        super(message);
    }

    public ExtSlotException(String message, Throwable cause) {
        super(message, cause);
    }
}
