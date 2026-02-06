package com.scheduler.common.exception;

import com.scheduler.common.constant.ErrorCode;

/**
 * 任务类型不存在异常
 */
public class TaskTypeNotFoundException extends BaseException {
    
    public TaskTypeNotFoundException() {
        super(ErrorCode.TASK_TYPE_NOT_FOUND);
    }
    
    public TaskTypeNotFoundException(String taskType) {
        super(ErrorCode.TASK_TYPE_NOT_FOUND.getCode(), "任务类型不存在: " + taskType);
    }
    
    public TaskTypeNotFoundException(String taskType, Throwable cause) {
        super(ErrorCode.TASK_TYPE_NOT_FOUND.getCode(), "任务类型不存在: " + taskType, cause);
    }
}
