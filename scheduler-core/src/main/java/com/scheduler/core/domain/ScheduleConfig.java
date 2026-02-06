package com.scheduler.core.domain;

import lombok.Data;

/**
 * 任务调度配置（领域模型）
 * 
 * 职责：
 * 1. 封装任务类型的调度配置
 * 2. 提供配置参数验证
 * 3. 管理调度行为
 */
@Data
public class ScheduleConfig {
    
    /**
     * 数据库主键
     */
    private Long id;
    
    /**
     * 任务类型（唯一标识）
     */
    private String taskType;
    
    /**
     * 显示名称
     */
    private String displayName;
    
    // ========== 调度参数 ==========
    
    /**
     * 单次拉取任务数量上限
     */
    private Integer scheduleLimit;
    
    /**
     * 调度间隔（毫秒）
     */
    private Long scheduleIntervalMs;
    
    /**
     * 最大处理时间（毫秒）
     * 超过此时间的任务会被标记为超时
     */
    private Long maxProcessingTimeMs;
    
    // ========== 默认重试策略 ==========
    
    /**
     * 默认最大重试次数
     */
    private Integer defaultMaxRetries;
    
    /**
     * 默认重试间隔（毫秒）
     */
    private Long defaultRetryIntervalMs;
    
    // ========== 分表配置 ==========
    
    /**
     * 分表阈值（行数）
     * 当任务表行数超过此值时，触发分表扩容
     */
    private Integer partitionThreshold;
    
    /**
     * 是否启用
     * 0-禁用, 1-启用
     */
    private Integer enabled;
    
    // ========== 时间戳 ==========
    
    /**
     * 创建时间（毫秒）
     */
    private Long createdAt;
    
    /**
     * 更新时间（毫秒）
     */
    private Long updatedAt;
    
    // ========== 领域行为 ==========
    
    /**
     * 验证配置参数是否合法
     * 
     * @throws IllegalArgumentException 参数非法时抛出
     */
    public void validate() {
        if (taskType == null || taskType.trim().isEmpty()) {
            throw new IllegalArgumentException("taskType 不能为空");
        }
        
        if (taskType.length() > 64) {
            throw new IllegalArgumentException("taskType 长度不能超过 64 个字符");
        }
        
        if (scheduleLimit == null || scheduleLimit < 1 || scheduleLimit > 1000) {
            throw new IllegalArgumentException("scheduleLimit 必须在 1-1000 之间");
        }
        
        if (scheduleIntervalMs == null || scheduleIntervalMs < 1000) {
            throw new IllegalArgumentException("scheduleIntervalMs 不能小于 1000ms");
        }
        
        if (maxProcessingTimeMs == null || maxProcessingTimeMs < 1000) {
            throw new IllegalArgumentException("maxProcessingTimeMs 不能小于 1000ms");
        }
        
        if (defaultMaxRetries == null || defaultMaxRetries < 0 || defaultMaxRetries > 10) {
            throw new IllegalArgumentException("defaultMaxRetries 必须在 0-10 之间");
        }
        
        if (defaultRetryIntervalMs == null || defaultRetryIntervalMs < 0) {
            throw new IllegalArgumentException("defaultRetryIntervalMs 不能为负数");
        }
        
        if (partitionThreshold == null || partitionThreshold < 1000) {
            throw new IllegalArgumentException("partitionThreshold 不能小于 1000");
        }
    }
    
    /**
     * 判断是否启用
     * 
     * @return true-启用, false-禁用
     */
    public boolean isEnabled() {
        return enabled != null && enabled == 1;
    }
    
    /**
     * 启用配置
     */
    public void enable() {
        this.enabled = 1;
        this.updatedAt = System.currentTimeMillis();
    }
    
    /**
     * 禁用配置
     */
    public void disable() {
        this.enabled = 0;
        this.updatedAt = System.currentTimeMillis();
    }
}
