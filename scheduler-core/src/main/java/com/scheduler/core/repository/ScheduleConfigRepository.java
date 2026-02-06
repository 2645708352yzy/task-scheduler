package com.scheduler.core.repository;

import com.scheduler.core.domain.ScheduleConfig;

import java.util.List;

/**
 * ScheduleConfig 仓储接口
 * 
 * 定义任务配置数据访问的抽象接口
 */
public interface ScheduleConfigRepository {
    
    /**
     * 保存配置
     * 
     * @param config 配置实体
     * @return 保存后的配置（包含生成的ID）
     */
    ScheduleConfig save(ScheduleConfig config);
    
    /**
     * 根据 TaskType 查询配置
     * 
     * @param taskType 任务类型
     * @return 配置实体，不存在返回 null
     */
    ScheduleConfig findByTaskType(String taskType);
    
    /**
     * 查询所有配置
     * 
     * @return 配置列表
     */
    List<ScheduleConfig> findAll();
    
    /**
     * 查询所有启用的配置
     * 
     * @return 启用的配置列表
     */
    List<ScheduleConfig> findAllEnabled();
    
    /**
     * 更新配置
     * 
     * @param config 配置实体
     * @return 更新的行数
     */
    int update(ScheduleConfig config);
    
    /**
     * 删除配置
     * 
     * @param taskType 任务类型
     * @return 删除的行数
     */
    int delete(String taskType);
}
