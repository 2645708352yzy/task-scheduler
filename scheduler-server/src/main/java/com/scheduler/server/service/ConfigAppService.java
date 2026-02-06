package com.scheduler.server.service;

import com.scheduler.common.constant.ErrorCode;
import com.scheduler.common.exception.BaseException;
import com.scheduler.common.util.TimeUtil;
import com.scheduler.core.domain.ScheduleConfig;
import com.scheduler.core.domain.SchedulePos;
import com.scheduler.core.repository.ScheduleConfigRepository;
import com.scheduler.core.repository.SchedulePosRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 配置管理应用服务
 * 
 * 职责：
 * 1. 创建任务类型配置
 * 2. 更新任务类型配置
 * 3. 查询任务类型配置
 * 4. 管理配置生命周期
 */
@Slf4j
@Service
public class ConfigAppService {
    public static final String CONFIG_TABLE_NAME = "t_schedule_config";
    public static final String POSITION_TABLE_NAME = "t_schedule_pos";
    public static final String TEMPLATE_TASK = "print";
    public static final String TEMPLATE_TASK_TABLE_NAME="t_"+TEMPLATE_TASK+"_task_1";
    
    @Autowired
    private ScheduleConfigRepository scheduleConfigRepository;
    
    @Autowired
    private SchedulePosRepository schedulePosRepository;
    
    @Autowired
    private TableRouter tableRouter;
    
    @Autowired
    private JdbcTemplate jdbcTemplate;
    
    @Autowired
    private ConfigCacheService configCacheService;
    
    /**
     * 创建任务类型配置
     * 同时初始化分表游标和创建第一张任务表
     * 
     * @param config 配置对象
     * @return 创建后的配置
     */
    @Transactional(rollbackFor = Exception.class)
    public ScheduleConfig createConfig(ScheduleConfig config) {
        log.info("开始创建任务类型配置: taskType={}", config.getTaskType());
        
        // 1. 参数验证
        config.validate();
        
        // 2. 检查配置是否已存在
        ScheduleConfig existingConfig = scheduleConfigRepository.findByTaskType(config.getTaskType());
        if (existingConfig != null) {
            throw new BaseException(ErrorCode.INVALID_PARAMETER, 
                "任务类型配置已存在: " + config.getTaskType());
        }
        
        // 3. 设置时间戳
        long now = TimeUtil.currentTimeMillis();
        config.setCreatedAt(now);
        config.setUpdatedAt(now);
        
        // 4. 设置默认启用状态
        if (config.getEnabled() == null) {
            config.setEnabled(1);
        }
        
        // 5. 保存配置
        scheduleConfigRepository.save(config);
        
        log.info("任务类型配置保存成功: taskType={}", config.getTaskType());
        
        // 6. 初始化分表游标
        SchedulePos pos = SchedulePos.createInitial(config.getTaskType());
        schedulePosRepository.save(pos);
        
        log.info("分表游标初始化成功: taskType={}, beginPos={}, endPos={}", 
            config.getTaskType(), pos.getBeginPos(), pos.getEndPos());
        
        // 7. 创建第一张 任务表
        try {
            String firstTableName = tableRouter.buildTableName(config.getTaskType(), 1);
            createTaskTable(firstTableName);
            log.info("任务表创建成功: tableName={}", firstTableName);
        } catch (Exception e) {
            log.error("创建任务表失败: taskType={}", config.getTaskType(), e);
            throw new BaseException(ErrorCode.DATABASE_ERROR.getCode(), 
                "创建任务表失败: " + e.getMessage(), e);
        }
        
        log.info("任务类型配置创建完成: taskType={}", config.getTaskType());
        
        return config;
    }
    
    /**
     * 更新任务类型配置
     * 
     * @param config 配置对象
     * @return 更新后的配置
     */
    @Transactional(rollbackFor = Exception.class)
    public ScheduleConfig updateConfig(ScheduleConfig config) {
        log.info("开始更新任务类型配置: taskType={}", config.getTaskType());
        
        // 1. 参数验证

        config.validate();
        
        // 2. 检查配置是否存在
        ScheduleConfig existingConfig = scheduleConfigRepository.findByTaskType(config.getTaskType());
        if (existingConfig == null) {
            throw new BaseException(ErrorCode.CONFIG_NOT_FOUND, 
                "任务类型配置不存在: " + config.getTaskType());
        }
        
        // 3. 更新时间戳
        config.setUpdatedAt(TimeUtil.currentTimeMillis());
        
        // 4. 保留创建时间
        config.setCreatedAt(existingConfig.getCreatedAt());
        
        // 5. 更新配置
        int rows = scheduleConfigRepository.update(config);
        
        if (rows == 0) {
            throw new BaseException(ErrorCode.DATABASE_ERROR, "更新配置失败");
        }
        
        // 6. 使缓存失效，确保配置热更新立即生效
        configCacheService.invalidateConfig(config.getTaskType());
        
        log.info("任务类型配置更新成功: taskType={}", config.getTaskType());
        
        return config;
    }
    
    /**
     * 查询任务类型配置（使用缓存）
     * 
     * @param taskType 任务类型
     * @return 配置对象，不存在返回 null
     */
    public ScheduleConfig getConfig(String taskType) {
        log.debug("查询任务类型配置: taskType={}", taskType);
        
        // 1. 参数验证
        if (taskType == null || taskType.trim().isEmpty()) {
            throw new BaseException(ErrorCode.INVALID_PARAMETER, "任务类型不能为空");
        }
        
        // 2. 从缓存查询配置
        ScheduleConfig config = configCacheService.getConfig(taskType);
        
        if (config == null) {
            log.debug("任务类型配置不存在: taskType={}", taskType);
        } else {
            log.debug("任务类型配置查询成功: taskType={}", taskType);
        }
        
        return config;
    }
    
    /**
     * 查询所有任务类型配置
     * 
     * @return 配置列表
     */
    public List<ScheduleConfig> listAllConfigs() {
        log.debug("查询所有任务类型配置");
        
        List<ScheduleConfig> configs = scheduleConfigRepository.findAll();
        
        log.debug("查询所有任务类型配置完成: count={}", configs.size());
        
        return configs;
    }
    
    /**
     * 查询所有启用的任务类型配置（不使用缓存）
     * 
     * @return 配置列表
     */
    public List<ScheduleConfig> listEnabledConfigs() {
        log.debug("查询所有启用的任务类型配置");
        
        List<ScheduleConfig> configs = configCacheService.listEnabledConfigs();
        
        log.debug("查询所有启用的任务类型配置完成: count={}", configs.size());
        
        return configs;
    }
    
    /**
     * 启用任务类型
     * 
     * @param taskType 任务类型
     */
    @Transactional(rollbackFor = Exception.class)
    public void enableConfig(String taskType) {
        log.info("启用任务类型: taskType={}", taskType);
        
        ScheduleConfig config = getConfig(taskType);
        if (config == null) {
            throw new BaseException(ErrorCode.CONFIG_NOT_FOUND, 
                "任务类型配置不存在: " + taskType);
        }
        
        config.enable();
        scheduleConfigRepository.update(config);
        
        // 使缓存失效
        configCacheService.invalidateConfig(taskType);
        
        log.info("任务类型启用成功: taskType={}", taskType);
    }
    
    /**
     * 禁用任务类型
     * 
     * @param taskType 任务类型
     */
    @Transactional(rollbackFor = Exception.class)
    public void disableConfig(String taskType) {
        log.info("禁用任务类型: taskType={}", taskType);
        
        ScheduleConfig config = getConfig(taskType);
        if (config == null) {
            throw new BaseException(ErrorCode.CONFIG_NOT_FOUND, 
                "任务类型配置不存在: " + taskType);
        }
        
        config.disable();
        scheduleConfigRepository.update(config);
        
        // 使缓存失效
        configCacheService.invalidateConfig(taskType);
        
        log.info("任务类型禁用成功: taskType={}", taskType);
    }
    
    /**
     * 删除任务类型配置
     * 
     * @param taskType 任务类型
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteConfig(String taskType) {
        log.info("删除任务类型配置: taskType={}", taskType);
        
        // 1. 参数验证
        if (taskType == null || taskType.trim().isEmpty()) {
            throw new BaseException(ErrorCode.INVALID_PARAMETER, "任务类型不能为空");
        }
        
        // 2. 检查配置是否存在
        ScheduleConfig config = scheduleConfigRepository.findByTaskType(taskType);
        if (config == null) {
            throw new BaseException(ErrorCode.CONFIG_NOT_FOUND, 
                "任务类型配置不存在: " + taskType);
        }
        
        // 3. 删除配置
        scheduleConfigRepository.delete(taskType);
        
        // 4. 删除游标
        schedulePosRepository.delete(taskType);
        
        // 5. 使缓存失效
        configCacheService.invalidateConfig(taskType);
        
        log.info("任务类型配置删除成功: taskType={}", taskType);
    }
    
    /**
     * 确保任务类型的表存在
     * 
     * @param taskType 任务类型
     */
    @Transactional(rollbackFor = Exception.class)
    public void ensureTaskTables(String taskType) {
        log.info("检查任务表: taskType={}", taskType);
        
        try {
            // 获取所有活跃表
            String[] activeTables = tableRouter.getActiveTables(taskType);
            
            for (String tableName : activeTables) {
                createTaskTable(tableName);
            }
        } catch (Exception e) {
            log.error("检查/创建任务表失败: taskType={}", taskType, e);
            // 不抛出异常，避免影响其他任务类型的检查
        }
    }

    /**
     * 创建任务表
     * 
     * @param tableName 表名
     */
    public void createTaskTable(String tableName) {
        // 使用 PrintTask 的表作为模板表
        String templateTable = TEMPLATE_TASK_TABLE_NAME;
        
        // 1. 验证表名格式，防止SQL注入
        if (!isValidTableName(tableName) || !isValidTableName(templateTable)) {
            throw new IllegalArgumentException("Invalid table name: " + tableName);
        }
        
        // 2. 尝试使用 LIKE 语法创建（最快）
        // 如果目标表名和模板表名相同，则跳过创建
        if (!tableName.equals(templateTable)) {
            String sqlLike = String.format(
                "CREATE TABLE IF NOT EXISTS `%s` LIKE `%s`",
                tableName, templateTable);

            try {
                jdbcTemplate.execute(sqlLike);
            } catch (Exception e) {
                log.warn("基于模板表创建失败: {}", e.getMessage());
            }
        } else {
            log.debug("目标表与模板表相同，跳过创建: {}", tableName);
        }
    }
    
    /**
     * 验证表名是否合法，防止SQL注入
     * 
     * @param tableName 表名
     * @return 是否合法
     */
    private boolean isValidTableName(String tableName) {
        if (tableName == null || tableName.trim().isEmpty()) {
            return false;
        }
        
        // 表名只能包含字母、数字、下划线和连字符
        return tableName.matches("^[a-zA-Z0-9_-]+$");
    }
}
