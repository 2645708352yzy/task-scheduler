package com.scheduler.server.service;

import com.scheduler.common.constant.TaskStatus;
import com.scheduler.core.domain.ScheduleConfig;
import com.scheduler.core.domain.Task;
import com.scheduler.core.repository.TaskRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 任务超时检测器
 * 职责：
 * 1. 定时扫描超时任务
 * 2. 处理超时任务（重试或标记失败）
 * 3. 记录超时日志
 */
@Slf4j
@Service
public class TaskTimeoutDetector {
    
    @Autowired
    private ConfigAppService configAppService;
    
    @Autowired
    private TaskRepository taskRepository;
    
    @Autowired
    private TableRouter tableRouter;
    
    /**
     * 检测超时任务
     * 每分钟执行一次
     */
    @Scheduled(fixedDelay = 60000)
    @Transactional(rollbackFor = Exception.class)
    public void detectTimeoutTasks() {
        log.debug("开始检测超时任务");
        
        try {
            // 1. 查询所有启用的 ScheduleConfig
            List<ScheduleConfig> configs = configAppService.listEnabledConfigs();
            
            if (configs.isEmpty()) {
                log.debug("没有启用的任务类型配置，跳过超时检测");
                return;
            }
            
            log.debug("检测到 {} 个启用的任务类型", configs.size());
            
            // 2. 遍历每个 TaskType
            for (ScheduleConfig config : configs) {
                try {
                    detectTimeoutTasksForType(config);
                } catch (Exception e) {
                    log.error("检测任务类型 {} 的超时任务失败", config.getTaskType(), e);
                    // 继续处理其他任务类型
                }
            }
            
            log.debug("超时任务检测完成");
            
        } catch (Exception e) {
            log.error("超时任务检测失败", e);
        }
    }
    
    /**
     * 检测指定任务类型的超时任务
     * 
     * @param config 任务类型配置
     */
    private void detectTimeoutTasksForType(ScheduleConfig config) {
        String taskType = config.getTaskType();
        long maxProcessingTimeMs = config.getMaxProcessingTimeMs();
        
        log.debug("检测任务类型 {} 的超时任务，最大处理时间: {}ms", 
            taskType, maxProcessingTimeMs);
        
        // 1. 计算超时阈值
        long timeoutThreshold = System.currentTimeMillis() - maxProcessingTimeMs;
        
        // 2. 获取所有活跃表
        String[] activeTables = tableRouter.getActiveTables(taskType);
        
        int totalTimeoutCount = 0;
        int retryCount = 0;
        int failedCount = 0;
        
        // 3. 遍历所有活跃表，查询超时任务
        for (String tableName : activeTables) {
            try {
                // 查询 EXECUTING 状态且 lockedAt 超时的任务
                List<Task> timeoutTasks = taskRepository.findTimeoutTasks(
                    tableName,
                    TaskStatus.EXECUTING.getCode(),
                    timeoutThreshold
                );
                
                if (timeoutTasks.isEmpty()) {
                    continue;
                }
                
                log.info("任务类型 {} 表 {} 检测到 {} 个超时任务", 
                    taskType, tableName, timeoutTasks.size());
                
                totalTimeoutCount += timeoutTasks.size();
                
                // 4. 处理每个超时任务
                for (Task task : timeoutTasks) {
                    try {
                        handleTimeoutTask(task, tableName);
                        
                        if (task.canRetry()) {
                            retryCount++;
                        } else {
                            failedCount++;
                        }
                        
                    } catch (Exception e) {
                        log.error("处理超时任务失败: taskId={}, tableName={}", 
                            task.getTaskId(), tableName, e);
                    }
                }
                
            } catch (Exception e) {
                log.error("查询表 {} 的超时任务失败", tableName, e);
            }
        }
        
        if (totalTimeoutCount > 0) {
            log.info("任务类型 {} 超时检测完成: 总计 {} 个超时任务，{} 个将重试，{} 个标记失败", 
                taskType, totalTimeoutCount, retryCount, failedCount);
        }
    }
    
    /**
     * 处理超时任务
     * 
     * @param task 超时任务
     * @param tableName 表名
     */
    private void handleTimeoutTask(Task task, String tableName) {
        String taskId = task.getTaskId();
        String errorMsg = String.format(
            "任务执行超时，锁定时间: %d, 当前时间: %d", 
            task.getLockedAt(), 
            System.currentTimeMillis()
        );
        
        // [ALERT] 标记，用于监控报警
        log.warn("[ALERT] 发现超时任务: taskId={}, executorId={}, lockedAt={}, currentRetry={}", 
            taskId, task.getExecutorId(), task.getLockedAt(), task.getCurrentRetry());
        
        // 1. 调用 task.fail 处理超时
        task.fail(errorMsg);
        
        // 2. 根据 canRetry 决定重试或失败
        if (task.canRetry()) {
            // 可以重试：更新为 PENDING 状态
            taskRepository.updateForRetry(task, tableName);
            
            log.info("超时任务将重试: taskId={}, currentRetry={}/{}", 
                taskId, task.getCurrentRetry(), task.getMaxRetries());
        } else {
            // 不可重试：标记为 FAILED
            taskRepository.update(task, tableName);
            
            log.error("[ALERT] 超时任务最终失败: taskId={}, executorId={}, currentRetry={}/{}", 
                taskId, task.getExecutorId(), task.getCurrentRetry(), task.getMaxRetries());
        }
    }
}
