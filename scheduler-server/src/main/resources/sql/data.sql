-- TaskScheduler 初始数据
-- 支持 Print 和 Face 两种任务类型

-- ==================== Print 任务配置 ====================
INSERT INTO `t_schedule_config` (
    `task_type`, 
    `display_name`, 
    `schedule_limit`, 
    `schedule_interval_ms`, 
    `max_processing_time_ms`, 
    `default_max_retries`, 
    `default_retry_interval_ms`, 
    `partition_threshold`, 
    `enabled`, 
    `created_at`, 
    `updated_at`
) VALUES (
    'Print',
    '打印任务',
    10, -- 每次调度获取10个任务
    1000, -- 调度间隔1秒
    60000, -- 任务最大处理时间60秒
    3, -- 默认重试3次
    2000, -- 重试间隔2秒
    1000000, -- 分区阈值
    1, -- 启用
    UNIX_TIMESTAMP(NOW()) * 1000,
    UNIX_TIMESTAMP(NOW()) * 1000
) ON DUPLICATE KEY UPDATE `updated_at` = UNIX_TIMESTAMP(NOW()) * 1000;

-- Print 任务分表游标
INSERT INTO `t_schedule_pos` (
    `task_type`, 
    `begin_pos`, 
    `end_pos`, 
    `created_at`, 
    `updated_at`
) VALUES (
    'Print',
    1,
    1,
    UNIX_TIMESTAMP(NOW()) * 1000,
    UNIX_TIMESTAMP(NOW()) * 1000
) ON DUPLICATE KEY UPDATE `updated_at` = UNIX_TIMESTAMP(NOW()) * 1000;

-- ==================== Face 任务配置 ====================
INSERT INTO `t_schedule_config` (
    `task_type`, 
    `display_name`, 
    `schedule_limit`, 
    `schedule_interval_ms`, 
    `max_processing_time_ms`, 
    `default_max_retries`, 
    `default_retry_interval_ms`, 
    `partition_threshold`, 
    `enabled`, 
    `created_at`, 
    `updated_at`
) VALUES (
    'Face',
    '人脸识别任务',
    5, -- 每次调度获取5个任务（Face任务较重，数量少一些）
    2000, -- 调度间隔2秒
    300000, -- 任务最大处理时间5分钟（Face任务耗时较长）
    3, -- 默认重试3次
    5000, -- 重试间隔5秒
    1000000, -- 分区阈值
    1, -- 启用
    UNIX_TIMESTAMP(NOW()) * 1000,
    UNIX_TIMESTAMP(NOW()) * 1000
) ON DUPLICATE KEY UPDATE `updated_at` = UNIX_TIMESTAMP(NOW()) * 1000;

-- Face 任务分表游标
INSERT INTO `t_schedule_pos` (
    `task_type`, 
    `begin_pos`, 
    `end_pos`, 
    `created_at`, 
    `updated_at`
) VALUES (
    'Face',
    1,
    1,
    UNIX_TIMESTAMP(NOW()) * 1000,
    UNIX_TIMESTAMP(NOW()) * 1000
) ON DUPLICATE KEY UPDATE `updated_at` = UNIX_TIMESTAMP(NOW()) * 1000;
