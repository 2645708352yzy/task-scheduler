package com.scheduler.server.config;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.File;

/**
 * 日志目录初始化器
 * 确保日志目录在应用启动时存在
 */
@Slf4j
@Component
public class LogDirectoryInitializer {

    @Value("${logging.file.name:logs/scheduler-server.log}")
    private String logFilePath;

    @PostConstruct
    public void init() {
        try {
            File logFile = new File(logFilePath);
            File parentDir = logFile.getParentFile();
            if (parentDir != null && !parentDir.exists()) {
                boolean created = parentDir.mkdirs();
                if (created) {
                    log.info("✅ 日志目录创建成功: {}", parentDir.getAbsolutePath());
                }
            }
        } catch (Exception e) {
            log.warn("⚠️ 创建日志目录时发生异常: {}", e.getMessage());
        }
    }
}
