package com.scheduler.common.vo;

import lombok.Data;

/**
 * 任务视图对象（列表展示）
 */
@Data
public class TaskVO {
    
    /**
     * 任务ID
     */
    private String taskId;
    
    /**
     * 用户ID
     */
    private String userId;
    
    /**
     * 任务类型
     */
    private String taskType;
    
    /**
     * 任务状态
     */
    private Integer status;
    
    /**
     * 状态描述
     */
    private String statusDesc;
    
    /**
     * 优先级
     */
    private Integer priority;
    
    /**
     * 当前阶段
     */
    private String currentStage;
    
    /**
     * 任务上下文（JSON 格式）
     */
    private String context;
    
    /**
     * 重试次数
     */
    private Integer retryCount;
    
    /**
     * 创建时间
     */
    private Long createTime;
    
    /**
     * 更新时间
     */
    private Long updateTime;

}
