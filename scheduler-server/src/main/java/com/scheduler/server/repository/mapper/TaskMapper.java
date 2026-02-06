package com.scheduler.server.repository.mapper;

import com.scheduler.core.domain.Task;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * Task MyBatis Mapper 接口
 */
@Mapper
public interface TaskMapper {
    
    /**
     * 插入任务
     */
    int insert(@Param("task") Task task, @Param("tableName") String tableName);
    
    /**
     * 根据 TaskId 查询任务
     */
    Task findByTaskId(@Param("taskId") String taskId, @Param("tableName") String tableName);
    
    /**
     * 查询 PENDING 状态的任务（按 OrderTime 升序）
     */
    List<Task> findPendingTasks(@Param("tableName") String tableName, @Param("limit") int limit);

    /**
     * 查询并锁定 PENDING 状态的任务（按 OrderTime 升序，使用 SKIP LOCKED）
     */
    List<Task> findAndLockPendingTasks(@Param("tableName") String tableName, @Param("limit") int limit);
    
    /**
     * 批量锁定任务
     */
    int batchLock(@Param("taskIds") List<String> taskIds, 
                  @Param("executorId") String executorId, 
                  @Param("lockedAt") long lockedAt,
                  @Param("updatedAt") long updatedAt,
                  @Param("tableName") String tableName);
    
    /**
     * 更新任务
     */
    int update(@Param("task") Task task, @Param("tableName") String tableName);
    
    /**
     * 更新任务状态
     */
    int updateStatus(@Param("taskId") String taskId, 
                    @Param("status") int status,
                    @Param("updatedAt") long updatedAt,
                    @Param("tableName") String tableName);
    
    /**
     * 查询超时任务
     */
    List<Task> findTimeoutTasks(@Param("tableName") String tableName,
                               @Param("status") int status,
                               @Param("timeoutThreshold") long timeoutThreshold);
    
    /**
     * 根据 UserId 分页查询任务
     */
    List<Task> findByUserId(@Param("userId") String userId,
                           @Param("tableName") String tableName,
                           @Param("offset") int offset,
                           @Param("limit") int limit);
    
    /**
     * 统计存活任务数量
     */
    long countAliveTasks(@Param("tableName") String tableName);
    
    /**
     * 统计总行数
     */
    long countTotalRows(@Param("tableName") String tableName);
}
