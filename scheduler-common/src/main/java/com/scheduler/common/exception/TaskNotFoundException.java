package com.scheduler.common.exception;

import com.scheduler.common.constant.ErrorCode;

/**
 * 任务不存在异常
 */
public class TaskNotFoundException extends BaseException {
    
    public TaskNotFoundException() {
        super(ErrorCode.TASK_NOT_FOUND);
    }
    
    public TaskNotFoundException(String message) {
        super(ErrorCode.TASK_NOT_FOUND.getCode(), message);
    }
    
    public TaskNotFoundException(String taskId, Throwable cause) {
        super(ErrorCode.TASK_NOT_FOUND.getCode(), "任务不存在: " + taskId, cause);
    }
}
