package com.scheduler.common.util;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * 时间工具类
 */
public class TimeUtil {
    
    /**
     * 默认时间格式
     */
    private static final DateTimeFormatter DEFAULT_FORMATTER = 
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    
    /**
     * 默认时区
     */
    private static final ZoneId DEFAULT_ZONE = ZoneId.systemDefault();
    
    private TimeUtil() {
        // 工具类，禁止实例化
    }
    
    /**
     * 获取当前时间戳（毫秒）
     */
    public static long currentTimeMillis() {
        return System.currentTimeMillis();
    }
    
    /**
     * 获取当前时间戳（秒）
     */
    public static long currentTimeSeconds() {
        return System.currentTimeMillis() / 1000;
    }
    
    /**
     * 时间戳（毫秒）转字符串
     */
    public static String format(long timestamp) {
        LocalDateTime dateTime = LocalDateTime.ofInstant(
            Instant.ofEpochMilli(timestamp), DEFAULT_ZONE);
        return dateTime.format(DEFAULT_FORMATTER);
    }
    
    /**
     * 时间戳（毫秒）转字符串（自定义格式）
     */
    public static String format(long timestamp, String pattern) {
        LocalDateTime dateTime = LocalDateTime.ofInstant(
            Instant.ofEpochMilli(timestamp), DEFAULT_ZONE);
        return dateTime.format(DateTimeFormatter.ofPattern(pattern));
    }
    
    /**
     * 计算指数退避延迟（毫秒）
     * 公式：baseDelay * 2^retryCount
     */
    public static long calculateExponentialBackoff(int retryCount, long baseDelayMs) {
        if (retryCount < 0) {
            throw new IllegalArgumentException("retryCount must be non-negative");
        }
        if (baseDelayMs <= 0) {
            throw new IllegalArgumentException("baseDelayMs must be positive");
        }
        
        // 防止溢出，最大重试次数限制为 20
        int safeRetryCount = Math.min(retryCount, 20);
        return baseDelayMs * (1L << safeRetryCount);
    }
    
    /**
     * 计算下次执行时间（毫秒）
     */
    public static long calculateNextExecuteTime(int retryCount, long baseDelayMs) {
        long delay = calculateExponentialBackoff(retryCount, baseDelayMs);
        return currentTimeMillis() + delay;
    }
    
    /**
     * 判断任务是否超时
     */
    public static boolean isTimeout(long executeTime, int timeoutSeconds) {
        if (executeTime <= 0 || timeoutSeconds <= 0) {
            return false;
        }
        long timeoutMs = timeoutSeconds * 1000L;
        return (currentTimeMillis() - executeTime) > timeoutMs;
    }
}
