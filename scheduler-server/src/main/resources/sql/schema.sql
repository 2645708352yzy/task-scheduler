-- TaskScheduler 数据库初始化脚本
-- 创建基础表结构（Print 和 Face 两种任务类型）

-- 1. 任务配置表
CREATE TABLE IF NOT EXISTS `t_schedule_config` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `task_type` VARCHAR(64) NOT NULL COMMENT '任务类型（唯一标识）',
    `display_name` VARCHAR(128) COMMENT '显示名称',
    
    -- 调度参数
    `schedule_limit` INT NOT NULL DEFAULT 100 COMMENT '单次拉取上限',
    `schedule_interval_ms` BIGINT NOT NULL DEFAULT 5000 COMMENT '调度间隔(ms)',
    `max_processing_time_ms` BIGINT NOT NULL DEFAULT 300000 COMMENT '最大处理时间(ms)',
    
    -- 默认重试策略
    `default_max_retries` INT NOT NULL DEFAULT 3 COMMENT '默认最大重试次数',
    `default_retry_interval_ms` BIGINT NOT NULL DEFAULT 10000 COMMENT '默认重试间隔(ms)',
    
    -- 分表配置
    `partition_threshold` INT NOT NULL DEFAULT 5000000 COMMENT '分表阈值(行数)',
    
    `enabled` TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用: 0-禁用, 1-启用',
    `created_at` BIGINT NOT NULL COMMENT '创建时间戳(ms)',
    `updated_at` BIGINT NOT NULL COMMENT '更新时间戳(ms)',
    
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_schedule_config_task_type` (`task_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='任务调度配置表';

-- 2. 分表游标表
CREATE TABLE IF NOT EXISTS `t_schedule_pos` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `task_type` VARCHAR(64) NOT NULL COMMENT '任务类型',
    
    -- 游标位置（约束：begin_pos <= end_pos <= begin_pos + 1）
    `begin_pos` INT NOT NULL DEFAULT 1 COMMENT '消费游标（最早有存活任务的表）',
    `end_pos` INT NOT NULL DEFAULT 1 COMMENT '写入游标（新任务写入的表）',
    
    `created_at` BIGINT NOT NULL,
    `updated_at` BIGINT NOT NULL,
    
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_schedule_pos_task_type` (`task_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='分表游标管理';

-- 3. Print 任务表
CREATE TABLE IF NOT EXISTS `t_print_task_1` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    
    -- 任务标识
    `task_id` VARCHAR(128) NOT NULL COMMENT '任务ID（全局唯一）',
    `user_id` VARCHAR(64) NOT NULL COMMENT '用户/租户ID',
    `task_type` VARCHAR(64) NOT NULL COMMENT '任务类型',
    
    -- 阶段信息
    `current_stage` VARCHAR(64) NOT NULL COMMENT '当前执行阶段（方法名）',
    `context` JSON NOT NULL COMMENT '任务上下文（阶段参数）',
    
    -- 状态与优先级
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态: 1-PENDING, 2-EXECUTING, 4-SUCCESS, 8-FAILED',
    `priority` INT NOT NULL DEFAULT 50 COMMENT '优先级（越大越优先）',
    `order_time` BIGINT NOT NULL COMMENT '排序时间 = modifyTime - priority',
    
    -- 执行信息
    `executor_id` VARCHAR(64) DEFAULT NULL COMMENT '执行器ID（Worker标识）',
    `locked_at` BIGINT DEFAULT NULL COMMENT '锁定时间戳(ms)',
    
    -- 重试配置
    `max_retries` INT NOT NULL DEFAULT 3 COMMENT '最大重试次数',
    `retry_interval_ms` BIGINT NOT NULL DEFAULT 10000 COMMENT '重试间隔(ms)',
    `current_retry` INT NOT NULL DEFAULT 0 COMMENT '当前重试次数',
    
    -- 日志
    `schedule_log` JSON DEFAULT NULL COMMENT '调度日志（最近执行记录）',
    `error_msg` VARCHAR(1024) DEFAULT NULL COMMENT '最近错误信息',
    
    -- 时间戳
    `created_at` BIGINT NOT NULL COMMENT '创建时间戳(ms)',
    `updated_at` BIGINT NOT NULL COMMENT '更新时间戳(ms)',
    
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_task_id` (`task_id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_status_order` (`status`, `order_time`),
    KEY `idx_executor_locked` (`executor_id`, `locked_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Print任务表';

-- 4. Face 任务表
CREATE TABLE IF NOT EXISTS `t_face_task_1` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    
    -- 任务标识
    `task_id` VARCHAR(128) NOT NULL COMMENT '任务ID（全局唯一）',
    `user_id` VARCHAR(64) NOT NULL COMMENT '用户/租户ID',
    `task_type` VARCHAR(64) NOT NULL COMMENT '任务类型',
    
    -- 阶段信息
    `current_stage` VARCHAR(64) NOT NULL COMMENT '当前执行阶段（方法名）',
    `context` JSON NOT NULL COMMENT '任务上下文（阶段参数）',
    
    -- 状态与优先级
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态: 1-PENDING, 2-EXECUTING, 4-SUCCESS, 8-FAILED',
    `priority` INT NOT NULL DEFAULT 50 COMMENT '优先级（越大越优先）',
    `order_time` BIGINT NOT NULL COMMENT '排序时间 = modifyTime - priority',
    
    -- 执行信息
    `executor_id` VARCHAR(64) DEFAULT NULL COMMENT '执行器ID（Worker标识）',
    `locked_at` BIGINT DEFAULT NULL COMMENT '锁定时间戳(ms)',
    
    -- 重试配置
    `max_retries` INT NOT NULL DEFAULT 3 COMMENT '最大重试次数',
    `retry_interval_ms` BIGINT NOT NULL DEFAULT 10000 COMMENT '重试间隔(ms)',
    `current_retry` INT NOT NULL DEFAULT 0 COMMENT '当前重试次数',
    
    -- 日志
    `schedule_log` JSON DEFAULT NULL COMMENT '调度日志（最近执行记录）',
    `error_msg` VARCHAR(1024) DEFAULT NULL COMMENT '最近错误信息',
    
    -- 时间戳
    `created_at` BIGINT NOT NULL COMMENT '创建时间戳(ms)',
    `updated_at` BIGINT NOT NULL COMMENT '更新时间戳(ms)',
    
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_task_id` (`task_id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_status_order` (`status`, `order_time`),
    KEY `idx_executor_locked` (`executor_id`, `locked_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Face任务表';
