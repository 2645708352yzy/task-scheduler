package com.scheduler.server.service;

import com.scheduler.common.constant.ErrorCode;
import com.scheduler.common.constant.Priority;
import com.scheduler.common.dto.TaskCreateRequest;
import com.scheduler.common.exception.BaseException;
import com.scheduler.common.util.TaskIdGenerator;
import com.scheduler.core.domain.ScheduleConfig;
import com.scheduler.core.domain.Task;
import com.scheduler.core.domain.TaskContext;
import com.scheduler.core.repository.TaskRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 任务应用服务
 * 职责：
 * 1. 任务创建
 * 2. 任务查询
 * 3. 任务更新
 * 4. 业务逻辑编排
 */
@Slf4j
@Service
public class TaskAppService {
    
    @Autowired
    private TaskRepository taskRepository;
    
    @Autowired
    private TableRouter tableRouter;
    
    @Autowired
    private ConfigCacheService configCacheService;

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;
    
    /**
     * 创建任务
     * 
     * @param request 创建请求
     * @return 任务ID
     */
    @Transactional(rollbackFor = Exception.class)
    public String createTask(TaskCreateRequest request) {
        log.info("开始创建任务: userId={}, taskType={}", request.getUserId(), request.getTaskType());
        
        // 1. 参数验证
        validateCreateRequest(request);
        
        // 2. 查询任务类型配置
        ScheduleConfig config = getScheduleConfig(request.getTaskType());
        
        // 3. 获取写入表的分表位置
        int pos = tableRouter.getWritePos(request.getTaskType());
        
        // 4. 生成任务ID（格式：{snowflakeId}_{taskType}_{pos}）
        String taskId = TaskIdGenerator.generate(request.getTaskType(), pos);
        
        // 5. 获取写入表名
        String tableName = tableRouter.buildTableName(request.getTaskType(), pos);
        
        // 6. 确定重试参数（优先使用自定义参数，否则使用配置默认值）
        int maxRetries = request.getMaxRetries() != null 
            ? request.getMaxRetries() 
            : config.getDefaultMaxRetries();
        
        long retryIntervalMs = request.getExecuteTimeoutSeconds() != null
            ? request.getExecuteTimeoutSeconds() * 1000L
            : config.getDefaultRetryIntervalMs();
        
        // 7. 确定优先级（默认 NORMAL）
        int priority = request.getPriority() != null 
            ? request.getPriority() 
            : Priority.DEFAULT;
        
        // 验证优先级范围
        if (!Priority.isValid(priority)) {
            throw new BaseException(ErrorCode.INVALID_PARAMETER, 
                "优先级必须在 " + Priority.MIN + " 到 " + Priority.MAX + " 之间");
        }
        
        // 8. 构建任务上下文
        TaskContext context = TaskContext.of(
            request.getParams() != null ? request.getParams() : "{}",
            request.getEnv()
        );
        
        // 9. 创建任务领域对象
        Task task = Task.create(
            taskId,
            request.getUserId(),
            request.getTaskType(),
            "",  // 默认初始阶段
            context.toJson(),
            priority,
            maxRetries,
            retryIntervalMs
        );
        
        // 10. 保存任务
        taskRepository.save(task, tableName);

        log.info("任务创建成功: taskId={}, userId={}, taskType={}, tableName={}", 
            taskId, request.getUserId(), request.getTaskType(), tableName);

        applicationEventPublisher.publishEvent(new TaskCreatedEvent(request.getTaskType()));
        
        // 11. 检查并触发分表扩容
        try {
            tableRouter.checkAndExpand(request.getTaskType(), config.getPartitionThreshold());
        } catch (Exception e) {
            // 扩容失败不影响任务创建
            log.error("分表扩容检查失败: taskType={}", request.getTaskType(), e);
        }
        
        return taskId;
    }
    
    /**
     * 验证创建请求参数
     */
    private void validateCreateRequest(TaskCreateRequest request) {
        if (request == null) {
            throw new BaseException(ErrorCode.INVALID_PARAMETER, "请求参数不能为空");
        }
        
        if (request.getUserId() == null || request.getUserId().trim().isEmpty()) {
            throw new BaseException(ErrorCode.INVALID_PARAMETER, "用户ID不能为空");
        }
        
        if (request.getTaskType() == null || request.getTaskType().trim().isEmpty()) {
            throw new BaseException(ErrorCode.INVALID_PARAMETER, "任务类型不能为空");
        }
        
        // 验证自定义重试参数
        if (request.getMaxRetries() != null && (request.getMaxRetries() < 0 || request.getMaxRetries() > 10)) {
            throw new BaseException(ErrorCode.INVALID_PARAMETER, "最大重试次数必须在 0-10 之间");
        }
        
        if (request.getExecuteTimeoutSeconds() != null && request.getExecuteTimeoutSeconds() < 0) {
            throw new BaseException(ErrorCode.INVALID_PARAMETER, "执行超时时间不能为负数");
        }
    }
    
    /**
     * 获取任务类型配置（使用缓存）
     */
    private ScheduleConfig getScheduleConfig(String taskType) {
        ScheduleConfig config = configCacheService.getConfig(taskType);
        
        if (config == null) {
            throw new BaseException(ErrorCode.TASK_TYPE_NOT_FOUND, 
                "任务类型配置不存在: " + taskType);
        }
        
        if (!config.isEnabled()) {
            throw new BaseException(ErrorCode.INVALID_PARAMETER, 
                "任务类型已禁用: " + taskType);
        }
        
        return config;
    }
    
    /**
     * 根据 TaskId 查询任务详情
     * 
     * @param taskId 任务ID
     * @return 任务详情
     */
    public Task getTaskById(String taskId) {
        log.debug("查询任务详情: taskId={}", taskId);
        
        // 1. 参数验证
        if (taskId == null || taskId.trim().isEmpty()) {
            throw new BaseException(ErrorCode.INVALID_PARAMETER, "任务ID不能为空");
        }
        
        if (!TaskIdGenerator.isValid(taskId)) {
            throw new BaseException(ErrorCode.INVALID_PARAMETER, "任务ID格式非法");
        }
        
        // 2. 从 TaskId 中提取 TaskType
        String taskType = TaskIdGenerator.extractTaskType(taskId);
        
        // 3. 从 TaskId 中提取 pos
        try {
            int pos = TaskIdGenerator.extractPos(taskId);
            String tableName = tableRouter.buildTableName(taskType, pos);
            Task task = taskRepository.findByTaskId(taskId, tableName);
            if (task != null) {
                log.debug("任务查询成功: taskId={}, tableName={}", taskId, tableName);
                return task;
            } else {
                log.warn("指定表中未找到任务: taskId={}, tableName={}", taskId, tableName);
            }
        } catch (IllegalArgumentException e) {
            log.warn("解析任务ID失败: taskId={}, error={}", taskId, e.getMessage());
        }
        
        // 4. 未找到任务
        log.warn("任务不存在: taskId={}, taskType={}", taskId, taskType);
        throw new BaseException(ErrorCode.TASK_NOT_FOUND, "任务不存在: " + taskId);
    }
    
    /**
     * 根据 UserId 分页查询任务列表
     * 
     * @param userId 用户ID
     * @param taskType 任务类型
     * @param page 页码（从1开始）
     * @param pageSize 每页大小
     * @return 分页结果
     */
    public com.scheduler.common.vo.PageResult<Task> listTasksByUserId(
            String userId, String taskType, int page, int pageSize) {
        
        log.debug("分页查询任务: userId={}, taskType={}, page={}, pageSize={}", 
            userId, taskType, page, pageSize);
        
        // 1. 参数验证
        if (userId == null || userId.trim().isEmpty()) {
            throw new BaseException(ErrorCode.INVALID_PARAMETER, "用户ID不能为空");
        }
        
        if (taskType == null || taskType.trim().isEmpty()) {
            throw new BaseException(ErrorCode.INVALID_PARAMETER, "任务类型不能为空");
        }
        
        if (page < 1) {
            throw new BaseException(ErrorCode.INVALID_PARAMETER, "页码必须大于0");
        }
        
        if (pageSize < 1 || pageSize > 100) {
            throw new BaseException(ErrorCode.INVALID_PARAMETER, "每页大小必须在1-100之间");
        }
        
        // 2. 获取所有活跃表
        String[] activeTables = tableRouter.getActiveTables(taskType);
        
        // 3. 计算偏移量
        int offset = (page - 1) * pageSize;
        
        // 4. 从所有表中查询（简化实现，实际应该合并排序）
        java.util.List<Task> allTasks = new java.util.ArrayList<>();
        for (String tableName : activeTables) {
            java.util.List<Task> tasks = taskRepository.findByUserId(
                userId, tableName, 0, pageSize * 2);  // 多查询一些
            allTasks.addAll(tasks);
        }
        
        // 5. 按创建时间降序排序
        allTasks.sort((t1, t2) -> Long.compare(t2.getCreatedAt(), t1.getCreatedAt()));
        
        // 6. 分页截取
        int fromIndex = Math.min(offset, allTasks.size());
        int toIndex = Math.min(offset + pageSize, allTasks.size());
        java.util.List<Task> pageData = allTasks.subList(fromIndex, toIndex);
        
        // 7. 构建分页结果
        long total = allTasks.size();  // 简化实现，实际应该统计总数
        
        log.debug("任务查询完成: userId={}, total={}, page={}", userId, total, page);
        
        return com.scheduler.common.vo.PageResult.of(pageData, total, page, pageSize);
    }
    
    /**
     * 更新任务（阶段转换）
     * 
     * @param taskId 任务ID
     * @param nextStage 下一阶段
     * @param newContext 新上下文
     */
    @Transactional(rollbackFor = Exception.class)
    public void transitionTask(String taskId, String nextStage, String newContext) {
        log.info("开始处理任务阶段转换: taskId={}, nextStage={}", taskId, nextStage);
        
        // 1. 查询任务
        Task task = getTaskById(taskId);
        
        // 2. 执行阶段转换
        task.transitionTo(nextStage, newContext);
        
        // 3. 获取表名
        String tableName = getTableName(taskId);
        
        // 4. 更新数据库
        taskRepository.update(task, tableName);
        
        log.info("任务阶段转换成功: taskId={}, nextStage={}", taskId, nextStage);
    }
    
    /**
     * 完成任务
     * 
     * @param taskId 任务ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void completeTask(String taskId) {
        log.info("开始处理任务完成请求: taskId={}", taskId);
        
        // 1. 查询任务
        Task task = getTaskById(taskId);
        
        // 2. 标记完成
        task.complete();
        
        // 3. 获取表名
        String tableName = getTableName(taskId);
        
        // 4. 更新数据库
        taskRepository.update(task, tableName);
        
        log.info("任务状态已更新为完成: taskId={}", taskId);
    }
    
    /**
     * 任务失败
     * 
     * @param taskId 任务ID
     * @param errorMsg 错误信息
     */
    @Transactional(rollbackFor = Exception.class)
    public void failTask(String taskId, String errorMsg) {
        log.info("开始处理任务失败请求: taskId={}, errorMsg={}", taskId, errorMsg);
        
        // 1. 查询任务
        Task task = getTaskById(taskId);
        
        // 2. 标记失败
        task.fail(errorMsg);
        
        // 3. 获取表名
        String tableName = getTableName(taskId);
        
        // 4. 更新数据库
        if (task.canRetry()) {
            taskRepository.updateForRetry(task, tableName);
            log.info("任务失败处理完成，将重试: taskId={}, currentRetry={}", taskId, task.getCurrentRetry());
        } else {
            taskRepository.update(task, tableName);
            log.info("任务失败处理完成，最终失败:  taskId={}", taskId);
        }
    }

    /**
     * 根据 taskId 获取表名
     * 从 taskId 中解析 pos 和 taskType
     */
    private String getTableName(String taskId) {
        int pos = TaskIdGenerator.extractPos(taskId);
        String taskType = TaskIdGenerator.extractTaskType(taskId);
        return tableRouter.buildTableName(taskType, pos);
    }
}
