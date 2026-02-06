package com.scheduler.worker;

import com.alibaba.fastjson2.JSON;
import com.scheduler.common.dto.TaskCreateRequest;
import com.scheduler.common.model.ApiResponse;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * 任务创建工具类
 * 交互式向server批量添加任务
 * 支持创建Print和Face任务
 * 启动后等待用户输入命令
 */
@Slf4j
public class TaskCreationTool {

    private static final OkHttpClient httpClient = new OkHttpClient();
    private static final MediaType JSON_MEDIA_TYPE = MediaType.get("application/json; charset=utf-8");
    
    public static void main(String[] args) {
        String serverUrl = "http://localhost:8080";
        
        System.out.println("任务创建工具已启动");
        System.out.println("使用方法: 输入 'print [数量]' 或 'face [数量]' 创建任务");
        System.out.println("例如: 'print 10' 创建10个Print任务");
        System.out.println("输入 'quit' 或 'exit' 退出程序");
        System.out.println();
        
        java.util.Scanner scanner = new java.util.Scanner(System.in);
        
        while (true) {
            System.out.print("请输入命令: ");
            String input = scanner.nextLine().trim();
            
            if ("quit".equalsIgnoreCase(input) || "exit".equalsIgnoreCase(input)) {
                System.out.println("退出程序");
                break;
            }
            
            if (input.isEmpty()) {
                continue;
            }
            
            String[] parts = input.split("\\s+");
            if (parts.length < 1 || parts.length > 2) {
                System.out.println("无效输入，请使用格式: 'print [数量]' 或 'face [数量]'");
                continue;
            }
            
            String taskType = parts[0].trim().toLowerCase();
            int taskCount = 10; // 默认数量
            
            if (parts.length == 2) {
                try {
                    taskCount = Integer.parseInt(parts[1].trim());
                    if (taskCount <= 0 || taskCount > 1000) {
                        System.out.println("任务数量必须在1-1000之间");
                        continue;
                    }
                } catch (NumberFormatException e) {
                    System.out.println("任务数量必须是数字");
                    continue;
                }
            }
            
            if (!("print".equals(taskType) || "face".equals(taskType))) {
                System.out.println("不支持的任务类型: " + taskType + ", 请使用 'print' 或 'face'");
                continue;
            }
            
            // 转换为正确的任务类型名称
            String finalTaskType = "print".equals(taskType) ? "Print" : "Face";
            
            try {
                createTasks(serverUrl, finalTaskType, taskCount);
                System.out.println("批量创建" + finalTaskType + "任务完成");
            } catch (Exception e) {
                System.out.println("创建任务时发生错误: " + e.getMessage());
            }
        }
        
        scanner.close();
    }
    
    private static void createTasks(String serverUrl, String taskType, int taskCount) throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(taskCount);
        ExecutorService executor = Executors.newFixedThreadPool(10);
        
        System.out.println("开始创建" + taskType + "任务，数量: " + taskCount);
        
        for (int i = 0; i < taskCount; i++) {
            final int taskId = i + 1;
            final String finalServerUrl = serverUrl;
            final String finalTaskType = taskType;
            executor.submit(() -> {
                try {
                    TaskCreateRequest request = buildTaskRequestByType(finalTaskType, taskId);
                    ApiResponse<String> response = createTask(finalServerUrl, request);
                    
                    if (response != null && response.isSuccess()) {
                        log.info("成功创建{}任务 #{}: {}", finalTaskType, taskId, response.getData());
                    } else {
                        String errorMsg = response != null ? response.getMessage() : "响应为空";
                        log.error("创建{}任务 #{} 失败: {}", finalTaskType, taskId, errorMsg);
                    }
                } catch (Exception e) {
                    log.error("创建{}任务 #" + taskId + " 时发生异常", finalTaskType, e);
                } finally {
                    latch.countDown();
                }
            });
        }
        
        latch.await();
        executor.shutdown();
    }

    private static TaskCreateRequest buildTaskRequestByType(String taskType, int taskId) {
        return switch (taskType) {
            case "Print" -> buildPrintTaskRequest(taskId);
            case "Face" -> buildFaceTaskRequest(taskId);
            default ->
                    throw new IllegalArgumentException("不支持的任务类型: " + taskType + ", 请使用 'Print' 或 'Face'");
        };
    }

    private static ApiResponse<String> createTask(String serverUrl, TaskCreateRequest request) throws IOException {
        String url = serverUrl + "/api/v1/tasks";
        String requestBody = JSON.toJSONString(request);
        
        Request httpRequest = new Request.Builder()
            .url(url)
            .post(RequestBody.create(requestBody, JSON_MEDIA_TYPE))
            .build();
        
        try (Response response = httpClient.newCall(httpRequest).execute()) {
            String responseBody = response.body() != null ? response.body().string() : "";
            
            if (!response.isSuccessful()) {
                log.error("创建任务失败: code={}, body={}", response.code(), responseBody);
                return ApiResponse.error(response.code(), "HTTP " + response.code() + ": " + responseBody);
            }
            
            // 解析响应

            return JSON.parseObject(
                responseBody,
                new com.alibaba.fastjson2.TypeReference<ApiResponse<String>>() {}
            );
        }
    }

    /**
     * 构建Face任务请求
     * 
     * @param taskId 任务ID
     * @return 任务创建请求
     */
    private static TaskCreateRequest buildFaceTaskRequest(int taskId) {
        TaskCreateRequest request = new TaskCreateRequest();
        request.setTaskType("Face");
        request.setUserId("face-user-" + taskId);
        request.setPriority(100);
        request.setMaxRetries(0);
        request.setExecuteTimeoutSeconds(600); // 10分钟超时
        
        // 设置任务参数
        Map<String, Object> context = new HashMap<>();
        context.put("dataDir", "d:\\Project-Java\\TaskScheduler-v1\\Face-Recongnition\\data");
        context.put("testDir", "d:\\Project-Java\\TaskScheduler-v1\\Face-Recongnition\\test");
        request.setParams(JSON.toJSONString(context));
        
        return request;
    }

    /**
     * 构建print任务请求
     * 
     * @param taskId 任务ID
     * @return 任务创建请求
     */
    private static TaskCreateRequest buildPrintTaskRequest(int taskId) {
        TaskCreateRequest request = new TaskCreateRequest();
        request.setTaskType("Print");
        request.setUserId("test-user-" + taskId);
        request.setPriority(50);
        request.setMaxRetries(3);
        request.setExecuteTimeoutSeconds(300); // 5分钟超时
        
        // 设置任务参数，包含打印任务的具体参数
        Map<String, Object> context = new HashMap<>();
        context.put("fileName", "test-file-" + taskId + ".pdf");
        context.put("printerName", "printer-001");
        context.put("copies", 1);
        context.put("color", false);
        context.put("duplex", true);
        request.setParams(JSON.toJSONString(context));
        
        return request;
    }
}