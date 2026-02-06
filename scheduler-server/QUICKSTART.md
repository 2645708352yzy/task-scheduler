# TaskScheduler Server 快速启动指南

## 前置条件

1. **Java 21+**
2. **MySQL 8.0+**
3. **Redis 6.0+**
4. **Maven 3.6+**

## 启动步骤

### 1. 初始化数据库

```bash
# 创建数据库
mysql -u root -p -e "CREATE DATABASE IF NOT EXISTS task_scheduler CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"

# 执行建表脚本
mysql -u root -p task_scheduler < src/main/resources/sql/schema.sql

# 插入初始数据
mysql -u root -p task_scheduler < src/main/resources/sql/data.sql
```

### 2. 配置数据库连接

编辑 `src/main/resources/application.yml`：

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/task_scheduler?serverTimezone=GMT%2B8&useSSL=false
    username: root
    password: your_password  # 修改为你的密码
```

### 3. 启动 Redis

```bash
# 使用 Docker 启动 Redis
docker run -d --name redis -p 6379:6379 redis:latest

# 或使用本地 Redis
redis-server
```

### 4. 编译项目

```bash
# 在项目根目录执行
mvn clean install -DskipTests
```

### 5. 启动 Server

```bash
# 方式1：使用 Maven
cd scheduler-server
mvn spring-boot:run

# 方式2：使用 JAR
java -jar target/scheduler-server-1.0.0.jar
```

### 6. 验证启动

访问以下地址验证服务是否正常：

- **健康检查**: http://localhost:8080/actuator/health
- **Druid 监控**: http://localhost:8080/druid/index.html (admin/admin)
- **应用信息**: http://localhost:8080/actuator/info

## 配置说明

### 数据库连接池（Druid）

```yaml
spring:
  datasource:
    druid:
      initial-size: 5        # 初始连接数
      min-idle: 5            # 最小空闲连接
      max-active: 20         # 最大活跃连接
      max-wait: 60000        # 获取连接最大等待时间(ms)
```

### MyBatis 配置

```yaml
mybatis:
  mapper-locations: classpath:mappers/**/*.xml  # Mapper XML 位置
  type-aliases-package: com.scheduler.core.domain  # 实体类包
  configuration:
    map-underscore-to-camel-case: true  # 驼峰命名转换
```

### Redis 配置

```yaml
spring:
  data:
    redis:
      host: localhost
      port: 6379
      password:              # 如果有密码，在这里配置
      database: 0
```

## 测试

### 运行单元测试

```bash
mvn test
```

### 测试数据库连接

```bash
# 运行 MyBatis 配置测试
mvn test -Dtest=MyBatisConfigTest
```

## 常见问题

### 1. 数据库连接失败

**错误**: `Communications link failure`

**解决**:
- 检查 MySQL 是否启动
- 检查连接地址、端口、用户名、密码
- 检查防火墙设置

### 2. Redis 连接失败

**错误**: `Unable to connect to Redis`

**解决**:
- 检查 Redis 是否启动
- 检查 Redis 配置（host、port、password）
- 如果不需要 Redis，可以暂时注释掉 Redisson 配置

### 3. Mapper 扫描失败

**错误**: `Invalid bound statement (not found)`

**解决**:
- 检查 Mapper 接口和 XML 文件的命名空间是否一致
- 检查 `mybatis.mapper-locations` 配置是否正确
- 确保 XML 文件在 `resources/mappers` 目录下

### 4. 端口被占用

**错误**: `Port 8080 was already in use`

**解决**:
```yaml
server:
  port: 8081  # 修改为其他端口
```

## 下一步

- 查看 [API 文档](../docs/API.md)
- 了解 [架构设计](../.kiro/specs/task-scheduler/design.md)
- 阅读 [开发指南](../docs/DEVELOPMENT.md)
