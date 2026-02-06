package com.scheduler.common.dto;

import lombok.Data;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;


/**
 * 任务获取请求
 */
@Data
public class TaskAcquireRequest {
    
    /**
     * 任务类型
     */
    @NotBlank(message = "任务类型不能为空")
    private String taskType;
    
    /**
     * 执行器ID（Worker ID）
     */
    @NotBlank(message = "执行器ID不能为空")
    private String executorId;
    
    /**
     * 批量大小（默认10）
     */
    @Min(value = 1, message = "批量大小最小为1")
    @Max(value = 100, message = "批量大小最大为100")
    private Integer batchSize = 10;

    /**
     * 长轮询等待时间（毫秒，默认0表示不等待）
     */
    @Min(value = 0, message = "等待时间不能为负数")
    private Long waitTimeMs = 0L;
}
