package com.scheduler.worker.executor;

import com.scheduler.common.dto.TaskUpdateRequest;
import com.scheduler.common.vo.TaskVO;
import com.scheduler.worker.client.TaskServerClient;
import com.scheduler.worker.handler.NextStage;
import com.scheduler.worker.handler.TaskHandler;
import com.scheduler.worker.handler.TaskResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 任务执行器
 * 
 * 负责执行任务的核心逻辑：
 * 1. 获取 TaskHandler 实例
 * 2. 调用当前阶段的处理方法
 * 3. 处理执行结果（成功/失败/下一阶段）
 * 4. 上报结果到 Server
 * 
 * 需求：10.3, 10.4, 11.3
 */
@Slf4j
@Component("workerTaskExecutor")
public class TaskExecutor {
    
    @Autowired
    private ApplicationContext applicationContext;
    
    @Autowired
    private TaskServerClient taskServerClient;
    
    /**
     * 执行任务
     * 
     * @param task 任务信息
     * @param handlerClass Handler 类名
     */
    public void execute(TaskVO task, String handlerClass) {
        String taskId = task.getTaskId();

        long startTime = System.currentTimeMillis();
        
        try {
            // 1. 获取 TaskHandler 实例
            TaskHandler<?> handler = getTaskHandler(handlerClass);
            
            // 2. 执行任务处理方法
            TaskResult<?> result = handler.handleProcess(task);
            
            // 3. 处理执行结果
            handleResult(task, result, handler);
            
            long costTime = System.currentTimeMillis() - startTime;
            log.info("任务执行成功: taskId={}, costTime={}ms", taskId, costTime);
            
        } catch (Exception e) {
            long costTime = System.currentTimeMillis() - startTime;
            log.error("任务执行失败: taskId={}, costTime={}ms", taskId, costTime, e);
            
            // 4. 处理异常
            handleError(task, e, handlerClass);
        }
    }
    
    /**
     * 获取 TaskHandler 实例
     * 
     * @param handlerClass Handler 类名
     * @return TaskHandler 实例
     * @throws Exception 获取失败
     */
    @SuppressWarnings("unchecked")
    private TaskHandler<?> getTaskHandler(String handlerClass) throws Exception {
        try {
            // 尝试从 Spring 容器获取
            Class<?> clazz = Class.forName(handlerClass);
            return (TaskHandler<?>) applicationContext.getBean(clazz);
        } catch (Exception e) {
            log.error("获取 TaskHandler 失败: handlerClass={}", handlerClass, e);
            throw new Exception("获取 TaskHandler 失败: " + handlerClass, e);
        }
    }
    
    /**
     * 处理执行结果
     * 
     * @param task 任务信息
     * @param result 执行结果
     * @param handler Handler 实例
     */
    private void handleResult(TaskVO task, TaskResult<?> result, TaskHandler<?> handler) {
        String taskId = task.getTaskId();
        
        if (result.hasNextStage()) {
            // 有下一阶段：阶段转换
            NextStage nextStage = result.getNextStage();
            log.debug("任务{}更新至阶段:{}", taskId, nextStage.getStageName());
            
            TaskUpdateRequest request = new TaskUpdateRequest();
            request.setTaskType(task.getTaskType());
            request.setAction("transition");
            request.setNextStage(nextStage.getStageName());
            request.setContext(nextStage.getContext());
            
            try {
                taskServerClient.updateTask(taskId, request);
                log.debug("阶段转换上报成功: taskId={}", taskId);
            } catch (IOException e) {
                log.error("阶段转换上报失败: taskId={}", taskId, e);
                throw new RuntimeException("阶段转换上报失败", e);
            }
            
        } else {
            // 无下一阶段：任务完成
            log.debug("任务执行完成: taskId={}", taskId);
            
            TaskUpdateRequest request = new TaskUpdateRequest();
            request.setTaskType(task.getTaskType());
            request.setAction("complete");
            
            try {
                taskServerClient.updateTask(taskId, request);
                log.debug("任务完成上报成功: taskId={}", taskId);
                
                // 调用完成回调
                handler.handleFinish(task);
                
            } catch (IOException e) {
                log.error("任务完成上报失败: taskId={}", taskId, e);
                throw new RuntimeException("任务完成上报失败", e);
            }
        }
    }
    
    /**
     * 处理异常
     * 
     * @param task 任务信息
     * @param exception 异常
     * @param handlerClass Handler 类名
     */
    private void handleError(TaskVO task, Exception exception, String handlerClass) {
        String taskId = task.getTaskId();
        String errorMsg = exception.getMessage();
        
        log.error("处理任务异常: taskId={}, error={}", taskId, errorMsg);
        
        // 上报失败
        TaskUpdateRequest request = new TaskUpdateRequest();
        request.setTaskType(task.getTaskType());
        request.setAction("fail");
        request.setErrorMsg(errorMsg != null ? errorMsg : exception.getClass().getSimpleName());
        
        try {
            taskServerClient.updateTask(taskId, request);
            log.info("任务失败上报成功: taskId={}", taskId);
            
            // 尝试调用错误回调
            try {
                TaskHandler<?> handler = getTaskHandler(handlerClass);
                handler.handleError(task, errorMsg);
            } catch (Exception e) {
                log.warn("调用错误回调失败: taskId={}", taskId, e);
            }
            
        } catch (IOException e) {
            log.error("任务失败上报失败: taskId={}", taskId, e);
        }
    }
}
