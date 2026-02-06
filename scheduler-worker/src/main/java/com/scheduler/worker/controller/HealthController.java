package com.scheduler.worker.controller;

import com.scheduler.worker.scheduler.WorkerScheduler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * Worker 健康检查控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/worker")
public class HealthController {

    @Autowired
    private WorkerScheduler workerScheduler;

    @Value("${worker.executor-id}")
    private String executorId;

    @Value("${worker.task-type}")
    private String taskType;

    /**
     * 健康检查
     */
    @GetMapping("/health")
    public Map<String, Object> health() {
        Map<String, Object> result = new HashMap<>();
        result.put("status", "UP");
        result.put("executorId", executorId);
        result.put("taskType", taskType);
        result.put("running", workerScheduler.isRunning());
        return result;
    }

    /**
     * Worker 信息
     */
    @GetMapping("/info")
    public Map<String, Object> info() {
        Map<String, Object> result = new HashMap<>();
        result.put("executorId", executorId);
        result.put("taskType", taskType);
        result.put("status", workerScheduler.isRunning() ? "RUNNING" : "STOPPED");
        return result;
    }
}
