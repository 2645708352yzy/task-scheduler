package com.scheduler.common.constant;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * TaskStatus 测试
 */
class TaskStatusTest {
    
    @Test
    void testFromCode() {
        assertEquals(TaskStatus.PENDING, TaskStatus.fromCode(1));
        assertEquals(TaskStatus.EXECUTING, TaskStatus.fromCode(2));
        assertEquals(TaskStatus.SUCCESS, TaskStatus.fromCode(4));
        assertEquals(TaskStatus.FAILED, TaskStatus.fromCode(8));
        
        assertThrows(IllegalArgumentException.class, () -> TaskStatus.fromCode(999));
    }
    
    @Test
    void testIsTerminal() {
        assertFalse(TaskStatus.PENDING.isTerminal());
        assertFalse(TaskStatus.EXECUTING.isTerminal());
        assertTrue(TaskStatus.SUCCESS.isTerminal());
        assertTrue(TaskStatus.FAILED.isTerminal());
    }
    
    @Test
    void testCanTransitionTo() {
        // PENDING -> EXECUTING
        assertTrue(TaskStatus.PENDING.canTransitionTo(TaskStatus.EXECUTING));
        assertFalse(TaskStatus.PENDING.canTransitionTo(TaskStatus.SUCCESS));
        assertFalse(TaskStatus.PENDING.canTransitionTo(TaskStatus.FAILED));
        
        // EXECUTING -> SUCCESS/FAILED
        assertTrue(TaskStatus.EXECUTING.canTransitionTo(TaskStatus.SUCCESS));
        assertTrue(TaskStatus.EXECUTING.canTransitionTo(TaskStatus.FAILED));
        assertFalse(TaskStatus.EXECUTING.canTransitionTo(TaskStatus.PENDING));
        
        // FAILED -> PENDING (重试)
        assertTrue(TaskStatus.FAILED.canTransitionTo(TaskStatus.PENDING));
        
        // SUCCESS 终态不能转换
        assertFalse(TaskStatus.SUCCESS.canTransitionTo(TaskStatus.PENDING));
        assertFalse(TaskStatus.SUCCESS.canTransitionTo(TaskStatus.EXECUTING));
    }
}
