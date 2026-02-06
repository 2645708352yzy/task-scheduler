package com.scheduler.server.controller;

import com.scheduler.common.vo.ApiResponse;
import com.scheduler.server.service.ConfigCacheService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

/**
 * 缓存管理控制器
 * 
 * 职责：
 * 1. 查看缓存统计信息
 * 2. 手动刷新缓存
 * 3. 预加载配置
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/cache")
public class CacheController {
    
    @Autowired
    private ConfigCacheService configCacheService;
    
    /**
     * 获取缓存统计信息
     * 
     * @return 缓存统计信息
     */
    @GetMapping("/stats")
    public ApiResponse<String> getCacheStats() {
        log.info("查询缓存统计信息");
        
        String stats = configCacheService.getCacheStats();
        
        return ApiResponse.success(stats);
    }
    
    /**
     * 刷新指定配置的缓存
     * 
     * @param taskType 任务类型
     * @return 操作结果
     */
    @PostMapping("/invalidate/{taskType}")
    public ApiResponse<Void> invalidateConfig(@PathVariable String taskType) {
        log.info("手动刷新配置缓存: taskType={}", taskType);
        
        configCacheService.invalidateConfig(taskType);
        
        return ApiResponse.success();
    }
    
    /**
     * 清空所有配置缓存
     * 
     * @return 操作结果
     */
    @PostMapping("/invalidate-all")
    public ApiResponse<Void> invalidateAll() {
        log.info("清空所有配置缓存");
        
        configCacheService.invalidateAll();
        
        return ApiResponse.success();
    }
    
    /**
     * 预加载所有配置到缓存
     * 
     * @return 操作结果
     */
    @PostMapping("/preload")
    public ApiResponse<Void> preloadConfigs() {
        log.info("预加载所有配置到缓存");
        
        configCacheService.preloadAllConfigs();
        
        return ApiResponse.success();
    }
}
