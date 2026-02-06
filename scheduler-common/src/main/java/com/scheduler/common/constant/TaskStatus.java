package com.scheduler.common.constant;

import lombok.Getter;

/**
 * 任务状态枚举
 */
@Getter
public enum TaskStatus {
    /**
     * 待处理
     */
    PENDING(1, "待处理"),
    
    /**
     * 执行中
     */
    EXECUTING(2, "执行中"),
    
    /**
     * 成功
     */
    SUCCESS(4, "成功"),
    
    /**
     * 失败
     */
    FAILED(8, "失败");
    
    private final int code;
    private final String description;
    
    TaskStatus(int code, String description) {
        this.code = code;
        this.description = description;
    }

    /**
     * 根据状态码获取枚举
     */
    public static TaskStatus fromCode(int code) {
        for (TaskStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new IllegalArgumentException("Unknown task status code: " + code);
    }
    
    /**
     * 判断是否为终态
     */
    public boolean isTerminal() {
        return this == SUCCESS || this == FAILED;
    }
    
    /**
     * 判断是否可以转换到目标状态
     */
    public boolean canTransitionTo(TaskStatus target) {
        if (target == null) {
            return false;
        }

        if (this == PENDING) {
            return target == EXECUTING;
        }

        if (this == EXECUTING) {
            return target == SUCCESS || target == FAILED;
        }

        if (this == FAILED) {
            return target == PENDING;
        }

        return false;
    }
}
