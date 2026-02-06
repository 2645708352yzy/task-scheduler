package com.scheduler.server.service;

import com.scheduler.core.domain.ScheduleConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 表维护服务
 * 职责：
 * 1. 定时检查是否需要分表扩容
 * 2. 定时推进分表游标（解决 advanceBeginPos 未调用问题）
 */
@Slf4j
@Service
public class TableMaintenanceService {

    @Autowired
    private ConfigAppService configAppService;

    @Autowired
    private TableRouter tableRouter;

    /**
     * 维护所有任务类型的表
     * 每分钟执行一次，启动后延迟10秒执行，避开启动时的表结构检查
     */
    @Scheduled(initialDelay = 10000, fixedDelay = 60000)
    public void maintenanceTables() {
        log.debug("开始执行表维护任务");

        try {
            // 1. 查询所有启用的配置
            List<ScheduleConfig> configs = configAppService.listEnabledConfigs();
            if (configs.isEmpty()) {
                return;
            }

            for (ScheduleConfig config : configs) {
                try {
                    processTableMaintenance(config);
                } catch (Exception e) {
                    log.error("表维护失败: taskType={}", config.getTaskType(), e);
                }
            }

        } catch (Exception e) {
            log.error("表维护任务执行异常", e);
        }
    }

    private void processTableMaintenance(ScheduleConfig config) {
        String taskType = config.getTaskType();

        // 1. 检查扩容
        // 如果配置了 partitionThreshold，则检查是否需要扩容
        if (config.getPartitionThreshold() != null && config.getPartitionThreshold() > 0) {
            tableRouter.checkAndExpand(taskType, config.getPartitionThreshold());
        }

        // 2. 推进游标
        // 尝试推进 beginPos（如果旧表已清空）
        tableRouter.advanceBeginPos(taskType);
    }
}
