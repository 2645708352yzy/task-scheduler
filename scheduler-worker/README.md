# TaskScheduler Worker

Worker 是任务调度系统的执行节点，负责从 Server 拉取任务并执行。

## 快速开始

### 1. 配置 Worker

复制 `src/main/resources/application-example.yml` 为 `application.yml`，并修改以下配置：

```yaml
worker:
  # Worker 唯一标识（每个 Worker 实例必须不同）
  executor-id: worker-001
  
  # 任务类型（该 Worker 处理的任务类型）
  task-type: FileProcessor
  
  # Handler 类名
  handler-class: com.scheduler.worker.handler.example.FileProcessorHandler
  
  # Server 地址
  server:
    url: http://localhost:8080
```

### 2. 启动 Worker

```bash
# 使用 Maven 启动
mvn spring-boot:run

# 或者打包后启动
mvn clean package
java -jar target/scheduler-worker-1.0.0.jar
```

### 3. 指定配置文件

```bash
# 使用开发环境配置
java -jar target/scheduler-worker-1.0.0.jar --spring.profiles.active=dev

# 使用生产环境配置
java -jar target/scheduler-worker-1.0.0.jar --spring.profiles.active=prod
```

### 4. 通过环境变量配置

```bash
# 设置环境变量
export WORKER_EXECUTOR_ID=worker-prod-001
export WORKER_TASK_TYPE=FileProcessor
export SERVER_URL=http://task-scheduler-server:8080

# 启动
java -jar target/scheduler-worker-1.0.0.jar --spring.profiles.active=prod
```

## 配置说明

### 核心配置

| 配置项 | 说明 | 默认值 | 必填 |
|--------|------|--------|------|
| `worker.executor-id` | Worker 唯一标识 | - | 是 |
| `worker.task-type` | 任务类型 | - | 是 |
| `worker.handler-class` | Handler 类名 | - | 是 |
| `worker.server.url` | Server 地址 | - | 是 |

### 性能配置

| 配置项 | 说明 | 默认值 | 建议值 |
|--------|------|--------|--------|
| `worker.poll-interval-ms` | 拉取任务间隔（毫秒） | 5000 | 3000-10000 |
| `worker.max-concurrent-tasks` | 最大并发任务数 | 10 | 根据机器性能调整 |
| `worker.batch-size` | 每次拉取任务数量 | 10 | ≤ max-concurrent-tasks |

### 连接配置

| 配置项 | 说明 | 默认值 |
|--------|------|--------|
| `worker.server.connect-timeout-ms` | 连接超时 | 5000 |
| `worker.server.read-timeout-ms` | 读取超时 | 30000 |
| `worker.server.write-timeout-ms` | 写入超时 | 30000 |
| `worker.server.max-idle-connections` | 最大空闲连接数 | 10 |
| `worker.server.keep-alive-duration-ms` | 连接保活时间 | 300000 |

## 部署架构

### 单任务类型多 Worker

```
Server
  ↓
  ├─ Worker-A1 (FileProcessor)
  ├─ Worker-A2 (FileProcessor)
  └─ Worker-A3 (FileProcessor)
```

配置示例：
```yaml
# Worker-A1
worker:
  executor-id: worker-a1
  task-type: FileProcessor

# Worker-A2
worker:
  executor-id: worker-a2
  task-type: FileProcessor

# Worker-A3
worker:
  executor-id: worker-a3
  task-type: FileProcessor
```

### 多任务类型多 Worker

```
Server
  ↓
  ├─ Worker-A1 (FileProcessor)
  ├─ Worker-A2 (FileProcessor)
  ├─ Worker-B1 (ImageProcessor)
  ├─ Worker-B2 (ImageProcessor)
  └─ Worker-C1 (EmailSender)
```

## 自定义 TaskHandler

### 1. 创建 Handler 类

```java
@Slf4j
@Component
public class MyTaskHandler implements TaskHandler<Map<String, Object>> {
    
    @Override
    public TaskResult<Map<String, Object>> handleProcess(TaskVO task) throws Exception {
        // 实现任务处理逻辑
        String stage = task.getCurrentStage();
        
        // 处理当前阶段
        Map<String, Object> result = processStage(stage, task);
        
        // 判断是否有下一阶段
        if (hasNextStage(stage)) {
            // 返回下一阶段
            return TaskResult.next(result, NextStage.of("nextStage", context));
        } else {
            // 任务完成
            return TaskResult.success(result);
        }
    }
    
    @Override
    public void handleFinish(TaskVO task) {
        // 任务成功完成后的回调
        log.info("任务完成: taskId={}", task.getTaskId());
    }
    
    @Override
    public void handleError(TaskVO task, String errorMsg) {
        // 任务失败后的回调
        log.error("任务失败: taskId={}, error={}", task.getTaskId(), errorMsg);
    }
}
```

### 2. 配置 Handler

```yaml
worker:
  handler-class: com.mycompany.handler.MyTaskHandler
```

## 监控

Worker 提供以下监控接口（端口 8081）：

- `GET /actuator/health` - 健康检查
- `GET /actuator/info` - 应用信息
- `GET /actuator/metrics` - 性能指标

## 日志

日志文件位置：`logs/worker-{executor-id}.log`

日志级别配置：
```yaml
logging:
  level:
    root: INFO
    com.scheduler.worker: DEBUG
```

## 优雅关闭

Worker 支持优雅关闭，会等待正在执行的任务完成（最多 60 秒）：

```bash
# 发送 SIGTERM 信号
kill -15 <pid>

# 或使用 Spring Boot Actuator
curl -X POST http://localhost:8081/actuator/shutdown
```

## 故障排查

### Worker 无法连接 Server

检查配置：
```yaml
worker:
  server:
    url: http://localhost:8080  # 确保地址正确
```

检查网络：
```bash
curl http://localhost:8080/actuator/health
```

### Worker 无法拉取任务

1. 检查任务类型配置是否正确
2. 检查 Server 是否有该类型的待处理任务
3. 检查 Worker 日志中的错误信息

### 任务执行失败

1. 查看 Worker 日志中的异常堆栈
2. 检查 Handler 实现是否正确
3. 检查任务上下文数据是否完整

## 性能调优

### CPU 密集型任务

```yaml
worker:
  max-concurrent-tasks: 8  # 设置为 CPU 核心数
  poll-interval-ms: 3000
```

### IO 密集型任务

```yaml
worker:
  max-concurrent-tasks: 32  # 可以设置为 CPU 核心数的 2-4 倍
  poll-interval-ms: 5000
```

### 高吞吐量场景

```yaml
worker:
  max-concurrent-tasks: 50
  batch-size: 20
  poll-interval-ms: 2000
```

## Docker 部署

### Dockerfile

```dockerfile
FROM openjdk:21-jdk-slim
WORKDIR /app
COPY target/scheduler-worker-1.0.0.jar app.jar
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "app.jar"]
```

### 构建和运行

```bash
# 构建镜像
docker build -t task-scheduler-worker:1.0.0 .

# 运行容器
docker run -d \
  --name worker-001 \
  -e WORKER_EXECUTOR_ID=worker-001 \
  -e WORKER_TASK_TYPE=FileProcessor \
  -e SERVER_URL=http://server:8080 \
  -p 8081:8081 \
  task-scheduler-worker:1.0.0
```

## 相关文档

- [Server 部署文档](../scheduler-server/README.md)
- [系统设计文档](../docs/TaskScheduler设计方案.md)
- [API 文档](../docs/API.md)
