package com.scheduler.common.exception;

import com.scheduler.common.constant.ErrorCode;

/**
 * 任务状态非法异常
 */
public class InvalidTaskStateException extends BaseException {
    
    public InvalidTaskStateException() {
        super(ErrorCode.INVALID_TASK_STATE);
    }
    
    public InvalidTaskStateException(String message) {
        super(ErrorCode.INVALID_TASK_STATE, message);
    }
    
    public InvalidTaskStateException(String taskId, int currentState, int expectedState) {
        super(ErrorCode.INVALID_TASK_STATE, 
              String.format("任务状态非法: taskId=%s, current=%d, expected=%d", 
                           taskId, currentState, expectedState));
    }
}
