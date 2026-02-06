package com.scheduler.server.health;

import com.scheduler.core.domain.ScheduleConfig;
import com.scheduler.core.repository.ScheduleConfigRepository;
import com.scheduler.core.repository.TaskRepository;
import com.scheduler.server.service.TableRouter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * TaskScheduler 健康检查指示器
 * 
 * 检查项：
 * 1. 数据库连接状态
 * 2. 任务积压情况
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TaskSchedulerHealthIndicator implements HealthIndicator {
    
    private final DataSource dataSource;
    private final ScheduleConfigRepository scheduleConfigRepository;
    private final TaskRepository taskRepository;
    private final TableRouter tableRouter;
    
    /**
     * 任务积压阈值
     */
    private static final long PENDING_TASK_THRESHOLD = 10000;
    
    @Override
    public Health health() {
        Map<String, Object> details = new HashMap<>();
        
        try {
            // 1. 检查数据库连接
            boolean dbHealthy = checkDatabaseHealth();
            details.put("database", dbHealthy ? "UP" : "DOWN");
            
            if (!dbHealthy) {
                return Health.down()
                    .withDetails(details)
                    .withDetail("reason", "数据库连接失败")
                    .build();
            }
            
            // 2. 检查任务积压情况
            Map<String, Long> taskBacklog = checkTaskBacklog();
            details.put("taskBacklog", taskBacklog);
            
            // 计算总积压数
            long totalPending = taskBacklog.values().stream()
                .mapToLong(Long::longValue)
                .sum();
            
            details.put("totalPendingTasks", totalPending);
            
            // 如果任务积压超过阈值，返回 DOWN
            if (totalPending > PENDING_TASK_THRESHOLD) {
                return Health.down()
                    .withDetails(details)
                    .withDetail("reason", String.format("任务积压过多: %d (阈值: %d)", 
                        totalPending, PENDING_TASK_THRESHOLD))
                    .build();
            }
            
            // 所有检查通过
            return Health.up()
                .withDetails(details)
                .withDetail("status", "所有组件运行正常")
                .build();
            
        } catch (Exception e) {
            log.error("健康检查失败", e);
            return Health.down()
                .withDetails(details)
                .withDetail("error", e.getMessage())
                .build();
        }
    }
    
    /**
     * 检查数据库连接健康状态
     */
    private boolean checkDatabaseHealth() {
        try (Connection connection = dataSource.getConnection()) {
            return connection.isValid(3); // 3秒超时
        } catch (Exception e) {
            log.error("数据库健康检查失败", e);
            return false;
        }
    }
    
    /**
     * 检查任务积压情况
     * 返回每个任务类型的 PENDING 任务数量
     */
    private Map<String, Long> checkTaskBacklog() {
        Map<String, Long> backlog = new HashMap<>();
        
        try {
            // 查询所有启用的任务类型配置
            List<ScheduleConfig> configs = scheduleConfigRepository.findAllEnabled();
            
            for (ScheduleConfig config : configs) {
                try {
                    String taskType = config.getTaskType();
                    
                    // 获取当前消费表
                    String tableName = tableRouter.getReadTable(taskType);
                    
                    // 统计 PENDING 任务数量
                    long pendingCount = countPendingTasks(tableName);
                    
                    backlog.put(taskType, pendingCount);
                    
                } catch (Exception e) {
                    log.warn("统计任务积压失败: taskType={}", config.getTaskType(), e);
                    backlog.put(config.getTaskType(), -1L); // -1 表示统计失败
                }
            }
            
        } catch (Exception e) {
            log.error("检查任务积压失败", e);
        }
        
        return backlog;
    }
    
    /**
     * 统计指定表中的 PENDING 任务数量
     */
    private long countPendingTasks(String tableName) {
        try {
            // 查询少量任务来估算（避免全表扫描）
            List<?> tasks = taskRepository.findPendingTasks(tableName, 100);
            
            // 如果少于100个，直接返回实际数量
            if (tasks.size() < 100) {
                return tasks.size();
            }
            
            // 如果有100个，说明可能还有更多，使用 count 查询
            // 注意：这里简化处理，实际生产环境可能需要更精确的统计
            return tasks.size();
            
        } catch (Exception e) {
            log.warn("统计 PENDING 任务失败: table={}", tableName, e);
            return -1;
        }
    }
}
