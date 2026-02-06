package com.scheduler.worker.handler;

import lombok.Data;

/**
 * 任务执行结果
 * 
 * 封装任务执行的结果和下一阶段信息
 * 
 * 需求：11.2
 * 
 * @param <T> 结果数据类型
 */
@Data
public class TaskResult<T> {
    
    /**
     * 执行结果数据
     */
    private T result;
    
    /**
     * 下一阶段信息
     * 如果为 null，表示任务完成
     * 如果不为 null，表示需要进入下一阶段
     */
    private NextStage nextStage;
    
    /**
     * 创建成功结果（无下一阶段）
     * 
     * @param result 结果数据
     * @param <T> 结果类型
     * @return 任务结果
     */
    public static <T> TaskResult<T> success(T result) {
        TaskResult<T> taskResult = new TaskResult<>();
        taskResult.setResult(result);
        taskResult.setNextStage(null);
        return taskResult;
    }
    
    /**
     * 创建成功结果（有下一阶段）
     * 
     * @param result 结果数据
     * @param nextStage 下一阶段信息
     * @param <T> 结果类型
     * @return 任务结果
     */
    public static <T> TaskResult<T> next(T result, NextStage nextStage) {
        TaskResult<T> taskResult = new TaskResult<>();
        taskResult.setResult(result);
        taskResult.setNextStage(nextStage);
        return taskResult;
    }
    
    /**
     * 判断是否有下一阶段
     * 
     * @return true 表示有下一阶段，false 表示任务完成
     */
    public boolean hasNextStage() {
        return nextStage != null;
    }
}
