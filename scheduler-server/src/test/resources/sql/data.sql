MERGE INTO t_schedule_config (
    task_type,
    display_name,
    schedule_limit,
    schedule_interval_ms,
    max_processing_time_ms,
    default_max_retries,
    default_retry_interval_ms,
    partition_threshold,
    enabled,
    created_at,
    updated_at
) KEY (task_type) VALUES (
    'Print',
    '打印任务',
    10,
    1000,
    60000,
    3,
    2000,
    1000000,
    1,
    CAST(UNIX_TIMESTAMP(NOW()) AS BIGINT) * 1000,
    CAST(UNIX_TIMESTAMP(NOW()) AS BIGINT) * 1000
);

MERGE INTO t_schedule_pos (
    task_type,
    begin_pos,
    end_pos,
    created_at,
    updated_at
) KEY (task_type) VALUES (
    'Print',
    1,
    1,
    CAST(UNIX_TIMESTAMP(NOW()) AS BIGINT) * 1000,
    CAST(UNIX_TIMESTAMP(NOW()) AS BIGINT) * 1000
);

