package com.scheduler.core.domain;

import com.scheduler.common.constant.TaskStatus;
import com.scheduler.common.util.JsonUtil;
import com.scheduler.common.util.TimeUtil;
import lombok.Data;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Task 领域模型（任务聚合根）
 */
@Data
public class Task {
    
    // ========== 物理主键 ==========
    /**
     * 数据库自增ID
     */
    private Long id;

    // ========== 标识 ==========
    /**
     * 任务ID，格式：{snowflakeId}_{taskType}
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
    
    // ========== 阶段 ==========
    /**
     * 当前阶段
     */
    private String currentStage;
    
    /**
     * 任务上下文（JSON格式）
     */
    private String context;
    
    // ========== 状态 ==========
    /**
     * 任务状态：1-PENDING, 2-EXECUTING, 4-SUCCESS, 8-FAILED
     */
    private Integer status;
    
    /**
     * 优先级（0-1000）
     */
    private Integer priority;
    
    /**
     * 排序时间（用于优先级调度）
     * 计算公式：currentTime - priority
     */
    private Long orderTime;
    
    // ========== 执行 ==========
    /**
     * 执行器ID（Worker的唯一标识）
     */
    private String executorId;
    
    /**
     * 锁定时间（任务被Worker拉取的时间）
     */
    private Long lockedAt;
    
    // ========== 重试 ==========
    /**
     * 最大重试次数
     */
    private Integer maxRetries;
    
    /**
     * 重试间隔（毫秒）
     */
    private Long retryIntervalMs;
    
    /**
     * 当前重试次数
     */
    private Integer currentRetry;
    
    // ========== 日志 ==========
    /**
     * 调度日志（JSON格式）
     */
    private String scheduleLog;
    
    /**
     * 错误信息
     */
    private String errorMsg;
    
    // ========== 时间 ==========
    /**
     * 创建时间
     */
    private Long createdAt;
    
    /**
     * 更新时间
     */
    private Long updatedAt;
    
    // ========== 领域行为 ==========
    
    /**
     * 创建任务（静态工厂方法）
     */
    public static Task create(String taskId, String userId, String taskType, 
                             String initialStage, String context, 
                             int priority, int maxRetries, long retryIntervalMs) {
        Task task = new Task();
        
        long now = TimeUtil.currentTimeMillis();
        
        // 标识
        task.taskId = taskId;
        task.userId = userId;
        task.taskType = taskType;
        
        // 阶段
        task.currentStage = initialStage;
        task.context = context;
        
        // 状态
        task.status = TaskStatus.PENDING.getCode();
        task.priority = priority;
        task.orderTime = now - priority;  // 初始化 OrderTime
        
        // 执行
        task.executorId = null;
        task.lockedAt = null;
        
        // 重试
        task.maxRetries = maxRetries;
        task.retryIntervalMs = retryIntervalMs;
        task.currentRetry = 0;
        
        // 日志
        task.scheduleLog = JsonUtil.toJson(new ArrayList<>());
        task.errorMsg = null;
        
        // 时间
        task.createdAt = now;
        task.updatedAt = now;
        
        return task;
    }
    
    /**
     * 锁定任务（Worker拉取时调用）
     */
    public void lock(String executorId) {
        if (this.status == null || this.status != TaskStatus.PENDING.getCode()) {
            throw new IllegalStateException("任务状态非法，无法锁定: " + this.status);
        }

        long now = TimeUtil.currentTimeMillis();
        
        this.status = TaskStatus.EXECUTING.getCode();
        this.executorId = executorId;
        this.lockedAt = now;
        this.updatedAt = now;
        
        // 记录日志
        addScheduleLog("LOCKED", "任务被锁定", executorId);
    }
    
    /**
     * 阶段转换（进入下一阶段）
     */
    public void transitionTo(String nextStage, String newContext) {
        long now = TimeUtil.currentTimeMillis();
        
        this.currentStage = nextStage;
        this.context = newContext;
        this.status = TaskStatus.PENDING.getCode();
        this.orderTime = now - this.priority;  // 重新计算 OrderTime
        
        // 清空执行信息，使任务重新进入调度队列
        this.executorId = null;
        this.lockedAt = null;
        this.updatedAt = now;
        
        // 记录日志
        addScheduleLog("STAGE_TRANSITION", "进入下一阶段: " + nextStage, null);
    }
    
    /**
     * 标记任务完成
     */
    public void complete() {
        long now = TimeUtil.currentTimeMillis();
        
        this.status = TaskStatus.SUCCESS.getCode();
        this.updatedAt = now;
        
        // 记录日志
        addScheduleLog("COMPLETED", "任务执行成功", this.executorId);
    }
    
    /**
     * 标记任务失败
     */
    public void fail(String errorMsg) {
        long now = TimeUtil.currentTimeMillis();
        
        this.errorMsg = errorMsg;
        this.currentRetry++;
        this.updatedAt = now;
        
        if (canRetry()) {
            // 可以重试：计算重试延迟，更新状态为 PENDING
            long retryDelay = calculateRetryDelay();
            long retryTime = now + retryDelay;
            
            this.status = TaskStatus.PENDING.getCode();
            this.orderTime = retryTime - this.priority;  // 延迟后重试
            
            // 清空执行信息
            this.executorId = null;
            this.lockedAt = null;
            
            // 记录日志
            addScheduleLog("RETRY_SCHEDULED", 
                String.format("任务失败，将在 %d 毫秒后重试（第 %d/%d 次）", 
                    retryDelay, this.currentRetry, this.maxRetries), 
                this.executorId);
        } else {
            // 不可重试：标记为 FAILED
            this.status = TaskStatus.FAILED.getCode();
            
            // 记录日志
            addScheduleLog("FAILED", 
                String.format("任务最终失败（已重试 %d 次）", this.currentRetry), 
                this.executorId);
        }
    }
    
    /**
     * 判断是否可以重试
     */
    public boolean canRetry() {
        return this.currentRetry < this.maxRetries;
    }
    
    /**
     * 计算重试延迟（指数退避）
     * 公式：retryIntervalMs * 2^(currentRetry-1)
     */
    private long calculateRetryDelay() {
        if (currentRetry <= 1) {
            return retryIntervalMs;
        }
        // 使用位运算实现 2^(currentRetry-1)
        return retryIntervalMs << (currentRetry - 1);
    }
    
    /**
     * 添加调度日志
     */
    private void addScheduleLog(String event, String message, String executor) {
        try {
            List<Map<String, Object>> logs = parseScheduleLog();
            
            Map<String, Object> logEntry = new HashMap<>();
            logEntry.put("timestamp", TimeUtil.currentTimeMillis());
            logEntry.put("event", event);
            logEntry.put("message", message);
            if (executor != null) {
                logEntry.put("executor", executor);
            }
            logEntry.put("retry", this.currentRetry);
            
            logs.add(logEntry);
            
            this.scheduleLog = JsonUtil.toJson(logs);
        } catch (Exception e) {
            // 日志记录失败不影响主流程
        }
    }
    
    /**
     * 解析调度日志
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> parseScheduleLog() {
        try {
            if (this.scheduleLog == null || this.scheduleLog.isEmpty()) {
                return new ArrayList<>();
            }
            Object parsed = JsonUtil.fromJson(this.scheduleLog, List.class);
            return (List<Map<String, Object>>) parsed;
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }
    
    /**
     * 获取任务状态枚举
     */
    public TaskStatus getTaskStatus() {
        return TaskStatus.fromCode(this.status);
    }
    
    /**
     * 判断是否为终态
     */
    public boolean isTerminal() {
        return getTaskStatus().isTerminal();
    }
}
