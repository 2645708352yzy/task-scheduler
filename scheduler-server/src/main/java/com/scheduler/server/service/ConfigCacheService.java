package com.scheduler.server.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.scheduler.core.domain.ScheduleConfig;
import com.scheduler.core.repository.ScheduleConfigRepository;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 配置缓存服务
 * 职责：
 * 1. 缓存 ScheduleConfig 配置，减少数据库查询
 * 2. 配置更新时自动失效缓存
 * 3. 支持配置热更新，立即生效
 */
@Slf4j
@Service
public class ConfigCacheService {
    
    @Autowired
    private ScheduleConfigRepository scheduleConfigRepository;
    
    /**
     * Caffeine 缓存
     * - 最大容量：1000 个配置
     * - 过期时间：5 分钟（防止长期不更新的配置占用内存）
     * - 统计信息：启用缓存命中率统计
     */
    private Cache<String, ScheduleConfig> configCache;
    
    @PostConstruct
    public void init() {
        configCache = Caffeine.newBuilder()
            .maximumSize(1000)
            .expireAfterWrite(5, TimeUnit.MINUTES)
            .recordStats()
            .build();
        
        log.info("配置缓存初始化完成: maxSize=1000, expireAfterWrite=5min");
    }
    
    /**
     * 获取配置（优先从缓存）
     * 
     * @param taskType 任务类型
     * @return 配置对象，不存在返回 null
     */
    public ScheduleConfig getConfig(String taskType) {
        // 1. 从缓存获取
        ScheduleConfig config = configCache.getIfPresent(taskType);
        
        if (config != null) {
            log.debug("从缓存获取配置: taskType={}", taskType);
            return config;
        }
        
        // 2. 缓存未命中，从数据库加载
        log.debug("缓存未命中，从数据库加载配置: taskType={}", taskType);
        config = scheduleConfigRepository.findByTaskType(taskType);
        
        // 3. 加载成功后放入缓存
        if (config != null) {
            configCache.put(taskType, config);
            log.debug("配置已加载到缓存: taskType={}", taskType);
        }
        
        return config;
    }
    
    /**
     * 获取所有启用的配置（不使用缓存）
     * 
     * @return 配置列表
     */
    public List<ScheduleConfig> listEnabledConfigs() {
        return scheduleConfigRepository.findAllEnabled();
    }
    
    /**
     * 刷新配置缓存
     * 配置更新后调用，使缓存失效
     * 
     * @param taskType 任务类型
     */
    public void invalidateConfig(String taskType) {
        configCache.invalidate(taskType);
        log.info("配置缓存已失效: taskType={}", taskType);
    }
    
    /**
     * 清空所有配置缓存
     */
    public void invalidateAll() {
        configCache.invalidateAll();
        log.info("所有配置缓存已清空");
    }
    
    /**
     * 获取缓存统计信息
     * 
     * @return 缓存统计信息字符串
     */
    public String getCacheStats() {
        var stats = configCache.stats();
        return String.format(
            "ConfigCache Stats - hitRate=%.2f%%, hitCount=%d, missCount=%d, loadSuccessCount=%d, evictionCount=%d",
            stats.hitRate() * 100,
            stats.hitCount(),
            stats.missCount(),
            stats.loadSuccessCount(),
            stats.evictionCount()
        );
    }
    
    /**
     * 预加载所有配置到缓存
     * 系统启动时可调用，提升首次查询性能
     */
    public void preloadAllConfigs() {
        log.info("开始预加载所有配置到缓存");
        
        List<ScheduleConfig> allConfigs = scheduleConfigRepository.findAll();
        
        for (ScheduleConfig config : allConfigs) {
            configCache.put(config.getTaskType(), config);
        }
        
        log.info("配置预加载完成: count={}", allConfigs.size());
    }
}
