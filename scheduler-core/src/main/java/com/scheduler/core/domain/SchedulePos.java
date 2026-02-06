package com.scheduler.core.domain;

import lombok.Data;

/**
 * 分表游标（领域模型）
 * 
 * 职责：
 * 1. 管理动态分表的读写游标
 * 2. 维护游标约束：begin_pos <= end_pos <= begin_pos + 1
 * 3. 提供游标推进逻辑
 */
@Data
public class SchedulePos {
    
    /**
     * 数据库主键
     */
    private Long id;
    
    /**
     * 任务类型
     */
    private String taskType;
    
    /**
     * 消费游标（最早有存活任务的表）
     * 从此表读取任务
     */
    private Integer beginPos;
    
    /**
     * 写入游标（新任务写入的表）
     * 向此表写入新任务
     */
    private Integer endPos;
    
    /**
     * 创建时间（毫秒）
     */
    private Long createdAt;
    
    /**
     * 更新时间（毫秒）
     */
    private Long updatedAt;
    
    // ========== 领域行为 ==========
    
    /**
     * 创建初始游标
     * 
     * @param taskType 任务类型
     * @return 初始游标实例
     */
    public static SchedulePos createInitial(String taskType) {
        SchedulePos pos = new SchedulePos();
        long now = System.currentTimeMillis();
        
        pos.setTaskType(taskType);
        pos.setBeginPos(1);
        pos.setEndPos(1);
        pos.setCreatedAt(now);
        pos.setUpdatedAt(now);
        
        return pos;
    }
    
    /**
     * 验证游标约束
     * 约束：begin_pos <= end_pos <= begin_pos + 1
     * 
     * @throws IllegalStateException 约束不满足时抛出
     */
    public void validateConstraint() {
        if (beginPos == null || endPos == null) {
            throw new IllegalStateException("游标位置不能为空");
        }
        
        if (beginPos < 1 || endPos < 1) {
            throw new IllegalStateException("游标位置必须大于等于 1");
        }
        
        if (beginPos > endPos) {
            throw new IllegalStateException(
                String.format("beginPos(%d) 不能大于 endPos(%d)", beginPos, endPos));
        }
        
        if (endPos > beginPos + 1) {
            throw new IllegalStateException(
                String.format("endPos(%d) 不能大于 beginPos(%d) + 1", endPos, beginPos));
        }
    }
    
    /**
     * 判断是否处于单表模式
     * 单表模式：begin_pos == end_pos
     * 
     * @return true-单表模式, false-双表模式
     */
    public boolean isSingleTableMode() {
        return beginPos.equals(endPos);
    }
    
    /**
     * 判断是否处于双表模式
     * 双表模式：begin_pos < end_pos
     * 
     * @return true-双表模式, false-单表模式
     */
    public boolean isDualTableMode() {
        return beginPos < endPos;
    }
    
    /**
     * 扩容（创建新表）
     * 将 endPos 推进到 endPos + 1
     */
    public void expand() {
        if (isDualTableMode()) {
            throw new IllegalStateException(
                "当前已处于双表模式，不能再次扩容");
        }
        
        this.endPos = this.endPos + 1;
        this.updatedAt = System.currentTimeMillis();
        
        validateConstraint();
    }
    
    /**
     * 推进消费游标
     * 当 beginPos 表清空后，将 beginPos 推进到 beginPos + 1
     */
    public void advanceBeginPos() {
        if (isSingleTableMode()) {
            throw new IllegalStateException(
                "当前处于单表模式，不能推进 beginPos");
        }
        
        this.beginPos = this.beginPos + 1;
        this.updatedAt = System.currentTimeMillis();
        
        validateConstraint();
    }
    
    /**
     * 获取读取表的分区编号
     * 
     * @return 分区编号
     */
    public int getReadPartition() {
        return beginPos;
    }
    
    /**
     * 获取写入表的分区编号
     * 
     * @return 分区编号
     */
    public int getWritePartition() {
        return endPos;
    }
}
