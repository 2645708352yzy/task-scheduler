package com.scheduler.common.constant;

import lombok.Getter;

/**
 * 错误码枚举
 */
@Getter
public enum ErrorCode {
    
    // ========== 成功 ==========
    SUCCESS(0, "成功"),
    
    // ========== 业务错误 1xxx ==========
    TASK_NOT_FOUND(1001, "任务不存在"),
    TASK_TYPE_NOT_FOUND(1002, "任务类型不存在"),
    INVALID_TASK_STATE(1003, "任务状态非法"),
    INVALID_PARAMETER(1004, "参数验证失败"),
    INVALID_PRIORITY(1005, "优先级超出范围"),
    INVALID_CONTEXT(1006, "任务上下文格式错误"),
    TASK_ALREADY_EXISTS(1007, "任务已存在"),
    CONFIG_VALIDATION_FAILED(1008, "配置参数验证失败"),
    CONFIG_NOT_FOUND(1009, "配置不存在"),
    INVALID_CONFIG(1010, "配置非法"),
    
    // ========== 系统错误 2xxx ==========
    LOCK_ACQUIRE_FAILED(2001, "分布式锁获取失败"),
    DATABASE_ERROR(2002, "数据库操作失败"),
    SERIALIZATION_ERROR(2003, "序列化失败"),
    TABLE_ROUTE_ERROR(2004, "分表路由失败"),
    REDIS_ERROR(2005, "Redis操作失败"),
    HTTP_REQUEST_ERROR(2006, "HTTP请求失败"),
    
    // ========== 未知错误 ==========
    UNKNOWN_ERROR(9999, "未知错误");
    
    private final int code;
    private final String message;
    
    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    /**
     * 根据错误码获取枚举
     */
    public static ErrorCode fromCode(int code) {
        for (ErrorCode errorCode : values()) {
            if (errorCode.code == code) {
                return errorCode;
            }
        }
        return UNKNOWN_ERROR;
    }
    
    /**
     * 判断是否为成功
     */
    public boolean isSuccess() {
        return this == SUCCESS;
    }
    
    /**
     * 判断是否为业务错误
     */
    public boolean isBusinessError() {
        return code >= 1000 && code < 2000;
    }
    
    /**
     * 判断是否为系统错误
     */
    public boolean isSystemError() {
        return code >= 2000 && code < 9000;
    }
}
