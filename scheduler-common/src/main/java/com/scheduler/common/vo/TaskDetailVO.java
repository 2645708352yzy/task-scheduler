package com.scheduler.common.vo;

import lombok.Data;

/**
 * 任务详情视图对象
 */
@Data
public class TaskDetailVO extends TaskVO {
    
    /**
     * 任务参数
     */
    private String params;
    
    /**
     * 执行结果
     */
    private String result;
    
    /**
     * 错误信息
     */
    private String errorMsg;
    
    /**
     * 执行器ID
     */
    private String executorId;
    
    /**
     * 最大重试次数
     */
    private Integer maxRetries;
    
    /**
     * 执行超时时间（秒）
     */
    private Integer executeTimeoutSeconds;
    
    /**
     * 开始执行时间
     */
    private Long executeTime;
    
    /**
     * 完成时间
     */
    private Long finishTime;
}
