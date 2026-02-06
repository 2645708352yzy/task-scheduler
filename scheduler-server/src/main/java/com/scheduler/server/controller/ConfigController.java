package com.scheduler.server.controller;

import com.scheduler.common.constant.ErrorCode;
import com.scheduler.common.exception.BaseException;
import com.scheduler.common.vo.ApiResponse;
import com.scheduler.core.domain.ScheduleConfig;
import com.scheduler.server.service.ConfigAppService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 配置管理控制器
 * 
 * 提供任务类型配置的 CRUD 接口
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/configs")
public class ConfigController {
    
    @Autowired
    private ConfigAppService configAppService;
    
    /**
     * 获取所有配置
     * 
     * GET /api/v1/configs
     * 
     * @return 配置列表
     */
    @GetMapping
    public ApiResponse<List<ScheduleConfig>> getAllConfigs() {
        log.info("获取所有任务类型配置");
        
        try {
            List<ScheduleConfig> configs = configAppService.listAllConfigs();
            return ApiResponse.success(configs);
        } catch (Exception e) {
            log.error("获取所有任务类型配置失败", e);
            return ApiResponse.error(ErrorCode.UNKNOWN_ERROR, e.getMessage());
        }
    }
    
    /**
     * 获取指定任务类型的配置
     * 
     * GET /api/v1/configs/{taskType}
     * 
     * @param taskType 任务类型
     * @return 配置对象
     */
    @GetMapping("/{taskType}")
    public ApiResponse<ScheduleConfig> getConfig(@PathVariable String taskType) {
        log.info("获取任务类型配置: taskType={}", taskType);
        
        try {
            ScheduleConfig config = configAppService.getConfig(taskType);
            
            if (config == null) {
                return ApiResponse.error(ErrorCode.CONFIG_NOT_FOUND, 
                    "任务类型配置不存在: " + taskType);
            }
            
            return ApiResponse.success(config);
        } catch (BaseException e) {
            log.error("获取任务类型配置失败: taskType={}", taskType, e);
            return ApiResponse.error(e.getCode(), e.getMessage());
        } catch (Exception e) {
            log.error("获取任务类型配置失败: taskType={}", taskType, e);
            return ApiResponse.error(ErrorCode.UNKNOWN_ERROR, e.getMessage());
        }
    }
    
    /**
     * 创建任务类型配置
     * 
     * POST /api/v1/configs
     * 
     * @param config 配置对象
     * @return 创建后的配置
     */
    @PostMapping
    public ApiResponse<ScheduleConfig> createConfig(@RequestBody ScheduleConfig config) {
        log.info("创建任务类型配置: taskType={}", config != null ? config.getTaskType() : null);
        
        try {
            ScheduleConfig createdConfig = configAppService.createConfig(config);
            return ApiResponse.success(createdConfig);
        } catch (BaseException e) {
            log.error("创建任务类型配置失败", e);
            return ApiResponse.error(e.getCode(), e.getMessage());
        } catch (Exception e) {
            log.error("创建任务类型配置失败", e);
            return ApiResponse.error(ErrorCode.UNKNOWN_ERROR, e.getMessage());
        }
    }
    
    /**
     * 更新任务类型配置
     * 
     * PUT /api/v1/configs/{taskType}
     * 
     * @param taskType 任务类型
     * @param config 配置对象
     * @return 更新后的配置
     */
    @PutMapping("/{taskType}")
    public ApiResponse<ScheduleConfig> updateConfig(
            @PathVariable String taskType,
            @RequestBody ScheduleConfig config) {
        
        log.info("更新任务类型配置: taskType={}, newConfig={}", taskType, config);
        
        try {
            // 确保 taskType 一致
            config.setTaskType(taskType);
            
            ScheduleConfig updatedConfig = configAppService.updateConfig(config);
            return ApiResponse.success(updatedConfig);
        } catch (BaseException e) {
            log.error("更新任务类型配置失败: taskType={}", taskType, e);
            return ApiResponse.error(e.getCode(), e.getMessage());
        } catch (Exception e) {
            log.error("更新任务类型配置失败: taskType={}", taskType, e);
            return ApiResponse.error(ErrorCode.UNKNOWN_ERROR, e.getMessage());
        }
    }
    
    /**
     * 启用任务类型
     * 
     * PUT /api/v1/configs/{taskType}/enable
     * 
     * @param taskType 任务类型
     * @return 成功响应
     */
    @PutMapping("/{taskType}/enable")
    public ApiResponse<Void> enableConfig(@PathVariable String taskType) {
        log.info("启用任务类型: taskType={}", taskType);
        
        try {
            configAppService.enableConfig(taskType);
            return ApiResponse.success(null);
        } catch (BaseException e) {
            log.error("启用任务类型失败: taskType={}", taskType, e);
            return ApiResponse.error(e.getCode(), e.getMessage());
        } catch (Exception e) {
            log.error("启用任务类型失败: taskType={}", taskType, e);
            return ApiResponse.error(ErrorCode.UNKNOWN_ERROR, e.getMessage());
        }
    }
    
    /**
     * 禁用任务类型
     * 
     * PUT /api/v1/configs/{taskType}/disable
     * 
     * @param taskType 任务类型
     * @return 成功响应
     */
    @PutMapping("/{taskType}/disable")
    public ApiResponse<Void> disableConfig(@PathVariable String taskType) {
        log.info("禁用任务类型: taskType={}", taskType);
        
        try {
            configAppService.disableConfig(taskType);
            return ApiResponse.success(null);
        } catch (BaseException e) {
            log.error("禁用任务类型失败: taskType={}", taskType, e);
            return ApiResponse.error(e.getCode(), e.getMessage());
        } catch (Exception e) {
            log.error("禁用任务类型失败: taskType={}", taskType, e);
            return ApiResponse.error(ErrorCode.UNKNOWN_ERROR, e.getMessage());
        }
    }
    
    /**
     * 删除任务类型配置
     * 
     * DELETE /api/v1/configs/{taskType}
     * 
     * @param taskType 任务类型
     * @return 成功响应
     */
    @DeleteMapping("/{taskType}")
    public ApiResponse<Void> deleteConfig(@PathVariable String taskType) {
        log.info("删除任务类型配置: taskType={}", taskType);
        
        try {
            configAppService.deleteConfig(taskType);
            return ApiResponse.success(null);
        } catch (BaseException e) {
            log.error("删除任务类型配置失败: taskType={}", taskType, e);
            return ApiResponse.error(e.getCode(), e.getMessage());
        } catch (Exception e) {
            log.error("删除任务类型配置失败: taskType={}", taskType, e);
            return ApiResponse.error(ErrorCode.UNKNOWN_ERROR, e.getMessage());
        }
    }
}
