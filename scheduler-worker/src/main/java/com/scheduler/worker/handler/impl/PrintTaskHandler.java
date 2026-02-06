package com.scheduler.worker.handler.impl;

import com.alibaba.fastjson2.JSON;
import com.scheduler.common.vo.TaskVO;
import com.scheduler.worker.handler.NextStage;
import com.scheduler.worker.handler.TaskHandler;
import com.scheduler.worker.handler.TaskResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.util.HashMap;
import java.util.Map;

/**
 * 打印任务处理器
 * 
 * 演示三阶段任务：
 * 1. stage1: 打印元数据 + 执行stage1
 * 2. stage2: 打印元数据 + 执行stage2
 * 3. stage3: 打印元数据 + 执行stage3
 */
@Slf4j
@Component("PrintTaskHandler")
public class PrintTaskHandler implements TaskHandler<Map<String, Object>> {

    @Override
    public TaskResult<Map<String, Object>> handleProcess(TaskVO task) throws Exception {
        String stage = task.getCurrentStage();
        // 如果stage为空，默认为stage1
        if (stage == null || stage.isEmpty()) {
            stage = "stage1";
        }

        log.info("执行Print任务: taskId={}, stage={}", task.getTaskId(), stage);

        return switch (stage) {
            case "stage1" -> executeStage(task, "stage1", "stage2");
            case "stage2" -> executeStage(task, "stage2", "stage3");
            case "stage3" -> executeStage(task, "stage3", null);
            default -> throw new IllegalArgumentException("未知的阶段: " + stage);
        };
    }

    private TaskResult<Map<String, Object>> executeStage(TaskVO task, String currentStage, String nextStageName) throws Exception {
        // 获取 Worker 元数据
        String hostName = InetAddress.getLocalHost().getHostName();
        String hostAddress = InetAddress.getLocalHost().getHostAddress();
        String threadName = Thread.currentThread().getName();
        
        String metadata = String.format("Worker[%s/%s] Thread[%s]", hostName, hostAddress, threadName);
        
        // 打印
        String message = String.format("%s 执行%s", metadata, currentStage);
        System.out.println(message);

        // 构造结果
        Map<String, Object> resultData = new HashMap<>();
        resultData.put("stage", currentStage);
        resultData.put("executedAt", System.currentTimeMillis());
        resultData.put("worker", metadata);
        resultData.put("message", message);

        if (nextStageName != null) {
            // 准备下一阶段的上下文
            Map<String, Object> nextContext = new HashMap<>();
            
            // 继承原有上下文
            if (task.getContext() != null) {
                 try {
                     Map<String, Object> currentContext = JSON.parseObject(task.getContext(), Map.class);
                     if (currentContext != null) {
                        nextContext.putAll(currentContext);
                     }
                 } catch (Exception e) {
                     log.warn("解析上下文失败", e);
                 }
            }
            // 添加本阶段执行结果到上下文
            nextContext.put(currentStage + "_result", resultData);
            
            return TaskResult.next(resultData, NextStage.of(nextStageName, JSON.toJSONString(nextContext)));
        } else {
            return TaskResult.success(resultData);
        }
    }
}
