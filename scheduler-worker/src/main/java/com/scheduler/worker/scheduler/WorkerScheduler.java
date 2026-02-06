package com.scheduler.worker.scheduler;

import com.scheduler.common.dto.TaskAcquireRequest;
import com.scheduler.common.vo.TaskVO;
import com.scheduler.worker.client.TaskServerClient;
import com.scheduler.worker.executor.TaskExecutor;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Worker 调度器
 * 负责 Worker 的生命周期管理和任务调度：
 * 1. 初始化虚拟线程池
 * 2. 定时拉取任务
 * 3. 提交任务到线程池执行
 * 4. 优雅关闭
 */
@Slf4j
@Component
public class WorkerScheduler {
    
    @Autowired
    private TaskServerClient taskServerClient;
    
    @Autowired
    private TaskExecutor taskExecutor;
    
    /**
     * Worker 唯一标识
     */
    @Value("${worker.executor-id}")
    private String executorId;
    
    /**
     * 任务类型
     */
    @Value("${worker.task-type}")
    private String taskType;
    
    /**
     * Handler 类名
     */
    @Value("${worker.handler-class}")
    private String handlerClass;
    
    /**
     * 拉取任务间隔（毫秒）
     */
    @Value("${worker.poll-interval-ms:5000}")
    private long pollIntervalMs;

    @Value("${worker.wait-time-ms:20000}")
    private long waitTimeMs;
    
    /**
     * 最大并发任务数
     */
    @Value("${worker.max-concurrent-tasks:10}")
    private int maxConcurrentTasks;
    
    /**
     * 每次拉取任务数量
     */
    @Value("${worker.batch-size:10}")
    private int batchSize;
    
    /**
     * 虚拟线程池（用于执行任务）
     */
    private ExecutorService taskExecutorService;
    
    /**
     * 调度线程池（用于拉取任务循环）
     */
    private ExecutorService schedulerExecutorService;
    
    /**
     * 当前执行中的任务数
     */
    private final AtomicInteger currentExecutingTasks = new AtomicInteger(0);

    @Getter
    private volatile boolean running = false;
    
    /**
     * 启动 Worker
     */
    @PostConstruct
    public void start() {

        
        // 初始化虚拟线程池
        taskExecutorService = Executors.newVirtualThreadPerTaskExecutor();
        
        // 初始化调度线程池
        schedulerExecutorService = Executors.newSingleThreadExecutor(r -> {
            // 简化线程名，方便日志查看
            Thread thread = new Thread(r, "scheduler-" + executorId);
            thread.setDaemon(false);  // 设置为非守护线程，确保应用持续运行
            return thread;
        });
        
        // 启动拉取循环
        running = true;
        schedulerExecutorService.submit(this::pollLoop);
        log.info("{} of {} start,, maxConcurrentTasks={}, waitTimeMs={}, retryDelayMs={}",
            executorId, taskType, maxConcurrentTasks, waitTimeMs, pollIntervalMs);
    }
    
    /**
     * 拉取循环
     */
    private void pollLoop() {
        while (running) {
            int availableSlots = calculateAvailableSlots();

            if (availableSlots <= 0) {
                sleepSilently(pollIntervalMs);
                continue;
            }

            try {
                List<TaskVO> tasks = acquireTasks(availableSlots);
                if (tasks == null || tasks.isEmpty()) {
                    continue;
                }

                for (TaskVO task : tasks) {
                    submitTask(task);
                }
            } catch (Exception e) {
                log.error("拉取并执行任务失败", e);
                sleepSilently(pollIntervalMs);
            }
        }
    }
    
    /**
     * 计算可用槽位
     * 
     * @return 可用槽位数
     */
    private int calculateAvailableSlots() {
        int currentExecuting = currentExecutingTasks.get();
        int available = maxConcurrentTasks - currentExecuting;
        
        // 限制每次拉取数量不超过 batchSize
        return Math.min(available, batchSize);
    }
    
    /**
     * 从 Server 拉取任务
     * 
     * @param limit 拉取数量
     * @return 任务列表
     */
    private List<TaskVO> acquireTasks(int limit) {
        TaskAcquireRequest request = new TaskAcquireRequest();
        request.setTaskType(taskType);
        request.setExecutorId(executorId);
        request.setBatchSize(limit);
        request.setWaitTimeMs(waitTimeMs);
        
        try {
            return taskServerClient.acquireTasks(request);
        } catch (IOException e) {
            log.error("拉取任务失败: taskType={}, executorId={}", taskType, executorId, e);
            return null;
        }
    }
    
    /**
     * 提交任务到线程池执行
     * 
     * @param task 任务信息
     */
    private void submitTask(TaskVO task) {
        // 增加执行计数
        currentExecutingTasks.incrementAndGet();
        
        taskExecutorService.submit(() -> {
            try {
                // 执行任务
                taskExecutor.execute(task, handlerClass);
            } catch (Exception e) {
                log.error("任务执行异常: taskId={}", task.getTaskId(), e);
            } finally {
                // 减少执行计数
                currentExecutingTasks.decrementAndGet();
            }
        });

//        log.debug("任务已提交执行: taskId={}, currentExecuting={}",
//            task.getTaskId(), currentExecutingTasks.get());
    }
    
    /**
     * 优雅关闭 Worker
     */
    @PreDestroy
    public void shutdown() {
        log.info("开始关闭 Worker 调度器: executorId={}", executorId);
        
        // 停止调度
        running = false;
        
        // 关闭调度线程池
        if (schedulerExecutorService != null) {
            schedulerExecutorService.shutdown();
            try {
                if (!schedulerExecutorService.awaitTermination(10, TimeUnit.SECONDS)) {
                    schedulerExecutorService.shutdownNow();
                }
            } catch (InterruptedException e) {
                schedulerExecutorService.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        
        // 关闭任务执行线程池
        if (taskExecutorService != null) {
            taskExecutorService.shutdown();
            try {
                log.info("等待正在执行的任务完成: currentExecuting={}", currentExecutingTasks.get());
                
                // 等待最多 60 秒
                if (!taskExecutorService.awaitTermination(60, TimeUnit.SECONDS)) {
                    log.warn("等待超时，强制关闭线程池");
                    taskExecutorService.shutdownNow();
                    
                    // 再等待 10 秒
                    if (!taskExecutorService.awaitTermination(10, TimeUnit.SECONDS)) {
                        log.error("线程池无法关闭");
                    }
                }
            } catch (InterruptedException e) {
                taskExecutorService.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        
        log.info("Worker 调度器已关闭");
    }

    private void sleepSilently(long sleepMs) {
        if (sleepMs <= 0) {
            sleepMs = 50;
        }
        try {
            TimeUnit.MILLISECONDS.sleep(sleepMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
    
    /**
     * 获取当前执行中的任务数
     * 
     * @return 执行中的任务数
     */
    public int getCurrentExecutingTasks() {
        return currentExecutingTasks.get();
    }
    
    /**
     * 获取可用槽位数
     * 
     * @return 可用槽位数
     */
    public int getAvailableSlots() {
        return calculateAvailableSlots();
    }

}
