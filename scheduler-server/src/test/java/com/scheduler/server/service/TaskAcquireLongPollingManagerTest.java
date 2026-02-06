package com.scheduler.server.service;

import com.scheduler.common.dto.TaskAcquireRequest;
import com.scheduler.common.vo.ApiResponse;
import com.scheduler.common.vo.TaskVO;
import com.scheduler.core.domain.Task;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.context.request.async.DeferredResult;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Queue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskAcquireLongPollingManagerTest {

    @Mock
    private TaskAcquireService taskAcquireService;

    @Test
    void acquire_shouldReturnImmediately_whenHasTasks() {
        TaskVoAssembler taskVoAssembler = new TaskVoAssembler();
        TaskAcquireLongPollingManager manager = new TaskAcquireLongPollingManager(taskAcquireService, taskVoAssembler);
        ReflectionTestUtils.setField(manager, "wakeupLimit", 10);

        Task task = Task.create("t1", "u1", "FileProcessor", "", "{}", 50, 0, 0L);
        when(taskAcquireService.acquireTasks(anyString(), anyString(), anyInt()))
            .thenReturn(List.of(task));

        TaskAcquireRequest request = newRequest("FileProcessor", "worker-1", 10, 20_000L);
        DeferredResult<ApiResponse<List<TaskVO>>> deferred = manager.acquire(request);

        @SuppressWarnings("unchecked")
        ApiResponse<List<TaskVO>> result = (ApiResponse<List<TaskVO>>) deferred.getResult();
        assertThat(result).isNotNull();
        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getData()).hasSize(1);
        assertThat(result.getData().get(0).getTaskId()).isEqualTo("t1");
    }

    @Test
    void acquire_shouldReturnImmediately_whenWaitTimeIsZero_andNoTasks() {
        TaskVoAssembler taskVoAssembler = new TaskVoAssembler();
        TaskAcquireLongPollingManager manager = new TaskAcquireLongPollingManager(taskAcquireService, taskVoAssembler);
        ReflectionTestUtils.setField(manager, "wakeupLimit", 10);

        when(taskAcquireService.acquireTasks(anyString(), anyString(), anyInt()))
            .thenReturn(Collections.emptyList());

        TaskAcquireRequest request = newRequest("FileProcessor", "worker-1", 10, 0L);
        DeferredResult<ApiResponse<List<TaskVO>>> deferred = manager.acquire(request);

        @SuppressWarnings("unchecked")
        ApiResponse<List<TaskVO>> result = (ApiResponse<List<TaskVO>>) deferred.getResult();
        assertThat(result).isNotNull();
        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getData()).isEmpty();
    }

    @Test
    void acquire_shouldHoldRequest_thenWakeupAndReturn_whenTaskCreatedEventArrives() {
        TaskVoAssembler taskVoAssembler = new TaskVoAssembler();
        TaskAcquireLongPollingManager manager = new TaskAcquireLongPollingManager(taskAcquireService, taskVoAssembler);
        ReflectionTestUtils.setField(manager, "wakeupLimit", 10);

        Task task = Task.create("t1", "u1", "FileProcessor", "", "{}", 50, 0, 0L);
        when(taskAcquireService.acquireTasks(anyString(), anyString(), anyInt()))
            .thenReturn(Collections.emptyList(), List.of(task));

        TaskAcquireRequest request = newRequest("FileProcessor", "worker-1", 10, 20_000L);
        DeferredResult<ApiResponse<List<TaskVO>>> deferred = manager.acquire(request);
        assertThat(deferred.getResult()).isNull();

        manager.onTaskCreated(new TaskCreatedEvent("FileProcessor"));

        @SuppressWarnings("unchecked")
        ApiResponse<List<TaskVO>> result = (ApiResponse<List<TaskVO>>) deferred.getResult();
        assertThat(result).isNotNull();
        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getData()).hasSize(1);
        assertThat(result.getData().get(0).getTaskId()).isEqualTo("t1");
        verify(taskAcquireService, times(2)).acquireTasks("FileProcessor", "worker-1", 10);
    }

    @Test
    void acquire_shouldRemovePending_whenDeferredCompleted() {
        TaskVoAssembler taskVoAssembler = new TaskVoAssembler();
        TaskAcquireLongPollingManager manager = new TaskAcquireLongPollingManager(taskAcquireService, taskVoAssembler);
        ReflectionTestUtils.setField(manager, "wakeupLimit", 10);

        when(taskAcquireService.acquireTasks(anyString(), anyString(), anyInt()))
            .thenReturn(Collections.emptyList());

        TaskAcquireRequest request = newRequest("FileProcessor", "worker-1", 10, 20_000L);
        DeferredResult<ApiResponse<List<TaskVO>>> deferred = manager.acquire(request);

        @SuppressWarnings("unchecked")
        Map<String, Queue<?>> pendingByTaskType = (Map<String, Queue<?>>) ReflectionTestUtils.getField(manager, "pendingByTaskType");
        assertThat(pendingByTaskType).isNotNull();
        assertThat(pendingByTaskType).containsKey("FileProcessor");
        assertThat(pendingByTaskType.get("FileProcessor")).hasSize(1);

        Object pending = pendingByTaskType.get("FileProcessor").peek();
        assertThat(pending).isNotNull();
        ReflectionTestUtils.invokeMethod(manager, "removePending", "FileProcessor", pending);

        assertThat(pendingByTaskType).doesNotContainKey("FileProcessor");
    }

    @Test
    void onTaskCreated_shouldBeAfterCommitListener() throws Exception {
        Method method = TaskAcquireLongPollingManager.class.getMethod("onTaskCreated", TaskCreatedEvent.class);
        TransactionalEventListener listener = method.getAnnotation(TransactionalEventListener.class);
        assertThat(listener).isNotNull();
        assertThat(listener.phase()).isEqualTo(TransactionPhase.AFTER_COMMIT);
    }

    private static TaskAcquireRequest newRequest(String taskType, String executorId, Integer batchSize, Long waitTimeMs) {
        TaskAcquireRequest request = new TaskAcquireRequest();
        request.setTaskType(taskType);
        request.setExecutorId(executorId);
        request.setBatchSize(batchSize);
        request.setWaitTimeMs(waitTimeMs);
        return request;
    }
}
