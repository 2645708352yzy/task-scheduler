package com.scheduler.server.service;

import com.scheduler.common.dto.TaskAcquireRequest;
import com.scheduler.common.vo.ApiResponse;
import com.scheduler.common.vo.TaskVO;
import com.scheduler.core.domain.Task;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.context.request.async.DeferredResult;

import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
@Component
public class TaskAcquireLongPollingManager {

    private final TaskAcquireService taskAcquireService;
    private final TaskVoAssembler taskVoAssembler;

    private final ConcurrentHashMap<String, Queue<PendingAcquire>> pendingByTaskType = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Object> taskTypeLocks = new ConcurrentHashMap<>();

    @Value("${scheduler.long-poll.wakeup-limit:10}")
    private int wakeupLimit;

    public TaskAcquireLongPollingManager(TaskAcquireService taskAcquireService, TaskVoAssembler taskVoAssembler) {
        this.taskAcquireService = taskAcquireService;
        this.taskVoAssembler = taskVoAssembler;
    }

    public DeferredResult<ApiResponse<List<TaskVO>>> acquire(TaskAcquireRequest request) {
        long waitTimeMs = normalizeWaitTimeMs(request.getWaitTimeMs());

        List<Task> tasks = taskAcquireService.acquireTasks(
            request.getTaskType(),
            request.getExecutorId(),
            request.getBatchSize()
        );

        if (!tasks.isEmpty() || waitTimeMs <= 0) {
            DeferredResult<ApiResponse<List<TaskVO>>> deferred = new DeferredResult<>(0L);
            deferred.setResult(ApiResponse.success(taskVoAssembler.toVOList(tasks)));
            return deferred;
        }

        DeferredResult<ApiResponse<List<TaskVO>>> deferred = new DeferredResult<>(waitTimeMs);
        PendingAcquire pending = new PendingAcquire(
            request.getTaskType(),
            request.getExecutorId(),
            request.getBatchSize(),
            deferred
        );

        Queue<PendingAcquire> queue = pendingByTaskType.computeIfAbsent(request.getTaskType(), k -> new ConcurrentLinkedQueue<>());
        queue.add(pending);

        deferred.onTimeout(() -> {
            removePending(request.getTaskType(), pending);
            deferred.setResult(ApiResponse.success(List.of()));
        });

        deferred.onCompletion(() -> removePending(request.getTaskType(), pending));

        return deferred;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTaskCreated(TaskCreatedEvent event) {
        if (event == null || event.taskType() == null || event.taskType().isBlank()) {
            return;
        }
        wakeup(event.taskType());
    }

    private void wakeup(String taskType) {
        Queue<PendingAcquire> queue = pendingByTaskType.get(taskType);
        if (queue == null || queue.isEmpty()) {
            return;
        }

        Object lock = taskTypeLocks.computeIfAbsent(taskType, k -> new Object());
        synchronized (lock) {
            Queue<PendingAcquire> recheckQueue = pendingByTaskType.get(taskType);
            if (recheckQueue == null || recheckQueue.isEmpty()) {
                return;
            }

            int limit = wakeupLimit <= 0 ? 10 : wakeupLimit;
            AtomicInteger processed = new AtomicInteger(0);

            while (processed.get() < limit) {
                PendingAcquire pending = recheckQueue.poll();
                if (pending == null) {
                    break;
                }

                if (pending.deferred.isSetOrExpired()) {
                    processed.incrementAndGet();
                    continue;
                }

                try {
                    List<Task> tasks = taskAcquireService.acquireTasks(
                        pending.taskType,
                        pending.executorId,
                        pending.batchSize
                    );
                    pending.deferred.setResult(ApiResponse.success(taskVoAssembler.toVOList(tasks)));
                } catch (Exception e) {
                    log.error("唤醒长轮询并获取任务失败: taskType={}, executorId={}", pending.taskType, pending.executorId, e);
                    pending.deferred.setErrorResult(ApiResponse.error(500, "获取任务失败: " + e.getMessage()));
                } finally {
                    processed.incrementAndGet();
                }
            }
        }
    }

    private void removePending(String taskType, PendingAcquire pending) {
        Queue<PendingAcquire> queue = pendingByTaskType.get(taskType);
        if (queue == null) {
            return;
        }
        queue.remove(pending);
        if (queue.isEmpty()) {
            pendingByTaskType.remove(taskType, queue);
            taskTypeLocks.remove(taskType);
        }
    }

    private long normalizeWaitTimeMs(Long waitTimeMs) {
        if (waitTimeMs == null) {
            return 0L;
        }
        return Math.max(0L, waitTimeMs);
    }

    private record PendingAcquire(String taskType, String executorId, int batchSize,
                                  DeferredResult<ApiResponse<List<TaskVO>>> deferred) {
            private PendingAcquire(
                    String taskType,
                    String executorId,
                    Integer batchSize,
                    DeferredResult<ApiResponse<List<TaskVO>>> deferred
            ) {
                this(taskType, executorId, batchSize == null ? 10 : batchSize, deferred);
            }

            @Override
            public boolean equals(Object o) {
                if (this == o) return true;
                if (o == null || getClass() != o.getClass()) return false;
                PendingAcquire that = (PendingAcquire) o;
                return deferred == that.deferred;
            }

            @Override
            public int hashCode() {
                return System.identityHashCode(deferred);
            }
        }
}
