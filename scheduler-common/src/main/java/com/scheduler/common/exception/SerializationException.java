package com.scheduler.common.exception;

import com.scheduler.common.constant.ErrorCode;

/**
 * 序列化异常
 */
public class SerializationException extends BaseException {
    
    public SerializationException(String message) {
        super(ErrorCode.SERIALIZATION_ERROR.getCode(), message);
    }
    
    public SerializationException(String message, Throwable cause) {
        super(ErrorCode.SERIALIZATION_ERROR.getCode(), message, cause);
    }
}
