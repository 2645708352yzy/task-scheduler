package com.scheduler.core.repository;

import com.scheduler.core.domain.SchedulePos;

/**
 * SchedulePos 仓储接口
 * 
 * 定义分表游标数据访问的抽象接口
 */
public interface SchedulePosRepository {
    
    /**
     * 保存游标
     * 
     * @param pos 游标实体
     * @return 保存后的游标（包含生成的ID）
     */
    SchedulePos save(SchedulePos pos);
    
    /**
     * 根据 TaskType 查询游标
     * 
     * @param taskType 任务类型
     * @return 游标实体，不存在返回 null
     */
    SchedulePos findByTaskType(String taskType);
    
    /**
     * 更新游标
     * 
     * @param pos 游标实体
     * @return 更新的行数
     */
    int update(SchedulePos pos);
    
    /**
     * 删除游标
     * 
     * @param taskType 任务类型
     * @return 删除的行数
     */
    int delete(String taskType);
}
