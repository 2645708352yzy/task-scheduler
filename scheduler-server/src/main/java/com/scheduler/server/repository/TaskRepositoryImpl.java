package com.scheduler.server.repository;

import com.scheduler.common.util.TimeUtil;
import com.scheduler.core.domain.Task;
import com.scheduler.core.repository.TaskRepository;
import com.scheduler.server.repository.mapper.TaskMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * TaskRepository MyBatis 实现
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class TaskRepositoryImpl implements TaskRepository {
    
    private final TaskMapper taskMapper;
    
    @Override
    public Task save(Task task, String tableName) {
        log.debug("保存任务到表 {}: taskId={}", tableName, task.getTaskId());
        taskMapper.insert(task, tableName);
        return task;
    }
    
    @Override
    public Task findByTaskId(String taskId, String tableName) {
        log.debug("根据 TaskId 查询任务: taskId={}, table={}", taskId, tableName);
        return taskMapper.findByTaskId(taskId, tableName);
    }
    
    @Override
    public List<Task> findPendingTasks(String tableName, int limit) {
        log.debug("查询 PENDING 任务: table={}, limit={}", tableName, limit);
        return taskMapper.findPendingTasks(tableName, limit);
    }

    @Override
    public List<Task> findAndLockPendingTasks(String tableName, int limit) {
        log.debug("查询并锁定 PENDING 任务: table={}, limit={}", tableName, limit);
        return taskMapper.findAndLockPendingTasks(tableName, limit);
    }
    
    @Override
    public int batchLock(List<String> taskIds, String executorId, String tableName) {
        if (taskIds == null || taskIds.isEmpty()) {
            return 0;
        }
        
        long now = TimeUtil.currentTimeMillis();
        log.debug("批量锁定任务: table={}, executorId={}, count={}", 
            tableName, executorId, taskIds.size());
        
        return taskMapper.batchLock(taskIds, executorId, now, now, tableName);
    }
    
    @Override
    public int update(Task task, String tableName) {
        log.debug("更新任务: taskId={}, table={}", task.getTaskId(), tableName);
        return taskMapper.update(task, tableName);
    }
    
    @Override
    public int updateStatus(String taskId, int status, String tableName) {
        long now = TimeUtil.currentTimeMillis();
        log.debug("更新任务状态: taskId={}, status={}, table={}", taskId, status, tableName);
        return taskMapper.updateStatus(taskId, status, now, tableName);
    }
    
    @Override
    public int updateForRetry(Task task, String tableName) {
        log.debug("更新任务为重试状态: taskId={}, retry={}/{}, table={}", 
            task.getTaskId(), task.getCurrentRetry(), task.getMaxRetries(), tableName);
        return taskMapper.update(task, tableName);
    }
    
    @Override
    public List<Task> findTimeoutTasks(String tableName, int status, long timeoutThreshold) {
        log.debug("查询超时任务: table={}, status={}, threshold={}", 
            tableName, status, timeoutThreshold);
        return taskMapper.findTimeoutTasks(tableName, status, timeoutThreshold);
    }
    
    @Override
    public List<Task> findByUserId(String userId, String tableName, int offset, int limit) {
        log.debug("根据 UserId 分页查询: userId={}, table={}, offset={}, limit={}", 
            userId, tableName, offset, limit);
        return taskMapper.findByUserId(userId, tableName, offset, limit);
    }
    
    @Override
    public long countAliveTasks(String tableName) {
        log.debug("统计存活任务数: table={}", tableName);
        return taskMapper.countAliveTasks(tableName);
    }
    
    @Override
    public long countTotalRows(String tableName) {
        log.debug("统计总行数: table={}", tableName);
        return taskMapper.countTotalRows(tableName);
    }
}
