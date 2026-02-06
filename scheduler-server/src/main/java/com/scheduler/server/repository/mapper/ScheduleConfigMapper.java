package com.scheduler.server.repository.mapper;

import com.scheduler.core.domain.ScheduleConfig;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * ScheduleConfig MyBatis Mapper 接口
 */
@Mapper
public interface ScheduleConfigMapper {
    
    /**
     * 插入配置
     */
    int insert(@Param("config") ScheduleConfig config);
    
    /**
     * 根据 TaskType 查询配置
     */
    ScheduleConfig findByTaskType(@Param("taskType") String taskType);
    
    /**
     * 查询所有配置
     */
    List<ScheduleConfig> findAll();
    
    /**
     * 查询所有启用的配置
     */
    List<ScheduleConfig> findAllEnabled();
    
    /**
     * 更新配置
     */
    int update(@Param("config") ScheduleConfig config);
    
    /**
     * 删除配置
     */
    int delete(@Param("taskType") String taskType);
}
