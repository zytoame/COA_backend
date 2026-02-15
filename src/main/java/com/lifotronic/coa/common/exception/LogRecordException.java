package com.lifotronic.coa.common.exception;

/**
 * 操作日志异常
 */
public class LogRecordException extends CommonException {

    public LogRecordException(Throwable cause) {
        super(cause, 900);
    }

    public LogRecordException(String message) {
        super(message, 900);
    }

    public LogRecordException(String message, Throwable cause) {
        super(message, cause, 900);
    }
}
