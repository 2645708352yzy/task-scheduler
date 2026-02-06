package com.scheduler.server.repository;

import com.scheduler.core.domain.SchedulePos;
import com.scheduler.core.repository.SchedulePosRepository;
import com.scheduler.server.repository.mapper.SchedulePosMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;

/**
 * SchedulePosRepository MyBatis 实现
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class SchedulePosRepositoryImpl implements SchedulePosRepository {
    
    private final SchedulePosMapper schedulePosMapper;
    
    @Override
    public SchedulePos save(SchedulePos pos) {
        log.debug("保存分表游标: taskType={}, beginPos={}, endPos={}", 
            pos.getTaskType(), pos.getBeginPos(), pos.getEndPos());
        schedulePosMapper.insert(pos);
        return pos;
    }
    
    @Override
    public SchedulePos findByTaskType(String taskType) {
        log.debug("根据 TaskType 查询游标: taskType={}", taskType);
        return schedulePosMapper.findByTaskType(taskType);
    }
    
    @Override
    public int update(SchedulePos pos) {
        log.debug("更新分表游标: taskType={}, beginPos={}, endPos={}", 
            pos.getTaskType(), pos.getBeginPos(), pos.getEndPos());
        return schedulePosMapper.update(pos);
    }
    
    @Override
    public int delete(String taskType) {
        log.debug("删除分表游标: taskType={}", taskType);
        return schedulePosMapper.delete(taskType);
    }
}
