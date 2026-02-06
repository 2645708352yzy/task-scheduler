CREATE TABLE IF NOT EXISTS t_schedule_config (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    task_type VARCHAR(64) NOT NULL,
    display_name VARCHAR(128),
    schedule_limit INT NOT NULL DEFAULT 100,
    schedule_interval_ms BIGINT NOT NULL DEFAULT 5000,
    max_processing_time_ms BIGINT NOT NULL DEFAULT 300000,
    default_max_retries INT NOT NULL DEFAULT 3,
    default_retry_interval_ms BIGINT NOT NULL DEFAULT 10000,
    partition_threshold INT NOT NULL DEFAULT 5000000,
    enabled TINYINT NOT NULL DEFAULT 1,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    CONSTRAINT uk_schedule_config_task_type UNIQUE (task_type)
);

CREATE TABLE IF NOT EXISTS t_schedule_pos (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    task_type VARCHAR(64) NOT NULL,
    begin_pos INT NOT NULL DEFAULT 1,
    end_pos INT NOT NULL DEFAULT 1,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    CONSTRAINT uk_schedule_pos_task_type UNIQUE (task_type)
);

CREATE TABLE IF NOT EXISTS t_print_task_1 (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    task_id VARCHAR(128) NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    task_type VARCHAR(64) NOT NULL,
    current_stage VARCHAR(64) NOT NULL,
    context CLOB NOT NULL,
    status TINYINT NOT NULL DEFAULT 1,
    priority INT NOT NULL DEFAULT 50,
    order_time BIGINT NOT NULL,
    executor_id VARCHAR(64),
    locked_at BIGINT,
    max_retries INT NOT NULL DEFAULT 3,
    retry_interval_ms BIGINT NOT NULL DEFAULT 10000,
    current_retry INT NOT NULL DEFAULT 0,
    schedule_log CLOB,
    error_msg VARCHAR(1024),
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    CONSTRAINT uk_task_id UNIQUE (task_id)
);

