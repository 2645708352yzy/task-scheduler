package com.scheduler.server.repository;

import com.scheduler.core.domain.ScheduleConfig;
import com.scheduler.core.repository.ScheduleConfigRepository;
import com.scheduler.server.repository.mapper.ScheduleConfigMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * ScheduleConfigRepository MyBatis 实现
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class ScheduleConfigRepositoryImpl implements ScheduleConfigRepository {
    
    private final ScheduleConfigMapper scheduleConfigMapper;
    
    @Override
    public ScheduleConfig save(ScheduleConfig config) {
        log.debug("保存任务配置: taskType={}", config.getTaskType());
        scheduleConfigMapper.insert(config);
        return config;
    }
    
    @Override
    public ScheduleConfig findByTaskType(String taskType) {
        log.debug("根据 TaskType 查询配置: taskType={}", taskType);
        return scheduleConfigMapper.findByTaskType(taskType);
    }
    
    @Override
    public List<ScheduleConfig> findAll() {
        log.debug("查询所有配置");
        return scheduleConfigMapper.findAll();
    }
    
    @Override
    public List<ScheduleConfig> findAllEnabled() {
        log.debug("查询所有启用的配置");
        return scheduleConfigMapper.findAllEnabled();
    }
    
    @Override
    public int update(ScheduleConfig config) {
        log.debug("更新任务配置: taskType={}", config.getTaskType());
        return scheduleConfigMapper.update(config);
    }
    
    @Override
    public int delete(String taskType) {
        log.debug("删除任务配置: taskType={}", taskType);
        return scheduleConfigMapper.delete(taskType);
    }
}
