package com.scheduler.common.exception;

import com.scheduler.common.constant.ErrorCode;

/**
 * 数据库操作异常
 */
public class DatabaseException extends BaseException {
    
    public DatabaseException(String message) {
        super(ErrorCode.DATABASE_ERROR.getCode(), message);
    }
    
    public DatabaseException(String message, Throwable cause) {
        super(ErrorCode.DATABASE_ERROR.getCode(), message, cause);
    }
}
