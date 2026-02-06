package com.scheduler.core.repository;

import com.scheduler.core.domain.Task;

import java.util.List;

/**
 * Task 仓储接口
 * 
 * 定义任务数据访问的抽象接口
 * 具体实现由基础设施层（scheduler-server）提供
 */
public interface TaskRepository {
    
    /**
     * 保存任务
     * 
     * @param task 任务实体
     * @param tableName 表名
     * @return 保存后的任务（包含生成的ID）
     */
    Task save(Task task, String tableName);
    
    /**
     * 根据 TaskId 查询任务
     * 
     * @param taskId 任务ID
     * @param tableName 表名
     * @return 任务实体，不存在返回 null
     */
    Task findByTaskId(String taskId, String tableName);
    
    /**
     * 查询 PENDING 状态的任务（按 OrderTime 升序）
     * 
     * @param tableName 表名
     * @param limit 查询数量上限
     * @return 任务列表
     */
    List<Task> findPendingTasks(String tableName, int limit);
    
    /**
     * 查询并锁定 PENDING 状态的任务（按 OrderTime 升序，使用 SKIP LOCKED）
     * 
     * @param tableName 表名
     * @param limit 查询数量上限
     * @return 任务列表
     */
    List<Task> findAndLockPendingTasks(String tableName, int limit);
    
    /**
     * 批量锁定任务
     * 将任务状态从 PENDING 更新为 EXECUTING
     * 
     * @param taskIds 任务ID列表
     * @param executorId 执行器ID
     * @param tableName 表名
     * @return 更新的行数
     */
    int batchLock(List<String> taskIds, String executorId, String tableName);
    
    /**
     * 更新任务
     * 
     * @param task 任务实体
     * @param tableName 表名
     * @return 更新的行数
     */
    int update(Task task, String tableName);
    
    /**
     * 更新任务状态
     * 
     * @param taskId 任务ID
     * @param status 新状态
     * @param tableName 表名
     * @return 更新的行数
     */
    int updateStatus(String taskId, int status, String tableName);
    
    /**
     * 更新任务为重试状态
     * 
     * @param task 任务实体
     * @param tableName 表名
     * @return 更新的行数
     */
    int updateForRetry(Task task, String tableName);
    
    /**
     * 查询超时任务
     * 
     * @param tableName 表名
     * @param status 任务状态
     * @param timeoutThreshold 超时阈值（毫秒时间戳）
     * @return 超时任务列表
     */
    List<Task> findTimeoutTasks(String tableName, int status, long timeoutThreshold);
    
    /**
     * 根据 UserId 分页查询任务
     * 
     * @param userId 用户ID
     * @param tableName 表名
     * @param offset 偏移量
     * @param limit 查询数量
     * @return 任务列表
     */
    List<Task> findByUserId(String userId, String tableName, int offset, int limit);
    
    /**
     * 统计表中存活任务数量
     * 存活任务：status 为 PENDING 或 EXECUTING
     * 
     * @param tableName 表名
     * @return 存活任务数量
     */
    long countAliveTasks(String tableName);
    
    /**
     * 统计表中总行数
     * 
     * @param tableName 表名
     * @return 总行数
     */
    long countTotalRows(String tableName);
}
