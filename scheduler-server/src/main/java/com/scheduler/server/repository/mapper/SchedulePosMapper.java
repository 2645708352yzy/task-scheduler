package com.scheduler.server.repository.mapper;

import com.scheduler.core.domain.SchedulePos;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * SchedulePos MyBatis Mapper 接口
 */
@Mapper
public interface SchedulePosMapper {
    
    /**
     * 插入游标
     */
    int insert(@Param("pos") SchedulePos pos);
    
    /**
     * 根据 TaskType 查询游标
     */
    SchedulePos findByTaskType(@Param("taskType") String taskType);
    
    /**
     * 更新游标
     */
    int update(@Param("pos") SchedulePos pos);
    
    /**
     * 删除游标
     */
    int delete(@Param("taskType") String taskType);
}
