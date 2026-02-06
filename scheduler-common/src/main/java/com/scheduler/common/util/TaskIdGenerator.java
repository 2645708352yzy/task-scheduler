package com.scheduler.common.util;

import cn.hutool.core.lang.Snowflake;
import cn.hutool.core.util.IdUtil;

/**
 * 任务ID生成器（基于雪花算法）
 */
public class TaskIdGenerator {
    
    /**
     * 雪花算法实例
     */
    private static volatile Snowflake SNOWFLAKE = IdUtil.getSnowflake(1, 1);
    
    private TaskIdGenerator() {
        // 工具类，禁止实例化
    }

    /**
     * 初始化雪花算法（应在应用启动时调用）
     * 
     * @param workerId     终端ID (0-31)
     * @param datacenterId 数据中心ID (0-31)
     */
    public static void init(long workerId, long datacenterId) {
        SNOWFLAKE = IdUtil.getSnowflake(workerId, datacenterId);
    }
    
    /**
     * 生成任务ID
     * 格式：{snowflakeId}_{taskType}_{pos}
     * 
     * @param taskType 任务类型
     * @param pos 分表位置后缀
     * @return 任务ID
     */
    public static String generate(String taskType, int pos) {
        if (taskType == null || taskType.trim().isEmpty()) {
            throw new IllegalArgumentException("任务类型不能为空");
        }
        return SNOWFLAKE.nextId() + "_" + taskType + "_" + pos;
    }

    /**
     * 从任务ID中提取雪花ID部分
     * 
     * @param taskId 任务ID（格式：{snowflakeId}_{taskType}_{pos}）
     * @return 雪花ID
     */
    public static long extractSnowflakeId(String taskId) {
        if (taskId == null || taskId.isEmpty()) {
            throw new IllegalArgumentException("任务ID不能为空");
        }
        
        int separatorIndex = taskId.indexOf('_');
        if (separatorIndex <= 0) {
            throw new IllegalArgumentException("任务ID格式错误");
        }
        
        try {
            return Long.parseLong(taskId.substring(0, separatorIndex));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("无效的任务ID格式: " + taskId, e);
        }
    }

    /**
     * 从任务ID中提取任务类型
     * 
     * @param taskId 任务ID（格式：{snowflakeId}_{taskType}_{pos}）
     * @return 任务类型
     */
    public static String extractTaskType(String taskId) {
        if (taskId == null || taskId.isEmpty()) {
            throw new IllegalArgumentException("任务ID不能为空");
        }
        
        String[] parts = taskId.split("_");
        if (parts.length < 3) {
            throw new IllegalArgumentException("任务ID格式错误");
        }
        
        return parts[1];
    }

    /**
     * 从任务ID中提取分表位置
     * 
     * @param taskId 任务ID（格式：{snowflakeId}_{taskType}_{pos}）
     * @return 分表位置
     */
    public static int extractPos(String taskId) {
        if (taskId == null || taskId.isEmpty()) {
            throw new IllegalArgumentException("任务ID不能为空");
        }
        
        String[] parts = taskId.split("_");
        if (parts.length < 3) {
            throw new IllegalArgumentException("任务ID格式错误，缺少pos后缀");
        }
        
        try {
            return Integer.parseInt(parts[2]);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("无效的pos格式: " + parts[2], e);
        }
    }

    /**
     * 从任务ID中提取时间戳（毫秒）
     */
    public static long extractTimestamp(String taskId) {
        long snowflakeId = extractSnowflakeId(taskId);
        return (snowflakeId >> 22) + 1288834974657L; // 假设使用了Hutool默认起始时间，实际应与Snowflake配置一致
        // 注意：这里简单实现，实际Snowflake起始时间可能不同。
        // 但IdUtil.getSnowflake()默认起始时间是2010-11-04 09:42:54.657 -> 1288834974657L
    }

    /**
     * 验证任务ID格式是否合法
     * 格式：{snowflakeId}_{taskType}_{pos}
     */
    public static boolean isValid(String taskId) {
        if (taskId == null || taskId.isEmpty()) {
            return false;
        }
        
        String[] parts = taskId.split("_", -1);
        if (parts.length < 3) {
            return false;
        }
        
        try {
            // 1. 雪花ID
            Long.parseLong(parts[0]);
            
            // 2. TaskType
            if (parts[1].trim().isEmpty()) {
                return false;
            }
            
            // 3. Pos
            Integer.parseInt(parts[2]);
            
            return true;
        } catch (Exception e) {
            return false;
        }
    }
    
    private static boolean isValidOldFormat(String[] parts) {
        try {
            Long.parseLong(parts[0]);
            return !parts[1].trim().isEmpty();
        } catch (Exception e) {
            return false;
        }
    }
}
