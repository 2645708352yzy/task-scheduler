package com.scheduler.common.exception;

import com.scheduler.common.constant.ErrorCode;

/**
 * 任务获取异常
 */
public class TaskAcquireException extends BaseException {
    
    public TaskAcquireException(String message) {
        super(ErrorCode.LOCK_ACQUIRE_FAILED.getCode(), message);
    }
    
    public TaskAcquireException(String message, Throwable cause) {
        super(ErrorCode.LOCK_ACQUIRE_FAILED.getCode(), message, cause);
    }
}
