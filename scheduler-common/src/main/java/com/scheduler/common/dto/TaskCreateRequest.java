package com.scheduler.common.dto;

import lombok.Data;

import java.util.Map;

/**
 * 创建任务请求
 */
@Data
public class TaskCreateRequest {
    
    /**
     * 用户ID
     */
    private String userId;
    
    /**
     * 任务类型
     */
    private String taskType;
    
    /**
     * 任务参数（JSON 字符串）
     */
    private String params;
    
    /**
     * 优先级（可选，默认 NORMAL）
     */
    private Integer priority;
    
    /**
     * 最大重试次数（可选，使用配置默认值）
     */
    private Integer maxRetries;
    
    /**
     * 执行超时时间（秒，可选，使用配置默认值）
     */
    private Integer executeTimeoutSeconds;
    
    /**
     * 环境变量（可选）
     */
    private Map<String, String> env;
}
