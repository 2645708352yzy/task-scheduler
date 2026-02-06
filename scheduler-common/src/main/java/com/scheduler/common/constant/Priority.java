package com.scheduler.common.constant;

/**
 * 任务优先级常量
 * 优先级越高，OrderTime 越小，越优先执行
 */
public final class Priority {
    
    /**
     * 低优先级
     */
    public static final int LOW = 25;
    
    /**
     * 普通优先级（默认）
     */
    public static final int NORMAL = 50;

    /**
     * 默认优先级
     */
    public static final int DEFAULT = NORMAL;
    
    /**
     * 高优先级
     */
    public static final int HIGH = 75;
    
    /**
     * 紧急优先级
     */
    public static final int URGENT = 200;
    
    /**
     * 最小优先级值
     */
    public static final int MIN = 0;
    
    /**
     * 最大优先级值
     */
    public static final int MAX = 1000;
    
    private Priority() {
        // 工具类，禁止实例化
    }
    
    /**
     * 验证优先级是否合法
     */
    public static boolean isValid(int priority) {
        return priority >= MIN && priority <= MAX;
    }
    
    /**
     * 获取优先级描述
     */
    public static String getDescription(int priority) {
        if (priority >= URGENT) {
            return "紧急";
        } else if (priority >= HIGH) {
            return "高";
        } else if (priority >= NORMAL) {
            return "普通";
        } else if (priority >= LOW) {
            return "低";
        } else {
            return "最低";
        }
    }
}
