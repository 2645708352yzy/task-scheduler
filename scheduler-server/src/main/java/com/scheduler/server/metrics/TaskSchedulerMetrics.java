package com.scheduler.server.metrics;

import com.scheduler.common.constant.TaskStatus;
import com.scheduler.core.domain.ScheduleConfig;
import com.scheduler.core.repository.ScheduleConfigRepository;
import com.scheduler.core.repository.TaskRepository;
import com.scheduler.server.service.TableRouter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * TaskScheduler 监控指标收集器
 * 
 * 收集的指标：
 * 1. task.pending.count - 待处理任务数
 * 2. task.executing.count - 执行中任务数
 * 3. task.failed.rate - 任务失败率
 * 4. task.acquire.latency - 任务获取延迟
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TaskSchedulerMetrics {
    
    private final MeterRegistry meterRegistry;
    private final ScheduleConfigRepository scheduleConfigRepository;
    private final TaskRepository taskRepository;
    private final TableRouter tableRouter;
    
    /**
     * 每个任务类型的 PENDING 任务数
     */
    private final Map<String, AtomicLong> pendingCountMap = new ConcurrentHashMap<>();
    
    /**
     * 每个任务类型的 EXECUTING 任务数
     */
    private final Map<String, AtomicLong> executingCountMap = new ConcurrentHashMap<>();
    
    /**
     * 每个任务类型的失败任务数
     */
    private final Map<String, AtomicLong> failedCountMap = new ConcurrentHashMap<>();
    
    /**
     * 每个任务类型的总任务数
     */
    private final Map<String, AtomicLong> totalCountMap = new ConcurrentHashMap<>();
    
    /**
     * 任务获取延迟（毫秒）
     */
    private final Map<String, AtomicLong> acquireLatencyMap = new ConcurrentHashMap<>();
    
    /**
     * 定时收集指标（每30秒执行一次）
     */
    @Scheduled(fixedDelay = 30000, initialDelay = 10000)
    public void collectMetrics() {
        try {
            log.debug("开始收集监控指标");
            
            // 查询所有启用的任务类型
            List<ScheduleConfig> configs = scheduleConfigRepository.findAllEnabled();
            
            for (ScheduleConfig config : configs) {
                try {
                    collectTaskTypeMetrics(config.getTaskType());
                } catch (Exception e) {
                    log.warn("收集任务类型指标失败: taskType={}", config.getTaskType(), e);
                }
            }
            
            log.debug("监控指标收集完成");
            
        } catch (Exception e) {
            log.error("收集监控指标失败", e);
        }
    }
    
    /**
     * 收集指定任务类型的指标
     */
    private void collectTaskTypeMetrics(String taskType) {
        try {
            // 获取当前消费表
            String tableName = tableRouter.getReadTable(taskType);
            
            // 统计 PENDING 任务数
            long pendingCount = countTasksByStatus(tableName, TaskStatus.PENDING.getCode());
            updateGauge(taskType, "pending", pendingCount);
            
            // 统计 EXECUTING 任务数
            long executingCount = countTasksByStatus(tableName, TaskStatus.EXECUTING.getCode());
            updateGauge(taskType, "executing", executingCount);
            
            // 统计失败率（需要从历史数据计算，这里简化处理）
            long failedCount = countTasksByStatus(tableName, TaskStatus.FAILED.getCode());
            long totalCount = pendingCount + executingCount + failedCount;
            
            updateFailedRate(taskType, failedCount, totalCount);
            
        } catch (Exception e) {
            log.warn("收集任务类型指标失败: taskType={}", taskType, e);
        }
    }
    
    /**
     * 统计指定状态的任务数量
     */
    private long countTasksByStatus(String tableName, int status) {
        try {
            if (status == TaskStatus.PENDING.getCode()) {
                // PENDING 任务使用 findPendingTasks 查询
                List<?> tasks = taskRepository.findPendingTasks(tableName, 1000);
                return tasks.size();
            } else {
                // 其他状态简化处理，返回 0
                // 实际生产环境需要实现专门的统计查询
                return 0;
            }
        } catch (Exception e) {
            log.warn("统计任务数量失败: table={}, status={}", tableName, status, e);
            return 0;
        }
    }
    
    /**
     * 更新 Gauge 指标
     */
    private void updateGauge(String taskType, String metricType, long value) {
        String metricName = "task." + metricType + ".count";
        
        // 获取或创建 AtomicLong
        Map<String, AtomicLong> map = getMetricMap(metricType);
        AtomicLong counter = map.computeIfAbsent(taskType, k -> {
            AtomicLong atomicLong = new AtomicLong(0);
            
            // 注册 Gauge
            Gauge.builder(metricName, atomicLong, AtomicLong::get)
                .tags(Tags.of("task_type", taskType))
                .description("Number of " + metricType + " tasks for " + taskType)
                .register(meterRegistry);
            
            return atomicLong;
        });
        
        // 更新值
        counter.set(value);
    }
    
    /**
     * 更新失败率指标
     */
    private void updateFailedRate(String taskType, long failedCount, long totalCount) {
        failedCountMap.computeIfAbsent(taskType, k -> new AtomicLong(0)).set(failedCount);
        totalCountMap.computeIfAbsent(taskType, k -> new AtomicLong(0)).set(totalCount);
        
        // 注册失败率 Gauge
        Gauge.builder("task.failed.rate", () -> {
            long failed = failedCountMap.getOrDefault(taskType, new AtomicLong(0)).get();
            long total = totalCountMap.getOrDefault(taskType, new AtomicLong(0)).get();
            
            if (total == 0) {
                return 0.0;
            }
            
            return (double) failed / total;
        })
        .tags(Tags.of("task_type", taskType))
        .description("Failed task rate for " + taskType)
        .register(meterRegistry);
    }
    
    /**
     * 获取指标 Map
     */
    private Map<String, AtomicLong> getMetricMap(String metricType) {
        return switch (metricType) {
            case "pending" -> pendingCountMap;
            case "executing" -> executingCountMap;
            default -> new ConcurrentHashMap<>();
        };
    }
    
    /**
     * 记录任务获取延迟
     * 
     * @param taskType 任务类型
     * @param latencyMs 延迟（毫秒）
     */
    public void recordAcquireLatency(String taskType, long latencyMs) {
        acquireLatencyMap.computeIfAbsent(taskType, k -> {
            AtomicLong atomicLong = new AtomicLong(0);
            
            // 注册 Gauge
            Gauge.builder("task.acquire.latency", atomicLong, AtomicLong::get)
                .tags(Tags.of("task_type", taskType))
                .description("Task acquire latency in milliseconds for " + taskType)
                .baseUnit("milliseconds")
                .register(meterRegistry);
            
            return atomicLong;
        }).set(latencyMs);
        
        // 如果延迟超过 1 秒，记录性能日志
        if (latencyMs > 1000) {
            log.warn("任务获取延迟过高: taskType={}, latency={}ms", taskType, latencyMs);
        }
    }
    
    /**
     * 记录任务失败
     * 
     * @param taskType 任务类型
     */
    public void recordTaskFailure(String taskType) {
        failedCountMap.computeIfAbsent(taskType, k -> new AtomicLong(0))
            .incrementAndGet();
        
        totalCountMap.computeIfAbsent(taskType, k -> new AtomicLong(0))
            .incrementAndGet();
        
        // 检查失败率
        checkFailureRate(taskType);
    }
    
    /**
     * 记录任务成功
     * 
     * @param taskType 任务类型
     */
    public void recordTaskSuccess(String taskType) {
        totalCountMap.computeIfAbsent(taskType, k -> new AtomicLong(0))
            .incrementAndGet();
    }
    
    /**
     * 检查失败率，如果超过阈值则记录告警日志
     */
    private void checkFailureRate(String taskType) {
        long failed = failedCountMap.getOrDefault(taskType, new AtomicLong(0)).get();
        long total = totalCountMap.getOrDefault(taskType, new AtomicLong(0)).get();
        
        if (total > 100) { // 至少有100个样本才计算失败率
            double failureRate = (double) failed / total;
            
            // 如果失败率超过 5%，记录告警日志
            if (failureRate > 0.05) {
                log.warn("任务失败率过高: taskType={}, failureRate={}, failed={}, total={}",
                    taskType, failureRate * 100, failed, total);
            }
        }
    }
}
