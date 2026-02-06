package com.scheduler.worker.handler.impl;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.scheduler.common.vo.TaskVO;
import com.scheduler.worker.handler.NextStage;
import com.scheduler.worker.handler.TaskHandler;
import com.scheduler.worker.handler.TaskResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 人脸识别任务处理器
 * 
 * 阶段：
 * 1. preprocess: 数据预处理
 * 2. train: 模型训练
 * 3. verify: 模型验证
 */
@Slf4j
@Component("FaceTaskHandler")
public class FaceTaskHandler implements TaskHandler<Map<String, Object>> {

    @Value("${face.python.path:python}")
    private String pythonPath;

    @Value("${face.script.path:Face-Recongnition/face_task_executor.py}")
    private String scriptPath;

    @Value("${face.working.dir:Face-Recongnition}")
    private String workingDir;

    @Value("${face.output.dir:/tmp/face-results}")
    private String baseOutputDir;

    @Override
    public TaskResult<Map<String, Object>> handleProcess(TaskVO task) throws Exception {
        String stage = task.getCurrentStage();
        if (stage == null || stage.isEmpty()) {
            stage = "preprocess";
        }
        
        log.info("Processing Face Task: {} Stage: {}", task.getTaskId(), stage);
        
        // Parse context
        JSONObject context = JSON.parseObject(task.getContext());
        if (context == null) {
            context = new JSONObject();
        }
        
        String dataDir = context.getString("dataDir");
        String testDir = context.getString("testDir");
        // Use a subdirectory per task to avoid conflicts
        String outputDir = baseOutputDir + File.separator + task.getTaskId();
        
        // Ensure output dir exists
        File outputDirFile = new File(outputDir);
        if (!outputDirFile.exists()) {
            outputDirFile.mkdirs();
        }
        
        // Execute Python script
        executePythonScript(stage, dataDir, testDir, outputDir);
        
        Map<String, Object> resultData = new HashMap<>();
        resultData.put("stage", stage);
        resultData.put("outputDir", outputDir);
        resultData.put("message", stage + " completed successfully");
        
        // Determine next stage
        if ("preprocess".equals(stage)) {
            // Update context with outputDir if needed
            context.put("outputDir", outputDir);
            return TaskResult.next(resultData, NextStage.of("train", context.toJSONString()));
        } else if ("train".equals(stage)) {
            return TaskResult.next(resultData, NextStage.of("verify", context.toJSONString()));
        } else if ("verify".equals(stage)) {
            return TaskResult.success(resultData);
        } else {
            throw new IllegalArgumentException("Unknown stage: " + stage);
        }
    }
    
    private void executePythonScript(String stage, String dataDir, String testDir, String outputDir) throws Exception {
        List<String> command = new ArrayList<>();
        command.add(pythonPath);
        command.add(scriptPath);
        command.add("--stage");
        command.add(stage);
        command.add("--output-dir");
        command.add(outputDir);
        
        if (dataDir != null) {
            command.add("--data-dir");
            command.add(dataDir);
        }
        if (testDir != null) {
            command.add("--test-dir");
            command.add(testDir);
        }
        
        log.info("Executing command: {}", String.join(" ", command));
        
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.directory(new File(workingDir));
        pb.redirectErrorStream(true);
        
        Process process = pb.start();
        
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                log.info("[Python] " + line);
            }
        }
        
        int exitCode = process.waitFor();
        if (exitCode != 0) {
            throw new RuntimeException("Python script failed with exit code: " + exitCode);
        }
    }
}
