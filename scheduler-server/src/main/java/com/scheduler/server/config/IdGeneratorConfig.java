package com.scheduler.server.config;

import com.scheduler.common.util.TaskIdGenerator;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

/**
 * ID 生成器配置
 * 
 * 负责初始化全局唯一的 ID 生成器
 */
@Slf4j
@Configuration
public class IdGeneratorConfig {

    @Value("${scheduler.id-generator.worker-id:1}")
    private long workerId;

    @Value("${scheduler.id-generator.datacenter-id:1}")
    private long datacenterId;

    @PostConstruct
    public void init() {
        log.info("初始化 ID 生成器: workerId={}, datacenterId={}", workerId, datacenterId);
        TaskIdGenerator.init(workerId, datacenterId);
    }
}
