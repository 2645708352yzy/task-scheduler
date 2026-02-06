package com.scheduler.server.config;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/**
 * MyBatis 配置类
 */
@Configuration
@MapperScan("com.scheduler.server.repository.mapper")
public class MyBatisConfig {
    // MyBatis 配置通过 application.yml 完成
    // 此类主要用于 Mapper 扫描
}
