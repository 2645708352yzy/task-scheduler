package com.scheduler.core.domain;

import com.scheduler.common.constant.TaskStatus;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

/**
 * Task 领域模型测试
 */
class TaskTest {
    
    @Test
    void testCreate() {
        Task task = Task.create(
            "task-001",
            "user-001",
            "FileProcessor",
            "readFile",
            "{}",
            50,
            3,
            10000L
        );
        
        assertThat(task).isNotNull();
        assertThat(task.getTaskId()).isEqualTo("task-001");
        assertThat(task.getUserId()).isEqualTo("user-001");
        assertThat(task.getTaskType()).isEqualTo("FileProcessor");
        assertThat(task.getCurrentStage()).isEqualTo("readFile");
        assertThat(task.getStatus()).isEqualTo(TaskStatus.PENDING.getCode());
        assertThat(task.getPriority()).isEqualTo(50);
        assertThat(task.getMaxRetries()).isEqualTo(3);
        assertThat(task.getCurrentRetry()).isEqualTo(0);
        
        // OrderTime = currentTime - priority
        long expectedOrderTime = task.getCreatedAt() - 50;
        assertThat(task.getOrderTime()).isEqualTo(expectedOrderTime);
    }
    
    @Test
    void testLock() {
        Task task = Task.create("task-001", "user-001", "FileProcessor", 
            "readFile", "{}", 50, 3, 10000L);
        
        task.lock("worker-001");
        
        assertThat(task.getStatus()).isEqualTo(TaskStatus.EXECUTING.getCode());
        assertThat(task.getExecutorId()).isEqualTo("worker-001");
        assertThat(task.getLockedAt()).isNotNull();
    }
    
    @Test
    void testLockWithInvalidState() {
        Task task = Task.create("task-001", "user-001", "FileProcessor", 
            "readFile", "{}", 50, 3, 10000L);
        
        task.lock("worker-001");
        
        // 已经是 EXECUTING 状态，不能再次锁定
        assertThatThrownBy(() -> task.lock("worker-002"))
            .isInstanceOf(IllegalStateException.class);
    }
    
    @Test
    void testTransitionTo() {
        Task task = Task.create("task-001", "user-001", "FileProcessor", 
            "readFile", "{}", 50, 3, 10000L);
        
        task.lock("worker-001");
        task.transitionTo("processContent", "{\"data\":\"test\"}");
        
        assertThat(task.getCurrentStage()).isEqualTo("processContent");
        assertThat(task.getContext()).isEqualTo("{\"data\":\"test\"}");
        assertThat(task.getStatus()).isEqualTo(TaskStatus.PENDING.getCode());
        assertThat(task.getExecutorId()).isNull();
        assertThat(task.getLockedAt()).isNull();
    }
    
    @Test
    void testComplete() {
        Task task = Task.create("task-001", "user-001", "FileProcessor", 
            "readFile", "{}", 50, 3, 10000L);
        
        task.lock("worker-001");
        task.complete();
        
        assertThat(task.getStatus()).isEqualTo(TaskStatus.SUCCESS.getCode());
        assertThat(task.isTerminal()).isTrue();
    }
    
    @Test
    void testFailWithRetry() {
        Task task = Task.create("task-001", "user-001", "FileProcessor", 
            "readFile", "{}", 50, 3, 10000L);
        
        task.lock("worker-001");
        task.fail("执行失败");
        
        assertThat(task.getStatus()).isEqualTo(TaskStatus.PENDING.getCode());
        assertThat(task.getCurrentRetry()).isEqualTo(1);
        assertThat(task.getErrorMsg()).isEqualTo("执行失败");
        assertThat(task.canRetry()).isTrue();
        assertThat(task.getExecutorId()).isNull();
        assertThat(task.getLockedAt()).isNull();
    }
    
    @Test
    void testFailWithoutRetry() {
        Task task = Task.create("task-001", "user-001", "FileProcessor", 
            "readFile", "{}", 50, 3, 10000L);
        
        // 模拟已经重试了 3 次
        task.setCurrentRetry(3);
        task.lock("worker-001");
        task.fail("最终失败");
        
        assertThat(task.getStatus()).isEqualTo(TaskStatus.FAILED.getCode());
        assertThat(task.getCurrentRetry()).isEqualTo(4);
        assertThat(task.canRetry()).isFalse();
        assertThat(task.isTerminal()).isTrue();
    }
    
    @Test
    void testCanRetry() {
        Task task = Task.create("task-001", "user-001", "FileProcessor", 
            "readFile", "{}", 50, 3, 10000L);
        
        assertThat(task.canRetry()).isTrue();
        
        task.setCurrentRetry(1);
        assertThat(task.canRetry()).isTrue();
        
        task.setCurrentRetry(2);
        assertThat(task.canRetry()).isTrue();
        
        task.setCurrentRetry(3);
        assertThat(task.canRetry()).isFalse();
        
        task.setCurrentRetry(4);
        assertThat(task.canRetry()).isFalse();
    }
}
