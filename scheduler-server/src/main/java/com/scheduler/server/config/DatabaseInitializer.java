package com.scheduler.server.config;

import com.scheduler.core.domain.ScheduleConfig;
import com.scheduler.server.service.ConfigAppService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

import static com.scheduler.server.service.ConfigAppService.*;

/**
 * 数据库初始化检查器
 * 在应用启动时验证数据库表是否存在，并尝试修复缺失的任务表
 */
@Slf4j
@Component
@Order(1)
@Profile("!test")
public class DatabaseInitializer implements CommandLineRunner {


    private final JdbcTemplate jdbcTemplate;

    @Autowired
    private ConfigAppService configAppService;

    public DatabaseInitializer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(String... args) {
        log.info("开始检查数据库表...");

        try {
            // 检查关键表是否存在
            checkTableExists(CONFIG_TABLE_NAME);
            checkTableExists(POSITION_TABLE_NAME);

            // 模板表-print任务
            checkTableExists(TEMPLATE_TASK_TABLE_NAME);

            log.info("✅ 基础数据库表检查通过");

            // 自动创建/修复缺失的任务表
            log.info("开始检查并修复任务表...");
            try {
                List<ScheduleConfig> configs = configAppService.listAllConfigs();
                log.info("发现 {} 个任务配置：{}", configs.size(), configs.stream().map(ScheduleConfig::getTaskType).toList());

                for (ScheduleConfig config : configs) {
                        configAppService.ensureTaskTables(config.getTaskType());
                }

                log.info("✅ 任务表检查/修复完成");
            } catch (Exception e) {
                log.warn("⚠️ 自动修复任务表时发生异常: {}", e.getMessage());
            }

        } catch (Exception e) {
            log.error("❌ 数据库表检查失败: {}", e.getMessage());
            log.error("请确保已执行数据库初始化脚本或重启应用让Spring Boot自动初始化");
            throw new RuntimeException("数据库初始化失败", e);
        }
    }

    private void checkTableExists(String tableName) {
        String sql = "SELECT COUNT(*) FROM information_schema.tables " +
                "WHERE table_schema = DATABASE() AND table_name = ?";

        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, tableName);

        if (count == 0) {
            throw new RuntimeException("表不存在: " + tableName);
        }

        log.info("✓ 表 {} 存在", tableName);
    }
}
