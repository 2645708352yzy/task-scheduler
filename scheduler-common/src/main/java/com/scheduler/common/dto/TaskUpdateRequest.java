package com.scheduler.common.dto;

import lombok.Data;

/**
 * 任务更新请求
 */
@Data
public class TaskUpdateRequest {
    
    /**
     * 任务类型（用于路由）
     */
    private String taskType;
    
    /**
     * 下一阶段名称（阶段转换时使用）
     */
    private String nextStage;
    
    /**
     * 新的上下文（阶段转换时使用）
     */
    private String context;
    
    /**
     * 错误信息（失败时使用）
     */
    private String errorMsg;
    
    /**
     * 操作类型：complete, fail, transition
     */
    private String action;
}
