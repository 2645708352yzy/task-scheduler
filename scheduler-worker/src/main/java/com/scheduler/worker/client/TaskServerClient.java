package com.scheduler.worker.client;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.TypeReference;
import com.scheduler.common.dto.TaskAcquireRequest;
import com.scheduler.common.dto.TaskCreateRequest;
import com.scheduler.common.dto.TaskUpdateRequest;
import com.scheduler.common.model.ApiResponse;
import com.scheduler.common.vo.TaskVO;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * TaskServer HTTP 客户端
 * 
 * Worker 与 Server 通信的 HTTP 客户端，使用 OkHttp 实现
 * 
 * 功能：
 * - acquireTasks: 获取待处理任务
 * - updateTask: 上报任务执行结果
 * 
 * 需求：10.2, 10.4
 */
@Slf4j
@Component
public class TaskServerClient {
    
    private static final MediaType JSON_MEDIA_TYPE = MediaType.get("application/json; charset=utf-8");
    
    @Value("${worker.server.url}")
    private String serverUrl;
    
    @Value("${worker.server.connect-timeout-ms:5000}")
    private int connectTimeoutMs;
    
    @Value("${worker.server.read-timeout-ms:40000}")
    private int readTimeoutMs;
    
    @Value("${worker.server.write-timeout-ms:30000}")
    private int writeTimeoutMs;
    
    @Value("${worker.server.max-idle-connections:10}")
    private int maxIdleConnections;
    
    @Value("${worker.server.keep-alive-duration-ms:300000}")
    private long keepAliveDurationMs;
    
    private OkHttpClient httpClient;
    
    @PostConstruct
    public void init() {
        // 配置连接池
        ConnectionPool connectionPool = new ConnectionPool(
            maxIdleConnections,
            keepAliveDurationMs,
            TimeUnit.MILLISECONDS
        );
        
        // 创建 OkHttpClient
        httpClient = new OkHttpClient.Builder()
            .connectTimeout(connectTimeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
            .writeTimeout(writeTimeoutMs, TimeUnit.MILLISECONDS)
            .connectionPool(connectionPool)
            .retryOnConnectionFailure(true)
            .build();
        
        log.info("TaskServerClient 初始化完成: serverUrl={}, connectTimeout={}ms, readTimeout={}ms",
            serverUrl, connectTimeoutMs, readTimeoutMs);
    }
    
    @PreDestroy
    public void destroy() {
        if (httpClient != null) {
            httpClient.dispatcher().executorService().shutdown();
            httpClient.connectionPool().evictAll();
            log.info("TaskServerClient 已关闭");
        }
    }
    
    /**
     * 创建任务
     * POST /api/v1/tasks
     * 
     * @param request 任务创建请求
     * @return 任务ID
     * @throws IOException 网络异常
     */
    public ApiResponse<String> createTask(TaskCreateRequest request) throws IOException {
        String url = serverUrl + "/api/v1/tasks";
        String requestBody = JSON.toJSONString(request);
        
        log.debug("创建任务: url={}, request={}", url, requestBody);
        
        Request httpRequest = new Request.Builder()
            .url(url)
            .post(RequestBody.create(requestBody, JSON_MEDIA_TYPE))
            .build();
        
        try (Response response = httpClient.newCall(httpRequest).execute()) {
            String responseBody = response.body() != null ? response.body().string() : "";
            
            if (!response.isSuccessful()) {
                log.error("创建任务失败: code={}, body={}", response.code(), responseBody);
                throw new IOException("创建任务失败: HTTP " + response.code());
            }
            
            log.debug("创建任务响应: {}", responseBody);
            
            // 解析响应
            ApiResponse<String> apiResponse = JSON.parseObject(
                responseBody,
                new TypeReference<ApiResponse<String>>() {}
            );
            
            if (apiResponse == null || !apiResponse.isSuccess()) {
                String errorMsg = apiResponse != null ? apiResponse.getMessage() : "响应解析失败";
                log.error("创建任务失败: {}", errorMsg);
                throw new IOException("创建任务失败: " + errorMsg);
            }
            
            log.info("成功创建任务: taskType={}, userId={}, taskId={}",
                request.getTaskType(), request.getUserId(), apiResponse.getData());
            
            return apiResponse;
        }
    }
    
    /**
     * 获取待处理任务
     * 
     * POST /api/v1/tasks/acquire
     * 
     * @param request 任务获取请求
     * @return 任务列表
     * @throws IOException 网络异常
     */
    public List<TaskVO> acquireTasks(TaskAcquireRequest request) throws IOException {
        String url = serverUrl + "/api/v1/tasks/acquire";
        String requestBody = JSON.toJSONString(request);

        Request httpRequest = new Request.Builder()
            .url(url)
            .post(RequestBody.create(requestBody, JSON_MEDIA_TYPE))
            .build();
        
        try (Response response = httpClient.newCall(httpRequest).execute()) {
            String responseBody = response.body() != null ? response.body().string() : "";
            
            if (!response.isSuccessful()) {
                log.error("获取任务失败: code={}, body={}", response.code(), responseBody);
                throw new IOException("获取任务失败: HTTP " + response.code());
            }
            // 解析响应
            ApiResponse<List<TaskVO>> apiResponse = JSON.parseObject(
                responseBody,
                new TypeReference<ApiResponse<List<TaskVO>>>() {}
            );
            
            if (apiResponse == null || !apiResponse.isSuccess()) {
                String errorMsg = apiResponse != null ? apiResponse.getMessage() : "响应解析失败";
                log.error("获取任务失败: {}", errorMsg);
                throw new IOException("获取任务失败: " + errorMsg);
            }
            
            List<TaskVO> tasks = apiResponse.getData();
            if(tasks!=null&& !tasks.isEmpty()){
                log.info("成功获取{}个{}任务",
                        tasks.size(),request.getTaskType());
            }
            return tasks;
        }
    }
    
    /**
     * 更新任务状态
     * 
     * PUT /api/v1/tasks/{taskId}
     * 
     * @param taskId 任务ID
     * @param request 任务更新请求
     * @throws IOException 网络异常
     */
    public void updateTask(String taskId, TaskUpdateRequest request) throws IOException {
        String url = serverUrl + "/api/v1/tasks/" + taskId;
        String requestBody = JSON.toJSONString(request);
        
        log.debug("更新任务: url={}, request={}", url, requestBody);
        
        Request httpRequest = new Request.Builder()
            .url(url)
            .put(RequestBody.create(requestBody, JSON_MEDIA_TYPE))
            .build();
        
        try (Response response = httpClient.newCall(httpRequest).execute()) {
            String responseBody = response.body() != null ? response.body().string() : "";
            
            if (!response.isSuccessful()) {
                log.error("更新任务失败: taskId={}, code={}, body={}", taskId, response.code(), responseBody);
                throw new IOException("更新任务失败: HTTP " + response.code());
            }
            
            log.debug("更新任务响应: {}", responseBody);
            
            // 解析响应
            ApiResponse<Void> apiResponse = JSON.parseObject(
                responseBody,
                new TypeReference<ApiResponse<Void>>() {}
            );
            
            if (apiResponse == null || !apiResponse.isSuccess()) {
                String errorMsg = apiResponse != null ? apiResponse.getMessage() : "响应解析失败";
                log.error("更新任务失败: taskId={}, error={}", taskId, errorMsg);
                throw new IOException("更新任务失败: " + errorMsg);
            }
            
            log.debug("成功更新任务: taskId={}, action={}", taskId, request.getAction());
        }
    }
}
