package com.scheduler.common.constant;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Priority 测试
 */
class PriorityTest {
    
    @Test
    void testConstants() {
        assertEquals(25, Priority.LOW);
        assertEquals(50, Priority.NORMAL);
        assertEquals(75, Priority.HIGH);
        assertEquals(200, Priority.URGENT);
    }
    
    @Test
    void testIsValid() {
        assertTrue(Priority.isValid(0));
        assertTrue(Priority.isValid(50));
        assertTrue(Priority.isValid(1000));
        
        assertFalse(Priority.isValid(1001));
        assertFalse(Priority.isValid(-1));
    }
    
    @Test
    void testGetDescription() {
        assertEquals("低", Priority.getDescription(Priority.LOW));
        assertEquals("普通", Priority.getDescription(Priority.NORMAL));
        assertEquals("高", Priority.getDescription(Priority.HIGH));
        assertEquals("紧急", Priority.getDescription(Priority.URGENT));
        assertEquals("普通", Priority.getDescription(50));
    }
}
