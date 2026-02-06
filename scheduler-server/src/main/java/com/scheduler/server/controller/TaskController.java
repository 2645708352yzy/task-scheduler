package com.scheduler.server.controller;

import com.scheduler.common.dto.TaskAcquireRequest;
import com.scheduler.common.dto.TaskCreateRequest;
import com.scheduler.common.dto.TaskUpdateRequest;
import com.scheduler.common.vo.ApiResponse;
import com.scheduler.common.vo.PageResult;
import com.scheduler.common.vo.TaskVO;
import com.scheduler.core.domain.Task;
import com.scheduler.server.service.TaskAcquireLongPollingManager;
import com.scheduler.server.service.TaskAppService;
import com.scheduler.server.service.TaskVoAssembler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.request.async.DeferredResult;

import jakarta.validation.Valid;
import java.util.List;


/**
 * 任务控制器
 * 提供任务的 REST API 接口：
 * - POST /api/v1/tasks - 创建任务
 * - GET /api/v1/tasks/{taskId} - 查询任务详情
 * - GET /api/v1/tasks - 分页查询任务列表
 * - PUT /api/v1/tasks/{taskId} - 更新任务状态
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/tasks")
public class TaskController {
    
    @Autowired
    private TaskAppService taskAppService;

    @Autowired
    private TaskAcquireLongPollingManager taskAcquireLongPollingManager;

    @Autowired
    private TaskVoAssembler taskVoAssembler;
    
    /**
     * 创建任务
     * POST /api/v1/tasks
     * 
     * @param request 创建请求
     * @return 任务ID
     */
    @PostMapping
    public ApiResponse<String> createTask(@Valid @RequestBody TaskCreateRequest request) {
        log.info("收到创建任务请求: userId={}, taskType={}", 
            request.getUserId(), request.getTaskType());
        
        String taskId = taskAppService.createTask(request);
        
        return ApiResponse.success("任务创建成功", taskId);
    }
    
    /**
     * 查询任务详情
     * GET /api/v1/tasks/{taskId}
     * 
     * @param taskId 任务ID
     * @return 任务详情
     */
    @GetMapping("/{taskId}")
    public ApiResponse<TaskVO> getTask(
            @PathVariable String taskId) {
        
        log.info("收到查询任务请求: taskId={}", taskId);
        
        Task task = taskAppService.getTaskById(taskId);
        TaskVO taskVO = convertToVO(task);
        
        return ApiResponse.success(taskVO);
    }
    
    /**
     * 分页查询任务列表
     * GET /api/v1/tasks?userId=xxx&taskType=xxx&page=1&pageSize=10
     * 
     * @param userId 用户ID
     * @param taskType 任务类型
     * @param page 页码（默认1）
     * @param pageSize 每页大小（默认10）
     * @return 分页结果
     */
    @GetMapping
    public ApiResponse<PageResult<TaskVO>> listTasks(
            @RequestParam String userId,
            @RequestParam String taskType,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        
        log.info("收到分页查询任务请求: userId={}, taskType={}, page={}, pageSize={}", 
            userId, taskType, page, pageSize);
        
        PageResult<Task> taskPage = taskAppService.listTasksByUserId(
            userId, taskType, page, pageSize);
        
        // 转换为 VO
        PageResult<TaskVO> voPage = new PageResult<>();
        voPage.setList(taskPage.getList().stream()
            .map(this::convertToVO)
            .collect(java.util.stream.Collectors.toList()));
        voPage.setTotal(taskPage.getTotal());
        voPage.setPage(taskPage.getPage());
        voPage.setPageSize(taskPage.getPageSize());
        voPage.setTotalPages(taskPage.getTotalPages());
        voPage.setHasNext(taskPage.getHasNext());
        voPage.setHasPrevious(taskPage.getHasPrevious());
        
        return ApiResponse.success(voPage);
    }
    
    /**
     * Worker 获取任务
     * POST /api/v1/tasks/acquire
     * 
     * @param request 获取请求
     * @return 任务列表
     */
    @PostMapping("/acquire")
    public DeferredResult<ApiResponse<List<TaskVO>>> acquireTasks(@Valid @RequestBody TaskAcquireRequest request) {
        log.info("Worker 请求获取任务: taskType={}, executorId={}, batchSize={}, waitTimeMs={}",
            request.getTaskType(), request.getExecutorId(), request.getBatchSize(), request.getWaitTimeMs());
        return taskAcquireLongPollingManager.acquire(request);
    }
    
    /**
     * 更新任务状态
     * PUT /api/v1/tasks/{taskId}
     * 
     * @param taskId 任务ID
     * @param request 更新请求
     * @return 成功响应
     */
    @PutMapping("/{taskId}")
    public ApiResponse<Void> updateTask(
            @PathVariable String taskId,
            @Valid @RequestBody TaskUpdateRequest request) {
        
        log.info("收到更新任务请求: taskId={}, action={}", taskId, request.getAction());
        
        String action = request.getAction();

        switch (action) {
            case "complete" -> {
                // 完成任务
                taskAppService.completeTask(taskId);
                return ApiResponse.success("任务已完成", null);
            }
            case "fail" -> {
                // 任务失败
                taskAppService.failTask(taskId, request.getErrorMsg());
                return ApiResponse.success("任务已标记为失败", null);
            }
            case "transition" -> {
                // 阶段转换
                taskAppService.transitionTask(taskId,
                        request.getNextStage(), request.getContext());
                return ApiResponse.success("任务已转换到下一阶段", null);
            }
            case null, default -> {
                return ApiResponse.error(400, "不支持的操作类型: " + action);
            }
        }
    }
    
    /**
     * 转换为 VO
     */
    private TaskVO convertToVO(Task task) {
        return taskVoAssembler.toVO(task);
    }
}
