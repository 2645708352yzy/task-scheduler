package com.scheduler.server.config;

import com.scheduler.server.repository.mapper.HealthCheckMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * MyBatis 配置测试
 * 
 * 验证：
 * 1. MyBatis 配置是否正确
 * 2. 数据库连接是否正常
 * 3. Mapper 扫描是否生效
 */
@SpringBootTest
@ActiveProfiles("test")
class MyBatisConfigTest {
    
    @Autowired(required = false)
    private HealthCheckMapper healthCheckMapper;
    
    @Test
    void testMyBatisConfigured() {
        // 验证 Mapper 是否被正确注入
        assertThat(healthCheckMapper).isNotNull();
    }
    
    @Test
    void testDatabaseConnection() {
        // 验证数据库连接是否正常
        int result = healthCheckMapper.ping();
        assertThat(result).isEqualTo(1);
    }
    
    @Test
    void testGetCurrentTimestamp() {
        // 验证 SQL 查询是否正常
        long timestamp = healthCheckMapper.getCurrentTimestamp();
        assertThat(timestamp).isGreaterThan(0);
        
        // 验证时间戳是否合理（应该接近当前时间）
        long now = System.currentTimeMillis();
        assertThat(timestamp).isBetween(now - 5000, now + 5000);
    }
}
