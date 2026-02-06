package com.scheduler.common.util;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * TaskIdGenerator 测试
 */
class TaskIdGeneratorTest {
    
    @Test
    void testGenerate() {
        // Test new format
        String taskId = TaskIdGenerator.generate("TestTask", 1);
        assertNotNull(taskId);
        assertFalse(taskId.isEmpty());
        assertTrue(TaskIdGenerator.isValid(taskId));
        
        // 验证格式：{snowflakeId}_{taskType}_{pos}
        assertTrue(taskId.contains("_"));
        assertTrue(taskId.endsWith("_TestTask_1"));
    }
    
    @Test
    void testUniqueness() {
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            String id = TaskIdGenerator.generate("TestTask", 1);
            assertTrue(ids.add(id), "Duplicate ID found: " + id);
        }
    }
    
    @Test
    void testIsValid() {
        // Valid format
        assertTrue(TaskIdGenerator.isValid("123456789_TestTask_1"));
        assertTrue(TaskIdGenerator.isValid("123_Print_0"));
        
        // Invalid format
        assertFalse(TaskIdGenerator.isValid("123456789_TestTask")); // Old format
        assertFalse(TaskIdGenerator.isValid("123_Print")); // Old format
        
        assertFalse(TaskIdGenerator.isValid(null));
        assertFalse(TaskIdGenerator.isValid(""));
        assertFalse(TaskIdGenerator.isValid("abc"));
        assertFalse(TaskIdGenerator.isValid("123456789")); // 缺少TaskType
        assertFalse(TaskIdGenerator.isValid("123_")); // TaskType为空
        assertFalse(TaskIdGenerator.isValid("_TestTask")); // 缺少雪花ID
        assertFalse(TaskIdGenerator.isValid("123_TestTask_")); // 缺少pos
        assertFalse(TaskIdGenerator.isValid("123_TestTask_abc")); // pos非数字
    }
    
    @Test
    void testExtractTimestamp() {
        String taskId = TaskIdGenerator.generate("TestTask", 1);
        long timestamp = TaskIdGenerator.extractTimestamp(taskId);
        assertTrue(timestamp > 0);
        
        // 时间戳应该接近当前时间
        long now = System.currentTimeMillis();
        assertTrue(Math.abs(now - timestamp) < 1000, "Timestamp difference too large");
    }
    
    @Test
    void testExtractTaskType() {
        // New format
        String taskId = TaskIdGenerator.generate("Print", 1);
        String taskType = TaskIdGenerator.extractTaskType(taskId);
        assertEquals("Print", taskType);
        
        taskId = TaskIdGenerator.generate("Face", 2);
        taskType = TaskIdGenerator.extractTaskType(taskId);
        assertEquals("Face", taskType);
    }
    
    @Test
    void testExtractPos() {
        String taskId = TaskIdGenerator.generate("Print", 5);
        assertEquals(5, TaskIdGenerator.extractPos(taskId));
        
        taskId = TaskIdGenerator.generate("Face", 10);
        assertEquals(10, TaskIdGenerator.extractPos(taskId));
    }
    
    @Test
    void testExtractSnowflakeId() {
        // New format
        String taskId = TaskIdGenerator.generate("TestTask", 1);
        long snowflakeId = TaskIdGenerator.extractSnowflakeId(taskId);
        assertTrue(snowflakeId > 0);
        
        // 验证可以重新构造taskId
        String taskType = TaskIdGenerator.extractTaskType(taskId);
        int pos = TaskIdGenerator.extractPos(taskId);
        String reconstructed = snowflakeId + "_" + taskType + "_" + pos;
        assertEquals(taskId, reconstructed);
    }
}
