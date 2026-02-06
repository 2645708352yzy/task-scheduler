package com.scheduler.common.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * TimeUtil 测试
 */
class TimeUtilTest {
    
    @Test
    void testCurrentTimeMillis() {
        long time = TimeUtil.currentTimeMillis();
        assertTrue(time > 0);
    }
    
    @Test
    void testFormat() {
        long timestamp = 1702540800000L; // 2023-12-14 12:00:00
        String formatted = TimeUtil.format(timestamp);
        assertNotNull(formatted);
        assertTrue(formatted.contains("2023"));
    }
    
    @Test
    void testCalculateExponentialBackoff() {
        assertEquals(1000, TimeUtil.calculateExponentialBackoff(0, 1000));
        assertEquals(2000, TimeUtil.calculateExponentialBackoff(1, 1000));
        assertEquals(4000, TimeUtil.calculateExponentialBackoff(2, 1000));
        assertEquals(8000, TimeUtil.calculateExponentialBackoff(3, 1000));
        
        assertThrows(IllegalArgumentException.class, 
            () -> TimeUtil.calculateExponentialBackoff(-1, 1000));
        assertThrows(IllegalArgumentException.class, 
            () -> TimeUtil.calculateExponentialBackoff(0, 0));
    }
    
    @Test
    void testIsTimeout() {
        long now = System.currentTimeMillis();
        
        // 未超时
        assertFalse(TimeUtil.isTimeout(now - 1000, 10));
        
        // 已超时
        assertTrue(TimeUtil.isTimeout(now - 11000, 10));
        
        // 边界情况
        assertFalse(TimeUtil.isTimeout(0, 10));
        assertFalse(TimeUtil.isTimeout(now, 0));
    }
}
