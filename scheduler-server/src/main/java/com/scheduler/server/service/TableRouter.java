package com.scheduler.server.service;

import com.scheduler.common.exception.TableRouteException;
import com.scheduler.core.domain.SchedulePos;
import com.scheduler.core.repository.SchedulePosRepository;
import com.scheduler.core.repository.TaskRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 分表路由器
 * 职责：
 * 1. 管理动态分表的读写路由
 * 2. 检查并触发分表扩容
 * 3. 推进消费游标
 * 4. 构建表名
 */
@Slf4j
@Service
public class TableRouter {
    
    @Autowired
    private SchedulePosRepository schedulePosRepository;
    
    @Autowired
    private TaskRepository taskRepository;
    
    @Autowired
    private JdbcTemplate jdbcTemplate;
    
    /**
     * 获取写入表名
     * 新任务写入到 endPos 表
     * 
     * @param taskType 任务类型
     * @return 表名
     */
    public String getWriteTable(String taskType) {
        SchedulePos pos = getSchedulePos(taskType);
        return buildTableName(taskType, pos.getWritePartition());
    }

    /**
     * 获取写入表的分表位置
     * 
     * @param taskType 任务类型
     * @return 分表位置
     */
    public int getWritePos(String taskType) {
        SchedulePos pos = getSchedulePos(taskType);
        return pos.getWritePartition();
    }
    
    /**
     * 获取消费表名
     * 从 beginPos 表读取任务
     * 
     * @param taskType 任务类型
     * @return 表名
     */
    public String getReadTable(String taskType) {
        SchedulePos pos = getSchedulePos(taskType);
        return buildTableName(taskType, pos.getReadPartition());
    }
    
    /**
     * 获取所有活跃表名
     * 包括 beginPos 和 endPos 表
     * 
     * @param taskType 任务类型
     * @return 表名数组
     */
    public String[] getActiveTables(String taskType) {
        SchedulePos pos = getSchedulePos(taskType);
        
        if (pos.isSingleTableMode()) {
            // 单表模式：只有一张表
            return new String[]{buildTableName(taskType, pos.getBeginPos())};
        } else {
            // 双表模式：两张表
            return new String[]{
                buildTableName(taskType, pos.getBeginPos()),
                buildTableName(taskType, pos.getEndPos())
            };
        }
    }
    
    /**
     * 构建表名
     * 格式：t_{taskType}_task_{partition}
     * 示例：FileProcessor -> t_fileprocessor_task_1
     * 
     * @param taskType 任务类型
     * @param partition 分区编号
     * @return 表名
     */
    public String buildTableName(String taskType, int partition) {
        // 将 taskType 转换为小写，并替换特殊字符为下划线
        String normalizedType = taskType.toLowerCase()
            .replaceAll("[^a-z0-9_]", "_");
        
        return String.format("t_%s_task_%d", normalizedType, partition);
    }
    
    /**
     * 检查并触发分表扩容
     * 
     * @param taskType 任务类型
     * @param threshold 分表阈值
     */
    @Transactional(rollbackFor = Exception.class)
    public void checkAndExpand(String taskType, int threshold) {
        SchedulePos pos = getSchedulePos(taskType);
        
        // 只有单表模式才能扩容
        if (!pos.isSingleTableMode()) {
            log.debug("任务类型 {} 已处于双表模式，跳过扩容检查", taskType);
            return;
        }
        
        // 检查当前表行数
        String currentTable = buildTableName(taskType, pos.getEndPos());
        long rowCount = taskRepository.countTotalRows(currentTable);
        
        log.debug("任务类型 {} 当前表 {} 行数: {}, 阈值: {}", 
            taskType, currentTable, rowCount, threshold);
        
        // 如果超过阈值，触发扩容
        if (rowCount >= threshold) {
            expandTable(taskType, pos);
        }
    }
    
    /**
     * 扩容分表
     * 创建新表并更新游标
     * 
     * @param taskType 任务类型
     * @param pos 当前游标
     */
    private void expandTable(String taskType, SchedulePos pos) {
        try {
            // 计算新表编号
            int newPartition = pos.getEndPos() + 1;
            String newTableName = buildTableName(taskType, newPartition);
            
            log.info("开始扩容任务类型 {} 的分表，创建新表: {}", taskType, newTableName);
            
            // 创建新表（复制表结构）
            String sourceTable = buildTableName(taskType, pos.getEndPos());
            createTableLike(newTableName, sourceTable);
            
            // 更新游标
            pos.expand();
            schedulePosRepository.update(pos);
            
            log.info("任务类型 {} 分表扩容成功，新表: {}, 游标更新为 beginPos={}, endPos={}", 
                taskType, newTableName, pos.getBeginPos(), pos.getEndPos());
            
        } catch (Exception e) {
            log.error("任务类型 {} 分表扩容失败", taskType, e);
            throw new TableRouteException(
                "分表扩容失败: " + e.getMessage(), 
                e);
        }
    }
    
    /**
     * 推进消费游标
     * 当 beginPos 表清空后，将 beginPos 推进到 beginPos + 1
     * 
     * @param taskType 任务类型
     */
    @Transactional(rollbackFor = Exception.class)
    public void advanceBeginPos(String taskType) {
        SchedulePos pos = getSchedulePos(taskType);
        
        // 只有双表模式才能推进
        if (!pos.isDualTableMode()) {
            log.debug("任务类型 {} 处于单表模式，无需推进游标", taskType);
            return;
        }
        
        // 检查 beginPos 表是否清空
        String beginTable = buildTableName(taskType, pos.getBeginPos());
        long aliveCount = taskRepository.countAliveTasks(beginTable);
        
        log.debug("任务类型 {} beginPos 表 {} 存活任务数: {}", 
            taskType, beginTable, aliveCount);
        
        // 如果存活任务数为 0，推进游标
        if (aliveCount == 0) {
            log.info("任务类型 {} beginPos 表 {} 已清空，推进游标", taskType, beginTable);
            
            pos.advanceBeginPos();
            schedulePosRepository.update(pos);
            
            log.info("任务类型 {} 游标推进成功，新游标 beginPos={}, endPos={}", 
                taskType, pos.getBeginPos(), pos.getEndPos());
        }
    }
    
    /**
     * 创建表（复制表结构）
     * 
     * @param newTableName 新表名
     * @param sourceTableName 源表名
     */
    private void createTableLike(String newTableName, String sourceTableName) {
        String sql = String.format("CREATE TABLE IF NOT EXISTS `%s` LIKE `%s`", 
            newTableName, sourceTableName);
        
        try {
            jdbcTemplate.execute(sql);
            log.info("创建表成功: {}", newTableName);
        } catch (Exception e) {
            log.error("创建表失败: {}, SQL: {}", newTableName, sql, e);
            throw new TableRouteException(
                "创建表失败: " + e.getMessage(), 
                e);
        }
    }
    
    /**
     * 获取游标（带缓存）
     * 
     * @param taskType 任务类型
     * @return 游标实例
     */
    private SchedulePos getSchedulePos(String taskType) {
        SchedulePos pos = schedulePosRepository.findByTaskType(taskType);
        
        if (pos == null) {
            throw new TableRouteException(
                "任务类型 " + taskType + " 的游标不存在");
        }
        
        // 验证游标约束
        pos.validateConstraint();
        
        return pos;
    }
}
