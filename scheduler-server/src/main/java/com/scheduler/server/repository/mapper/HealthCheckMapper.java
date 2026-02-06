package com.scheduler.server.repository.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/**
 * 健康检查 Mapper
 * 用于验证数据库连接和 MyBatis 配置是否正常
 */
@Mapper
public interface HealthCheckMapper {
    
    /**
     * 测试数据库连接
     * @return 1 表示连接正常
     */
    @Select("SELECT 1")
    int ping();
    
    /**
     * 获取当前时间戳（毫秒）
     * @return 当前时间戳
     */
    @Select("SELECT CAST(UNIX_TIMESTAMP(NOW()) AS BIGINT) * 1000")
    long getCurrentTimestamp();
}
