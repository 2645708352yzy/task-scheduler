package com.scheduler.worker.handler.example;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.scheduler.common.vo.TaskVO;
import com.scheduler.worker.handler.NextStage;
import com.scheduler.worker.handler.TaskHandler;
import com.scheduler.worker.handler.TaskResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;

/**
 * 文件处理器示例
 * 
 * 演示三阶段任务的实现：
 * 1. readFile: 读取文件内容
 * 2. processContent: 处理文件内容
 * 3. writeResult: 写入处理结果
 * 
 * 需求：11.1, 11.2, 11.3, 11.4, 11.5
 */
@Slf4j
@Component
public class FileProcessorHandler implements TaskHandler<Map<String, Object>> {
    
    /**
     * 任务入口方法
     * 
     * 根据当前阶段调用对应的处理方法
     */
    @Override
    public TaskResult<Map<String, Object>> handleProcess(TaskVO task) throws Exception {
        String stage = task.getCurrentStage();
        
        log.info("执行文件处理任务: taskId={}, stage={}", task.getTaskId(), stage);
        
        return switch (stage) {
            case "readFile" -> readFile(task);
            case "processContent" -> processContent(task);
            case "writeResult" -> writeResult(task);
            default -> throw new IllegalArgumentException("未知的阶段: " + stage);
        };
    }
    
    /**
     * 阶段 1: 读取文件内容
     * 
     * @param task 任务信息
     * @return 任务结果，包含文件内容和下一阶段信息
     */
    private TaskResult<Map<String, Object>> readFile(TaskVO task) throws IOException {
        JSONObject params = JSON.parseObject(task.getContext());
        String filePath = params.getString("filePath");
        
        log.info("读取文件: filePath={}", filePath);
        
        // 读取文件内容
        Path path = Paths.get(filePath);
        String content = Files.readString(path);
        
        log.info("文件读取成功: size={} bytes", content.length());
        
        // 准备下一阶段的上下文
        Map<String, Object> nextContext = new HashMap<>();
        nextContext.put("filePath", filePath);
        nextContext.put("content", content);
        nextContext.put("readTime", System.currentTimeMillis());
        
        // 返回结果，进入下一阶段
        Map<String, Object> result = new HashMap<>();
        result.put("stage", "readFile");
        result.put("contentLength", content.length());
        
        return TaskResult.next(
            result,
            NextStage.of("processContent", JSON.toJSONString(nextContext))
        );
    }
    
    /**
     * 阶段 2: 处理文件内容
     * 
     * @param task 任务信息
     * @return 任务结果，包含处理后的内容和下一阶段信息
     */
    private TaskResult<Map<String, Object>> processContent(TaskVO task) {
        JSONObject params = JSON.parseObject(task.getContext());
        String content = params.getString("content");
        String filePath = params.getString("filePath");
        
        log.info("处理文件内容: length={}", content.length());
        
        // 示例处理：转换为大写
        String processedContent = content.toUpperCase();
        
        // 统计信息
        int lineCount = content.split("\n").length;
        int wordCount = content.split("\\s+").length;
        
        log.info("内容处理完成: lines={}, words={}", lineCount, wordCount);
        
        // 准备下一阶段的上下文
        Map<String, Object> nextContext = new HashMap<>();
        nextContext.put("filePath", filePath);
        nextContext.put("processedContent", processedContent);
        nextContext.put("lineCount", lineCount);
        nextContext.put("wordCount", wordCount);
        nextContext.put("processTime", System.currentTimeMillis());
        
        // 返回结果，进入下一阶段
        Map<String, Object> result = new HashMap<>();
        result.put("stage", "processContent");
        result.put("lineCount", lineCount);
        result.put("wordCount", wordCount);
        
        return TaskResult.next(
            result,
            NextStage.of("writeResult", JSON.toJSONString(nextContext))
        );
    }
    
    /**
     * 阶段 3: 写入处理结果
     * 
     * @param task 任务信息
     * @return 任务结果，无下一阶段（任务完成）
     */
    private TaskResult<Map<String, Object>> writeResult(TaskVO task) throws IOException {
        JSONObject params = JSON.parseObject(task.getContext());
        String filePath = params.getString("filePath");
        String processedContent = params.getString("processedContent");
        Integer lineCount = params.getInteger("lineCount");
        Integer wordCount = params.getInteger("wordCount");
        
        log.info("写入处理结果: filePath={}", filePath);
        
        // 生成输出文件路径
        String outputPath = filePath.replace(".txt", "_processed.txt");
        
        // 写入处理后的内容
        Path path = Paths.get(outputPath);
        Files.writeString(path, processedContent);
        
        log.info("结果写入成功: outputPath={}", outputPath);
        
        // 返回最终结果，无下一阶段
        Map<String, Object> result = new HashMap<>();
        result.put("stage", "writeResult");
        result.put("outputPath", outputPath);
        result.put("lineCount", lineCount);
        result.put("wordCount", wordCount);
        result.put("success", true);
        
        return TaskResult.success(result);
    }
    
    /**
     * 任务最终成功时的回调
     */
    @Override
    public void handleFinish(TaskVO task) {
        log.info("文件处理任务完成: taskId={}", task.getTaskId());
        
        // 可以在这里执行清理、通知等操作
        // 例如：发送成功通知、清理临时文件等
    }
    
    /**
     * 任务最终失败时的回调
     */
    @Override
    public void handleError(TaskVO task, String errorMsg) {
        log.error("文件处理任务失败: taskId={}, error={}", task.getTaskId(), errorMsg);
        
        // 可以在这里执行兜底处理
        // 例如：发送告警、记录失败日志、清理资源等
    }
}
