package com.scheduler.server.service;

import com.scheduler.common.exception.TaskAcquireException;
import com.scheduler.core.domain.Task;
import com.scheduler.core.repository.TaskRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 任务获取服务
 * 职责：
 * 1. Worker 拉取待执行任务
 * 2. 使用 FOR UPDATE SKIP LOCKED 保证任务不重复拉取
 * 3. 批量锁定任务（更新状态为 EXECUTING）
 * 4. 按 OrderTime 升序返回任务
 */
@Slf4j
@Service
public class TaskAcquireService {
    
    @Autowired
    private TaskRepository taskRepository;
    
    @Autowired
    private TableRouter tableRouter;
    
    /**
     * 获取待执行任务
     * 
     * @param taskType 任务类型
     * @param executorId Worker 执行器ID
     * @param batchSize 批量大小
     * @return 任务列表
     */
    @Transactional(rollbackFor = Exception.class)
    public List<Task> acquireTasks(
            String taskType, 
            String executorId, 
            int batchSize) {
        
        log.debug("Worker 请求获取任务: taskType={}, executorId={}, batchSize={}", 
            taskType, executorId, batchSize);
        
        // 1. 参数验证
        validateAcquireParams(taskType, executorId, batchSize);
        
        try {
            // 2. 获取消费表名
            String readTable = tableRouter.getReadTable(taskType);
            
            log.debug("从表 {} 查询待执行任务", readTable);
            
            // 3. 查询并锁定 PENDING 任务（按 OrderTime 升序，SKIP LOCKED）
            // 注意：这里使用 SKIP LOCKED，多个 Worker 可以并发查询，互不阻塞
            List<Task> pendingTasks = taskRepository.findAndLockPendingTasks(
                readTable, batchSize);
            
            if (pendingTasks.isEmpty()) {
                log.debug("没有待执行任务: taskType={}, readTable={}", taskType, readTable);
                return Collections.emptyList();
            }
            
            log.info("查询到 {} 个待执行任务", pendingTasks.size());
            
            // 4. 批量锁定任务（更新状态为 EXECUTING）
            // 由于前面已经加了行锁，这里更新是安全的
            List<String> taskIds = pendingTasks.stream()
                .map(Task::getTaskId)
                .collect(Collectors.toList());
            
            int lockedCount = taskRepository.batchLock(taskIds, executorId, readTable);
            
            if (lockedCount != taskIds.size()) {
                log.warn("批量锁定任务数量不一致: expected={}, actual={}", 
                    taskIds.size(), lockedCount);
            }
            
            // 5. 更新任务内存状态
            for (Task task : pendingTasks) {
                // 在内存中更新状态为 EXECUTING，确保返回给 Worker 的对象反映了数据库中的最新状态（已锁定）
                task.lock(executorId);
            }
            
            log.info("任务获取并锁定成功: taskType={}, executorId={}, count={}", 
                taskType, executorId, pendingTasks.size());
            
            return pendingTasks;
            
        } catch (Exception e) {
            log.error("获取任务失败: taskType={}, executorId={}", taskType, executorId, e);
            throw new TaskAcquireException("获取任务失败: " + e.getMessage(), e);
        }
    }
    
    /**
     * 验证获取任务参数
     */
    private void validateAcquireParams(String taskType, String executorId, int batchSize) {
        if (taskType == null || taskType.trim().isEmpty()) {
            throw new TaskAcquireException("任务类型不能为空");
        }
        
        if (executorId == null || executorId.trim().isEmpty()) {
            throw new TaskAcquireException("执行器ID不能为空");
        }
        
        if (batchSize <= 0 || batchSize > 100) {
            throw new TaskAcquireException("批量大小必须在 1-100 之间");
        }
    }
}
