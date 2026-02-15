package com.lifotronic.coa.common.exception;


/**
 * 业务异常
 */
public class BusinessException extends CommonException {

    public BusinessException(String message) {
        super(message,600);
    }

    public BusinessException(String message, Throwable cause) {
        super(message, cause, 600);
    }

    public BusinessException(Throwable cause) {
        super(cause, 600);
    }
}

