package com.scheduler.worker.handler;

import com.scheduler.common.vo.TaskVO;

/**
 * 任务处理器接口
 * 
 * 业务开发者实现此接口来定义任务处理逻辑
 * 
 * 功能：
 * - handleProcess: 任务处理入口方法
 * - handleFinish: 任务最终成功时的回调
 * - handleError: 任务最终失败时的回调
 * 
 * 需求：11.1, 11.2, 11.3, 11.4, 11.5
 * 
 * @param <T> 任务结果类型
 */
public interface TaskHandler<T> {
    
    /**
     * 处理任务
     * 
     * 这是任务执行的入口方法，业务逻辑在此实现
     * 
     * @param task 任务信息，包含 taskId、currentStage、context 等
     * @return 任务执行结果
     * @throws Exception 处理异常
     */
    TaskResult<T> handleProcess(TaskVO task) throws Exception;
    
    /**
     * 任务最终成功时的回调
     * 
     * 当任务所有阶段都执行成功后调用此方法
     * 可用于清理资源、发送通知等后置处理
     * 
     * @param task 任务信息
     */
    default void handleFinish(TaskVO task) {
        // 默认空实现
    }
    
    /**
     * 任务最终失败时的回调
     * 
     * 当任务执行失败且不再重试时调用此方法
     * 可用于兜底处理、告警通知等
     * 
     * @param task 任务信息
     * @param errorMsg 错误信息
     */
    default void handleError(TaskVO task, String errorMsg) {
        // 默认空实现
    }
}
