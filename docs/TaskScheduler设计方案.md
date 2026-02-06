# TaskScheduler 系统设计方案 v2.0

## 1. 系统概述

### 1.1 系统简介

TaskScheduler 是一个高性能分布式任务调度系统，支持多阶段任务编排、优先级调度和动态分表。系统采用 Server-Worker 架构，Worker 通过 Pull 模式主动拉取任务执行。

### 1.2 核心特性

- **多阶段任务**：支持任务拆分为多个阶段顺序执行
- **优先级调度**：基于 `orderTime = modifyTime - priority` 的高效排序
- **动态分表**：基于游标的滚动分表，支持海量任务存储
- **分布式锁**：Redisson RLock 保证任务获取的原子性
- **故障恢复**：超时检测 + 自动重试机制

### 1.3 系统架构

```
┌─────────────┐     ┌─────────────┐     ┌─────────────┐
│   Client    │────▶│   Server    │◀────│   Worker    │
└─────────────┘     └──────┬──────┘     └─────────────┘
                          │
              ┌───────────┼───────────┐
              ▼           ▼           ▼
        ┌─────────┐ ┌─────────┐ ┌─────────┐
        │  MySQL  │ │  Redis  │ │  Redis  │
        │   DB    │ │  Lock   │ │  Cache  │
        └─────────┘ └─────────┘ └─────────┘
```

**组件职责**：
- **Client**：任务提交方，通过 REST API 创建任务
- **Server**：调度中心，提供任务 CRUD 和分发接口
- **Worker**：执行节点，单一任务类型绑定，支持水平扩展
- **MySQL**：任务持久化存储（分表）
- **Redis**：分布式锁 + 可选缓存层


### 1.4 任务状态机

```
                    ┌──────────────────────────────────┐
                    │                                  │
                    ▼                                  │
PENDING(1) ───▶ EXECUTING(2) ───▶ SUCCESS(4)          │
    ▲               │                                  │
    │               │ 失败                             │
    │               ▼                                  │
    │         ┌──────────┐                            │
    └─────────│ canRetry?│────── No ────▶ FAILED(8)   │
      Yes     └──────────┘                            │
   (重试)           │                                  │
                    │ 有下一阶段                       │
                    └──────────────────────────────────┘
```

**状态说明**：
| 状态 | 值 | 描述 |
|------|-----|------|
| PENDING | 1 | 待处理，等待 Worker 拉取 |
| EXECUTING | 2 | 执行中，已被 Worker 锁定 |
| SUCCESS | 4 | 成功完成（无后续阶段） |
| FAILED | 8 | 最终失败（超过重试次数） |

---

## 2. 数据模型设计

### 2.1 数据表总览

系统包含三张核心表：

| 表名 | 用途 | 分表策略 |
|------|------|----------|
| `t_schedule_config` | 任务类型配置 | 单表 |
| `t_schedule_pos` | 分表游标管理 | 单表 |
| `t_{taskType}_task_{partition}` | 任务数据 | 按类型+分区分表 |

### 2.2 任务配置表

```sql
CREATE TABLE `t_schedule_config` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `task_type` VARCHAR(64) NOT NULL COMMENT '任务类型（唯一标识）',
    `display_name` VARCHAR(128) COMMENT '显示名称',
    
    -- 调度参数
    `schedule_limit` INT NOT NULL DEFAULT 100 COMMENT '单次拉取上限',
    `schedule_interval_ms` BIGINT NOT NULL DEFAULT 5000 COMMENT '调度间隔(ms)',
    `max_processing_time_ms` BIGINT NOT NULL DEFAULT 300000 COMMENT '最大处理时间(ms)',
    
    -- 默认重试策略
    `default_max_retries` INT NOT NULL DEFAULT 3 COMMENT '默认最大重试次数',
    `default_retry_interval_ms` BIGINT NOT NULL DEFAULT 10000 COMMENT '默认重试间隔(ms)',
    
    -- 分表配置
    `partition_threshold` INT NOT NULL DEFAULT 5000000 COMMENT '分表阈值(行数)',
    
    `enabled` TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用: 0-禁用, 1-启用',
    `created_at` BIGINT NOT NULL COMMENT '创建时间戳(ms)',
    `updated_at` BIGINT NOT NULL COMMENT '更新时间戳(ms)',
    
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_task_type` (`task_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='任务调度配置表';
```


### 2.3 分表游标表

```sql
CREATE TABLE `t_schedule_pos` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `task_type` VARCHAR(64) NOT NULL COMMENT '任务类型',
    
    -- 游标位置（约束：begin_pos <= end_pos <= begin_pos + 1）
    `begin_pos` INT NOT NULL DEFAULT 1 COMMENT '消费游标（最早有存活任务的表）',
    `end_pos` INT NOT NULL DEFAULT 1 COMMENT '写入游标（新任务写入的表）',
    
    `created_at` BIGINT NOT NULL,
    `updated_at` BIGINT NOT NULL,
    
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_task_type` (`task_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='分表游标管理';
```

**游标状态说明**：
- `begin_pos = end_pos`：单表模式，读写同一张表
- `begin_pos < end_pos`：双表模式，旧表只读消费，新表接收写入

### 2.4 任务表（模板）

```sql
-- 表名格式: t_{taskType}_task_{partition}
-- 示例: t_file_processor_task_1, t_file_processor_task_2

CREATE TABLE `t_{task_type}_task_{partition}` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    
    -- 任务标识
    `task_id` VARCHAR(128) NOT NULL COMMENT '任务ID（全局唯一）',
    `user_id` VARCHAR(64) NOT NULL COMMENT '用户/租户ID',
    `task_type` VARCHAR(64) NOT NULL COMMENT '任务类型',
    
    -- 阶段信息
    `current_stage` VARCHAR(64) NOT NULL COMMENT '当前执行阶段（方法名）',
    `context` JSON NOT NULL COMMENT '任务上下文（阶段参数）',
    
    -- 状态与优先级
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态: 1-PENDING, 2-EXECUTING, 4-SUCCESS, 8-FAILED',
    `priority` INT NOT NULL DEFAULT 50 COMMENT '优先级（越大越优先）',
    `order_time` BIGINT NOT NULL COMMENT '排序时间 = modifyTime - priority',
    
    -- 执行信息
    `executor_id` VARCHAR(64) DEFAULT NULL COMMENT '执行器ID（Worker标识）',
    `locked_at` BIGINT DEFAULT NULL COMMENT '锁定时间戳(ms)',
    
    -- 重试配置
    `max_retries` INT NOT NULL DEFAULT 3 COMMENT '最大重试次数',
    `retry_interval_ms` BIGINT NOT NULL DEFAULT 10000 COMMENT '重试间隔(ms)',
    `current_retry` INT NOT NULL DEFAULT 0 COMMENT '当前重试次数',
    
    -- 日志
    `schedule_log` JSON DEFAULT NULL COMMENT '调度日志（最近执行记录）',
    `error_msg` VARCHAR(1024) DEFAULT NULL COMMENT '最近错误信息',
    
    -- 时间戳
    `created_at` BIGINT NOT NULL COMMENT '创建时间戳(ms)',
    `updated_at` BIGINT NOT NULL COMMENT '更新时间戳(ms)',
    
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_task_id` (`task_id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_status_order` (`status`, `order_time`),
    KEY `idx_executor_locked` (`executor_id`, `locked_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='任务表';
```

**索引设计说明**：
- `idx_status_order`：核心查询索引，支持按状态+优先级排序拉取
- `idx_executor_locked`：超时检测索引，快速定位执行中的任务


---

## 3. 核心领域模型

### 3.1 任务实体 (Task)

```java
/**
 * 任务聚合根
 */
public class Task {
    // ===== 标识 =====
    private String taskId;          // 任务ID（雪花算法生成）
    private String userId;          // 用户ID
    private String taskType;        // 任务类型
    
    // ===== 阶段 =====
    private String currentStage;    // 当前阶段（方法名）
    private String context;         // 上下文JSON
    
    // ===== 状态 =====
    private int status;             // 状态码
    private int priority;           // 优先级
    private long orderTime;         // 排序时间
    
    // ===== 执行 =====
    private String executorId;      // 执行器ID
    private Long lockedAt;          // 锁定时间
    
    // ===== 重试 =====
    private int maxRetries;         // 最大重试次数
    private long retryIntervalMs;   // 重试间隔
    private int currentRetry;       // 当前重试次数
    
    // ===== 日志 =====
    private String scheduleLog;     // 调度日志JSON
    private String errorMsg;        // 错误信息
    
    // ===== 时间 =====
    private long createdAt;
    private long updatedAt;
    
    // ===== 领域行为 =====
    
    /**
     * 创建任务（初始化排序时间）
     */
    public static Task create(String taskType, String userId, String stage, 
                              String context, int priority) {
        long now = System.currentTimeMillis();
        Task task = new Task();
        task.taskId = TaskIdGenerator.generate(taskType);
        task.userId = userId;
        task.taskType = taskType;
        task.currentStage = stage;
        task.context = context;
        task.status = TaskStatus.PENDING.getCode();
        task.priority = priority;
        task.orderTime = now - priority;  // 核心：优先级影响排序
        task.createdAt = now;
        task.updatedAt = now;
        return task;
    }
    
    /**
     * 锁定任务（Worker获取时调用）
     */
    public void lock(String executorId) {
        this.status = TaskStatus.EXECUTING.getCode();
        this.executorId = executorId;
        this.lockedAt = System.currentTimeMillis();
        this.updatedAt = this.lockedAt;
    }
    
    /**
     * 完成当前阶段，进入下一阶段
     */
    public void transitionTo(String nextStage, String newContext) {
        long now = System.currentTimeMillis();
        this.currentStage = nextStage;
        this.context = newContext;
        this.status = TaskStatus.PENDING.getCode();
        this.orderTime = now - this.priority;  // 重新排队
        this.executorId = null;
        this.lockedAt = null;
        this.updatedAt = now;
    }
    
    /**
     * 标记成功（无后续阶段）
     */
    public void complete() {
        this.status = TaskStatus.SUCCESS.getCode();
        this.updatedAt = System.currentTimeMillis();
    }
    
    /**
     * 处理失败
     */
    public void fail(String errorMsg) {
        this.errorMsg = errorMsg;
        this.currentRetry++;
        
        if (canRetry()) {
            scheduleRetry();
        } else {
            this.status = TaskStatus.FAILED.getCode();
            this.updatedAt = System.currentTimeMillis();
        }
    }
    
    /**
     * 是否可重试
     */
    public boolean canRetry() {
        return this.currentRetry < this.maxRetries;
    }
    
    /**
     * 安排重试（指数退避）
     */
    private void scheduleRetry() {
        long delay = retryIntervalMs << (currentRetry - 1);  // 指数退避
        long retryTime = System.currentTimeMillis() + delay;
        
        this.status = TaskStatus.PENDING.getCode();
        this.orderTime = retryTime - this.priority;
        this.executorId = null;
        this.lockedAt = null;
        this.updatedAt = System.currentTimeMillis();
    }
}
```


### 3.2 常量定义

```java
/**
 * 任务状态枚举
 */
public enum TaskStatus {
    PENDING(1, "待处理"),
    EXECUTING(2, "执行中"),
    SUCCESS(4, "成功"),
    FAILED(8, "失败");
    
    private final int code;
    private final String desc;
    
    public static TaskStatus fromCode(int code) {
        for (TaskStatus s : values()) {
            if (s.code == code) return s;
        }
        throw new IllegalArgumentException("未知状态码: " + code);
    }
}

/**
 * 优先级常量（可自定义 0-1000）
 */
public final class Priority {
    private Priority() {}
    
    public static final int LOW = 25;
    public static final int NORMAL = 50;
    public static final int HIGH = 75;
    public static final int URGENT = 200;
}
```

### 3.3 任务上下文

```java
/**
 * 任务上下文（JSON序列化存储）
 */
public class TaskContext {
    private Object[] params;           // 方法参数值
    private String[] paramTypes;       // 参数类型全限定名
    private Map<String, Object> env;   // 环境变量
    
    public String toJson() {
        return JSON.toJSONString(this);
    }
    
    public static TaskContext fromJson(String json) {
        return JSON.parseObject(json, TaskContext.class);
    }
}
```

---

## 4. 模块架构设计

### 4.1 项目结构

```
task-scheduler/
├── scheduler-common/          # 公共模块
│   ├── constant/              # 常量定义
│   ├── model/                 # 通用模型（DTO、VO）
│   ├── util/                  # 工具类
│   └── exception/             # 异常定义
│
├── scheduler-core/            # 核心模块
│   ├── domain/                # 领域模型
│   │   ├── Task.java
│   │   ├── ScheduleConfig.java
│   │   └── SchedulePos.java
│   ├── repository/            # 仓储接口
│   ├── service/               # 领域服务
│   └── event/                 # 领域事件
│
├── scheduler-server/          # Server端
│   ├── api/                   # REST控制器
│   ├── service/               # 应用服务
│   ├── repository/            # 仓储实现
│   ├── lock/                  # 分布式锁
│   ├── router/                # 分表路由
│   └── config/                # 配置类
│
├── scheduler-worker/          # Worker端
│   ├── executor/              # 任务执行器
│   ├── handler/               # 任务处理器
│   ├── client/                # Server客户端
│   ├── lifecycle/             # 生命周期管理
│   └── config/                # 配置类
│
└── deploy/
    ├── sql/                   # 建表脚本
    └── docker/                # 容器配置
```


### 4.2 分层架构

```
┌─────────────────────────────────────────────────────────────┐
│                    API Layer (接口层)                        │
│         REST Controller / gRPC (可选)                        │
└─────────────────────────────┬───────────────────────────────┘
                              │
┌─────────────────────────────▼───────────────────────────────┐
│                Application Layer (应用层)                    │
│    TaskAppService / ScheduleAppService / ConfigAppService   │
└─────────────────────────────┬───────────────────────────────┘
                              │
┌─────────────────────────────▼───────────────────────────────┐
│                  Domain Layer (领域层)                       │
│         Task / ScheduleConfig / Repository接口               │
└─────────────────────────────┬───────────────────────────────┘
                              │
┌─────────────────────────────▼───────────────────────────────┐
│              Infrastructure Layer (基础设施层)               │
│   MyBatis实现 / Redisson锁 / 分表路由 / HTTP客户端            │
└─────────────────────────────────────────────────────────────┘
```

---

## 5. REST API 设计

### 5.1 任务管理接口

| 方法 | 路径 | 描述 |
|------|------|------|
| POST | `/api/v1/tasks` | 创建任务 |
| GET | `/api/v1/tasks/{taskId}` | 查询任务详情 |
| GET | `/api/v1/tasks` | 分页查询任务 |
| POST | `/api/v1/tasks/acquire` | Worker获取任务（加锁） |
| PUT | `/api/v1/tasks/{taskId}` | 更新任务状态 |
| GET | `/api/v1/users/{userId}/tasks` | 查询用户任务列表 |

### 5.2 配置管理接口

| 方法 | 路径 | 描述 |
|------|------|------|
| GET | `/api/v1/configs` | 获取所有配置 |
| GET | `/api/v1/configs/{taskType}` | 获取指定类型配置 |
| POST | `/api/v1/configs` | 创建配置 |
| PUT | `/api/v1/configs/{taskType}` | 更新配置 |

### 5.3 请求响应示例

#### 创建任务

**Request**
```http
POST /api/v1/tasks
Content-Type: application/json

{
    "taskType": "FileProcessor",
    "userId": "user_001",
    "stage": "readFile",
    "context": {
        "params": ["input.txt"],
        "paramTypes": ["java.lang.String"]
    },
    "priority": 75,
    "maxRetries": 3,
    "retryIntervalMs": 10000
}
```

**Response**
```json
{
    "code": 0,
    "message": "success",
    "data": {
        "taskId": "1734012345678_FileProcessor_001",
        "status": "PENDING",
        "createdAt": 1734012345678
    }
}
```

#### Worker获取任务

**Request**
```http
POST /api/v1/tasks/acquire
Content-Type: application/json

{
    "taskType": "FileProcessor",
    "executorId": "worker-001",
    "limit": 10
}
```

**Response**
```json
{
    "code": 0,
    "data": {
        "tasks": [
            {
                "taskId": "1734012345678_FileProcessor_001",
                "currentStage": "readFile",
                "context": {...},
                "currentRetry": 0,
                "maxRetries": 3
            }
        ],
        "acquiredCount": 1
    }
}
```

#### 更新任务状态

**Request**
```http
PUT /api/v1/tasks/{taskId}
Content-Type: application/json

{
    "status": "SUCCESS",
    "nextStage": "processContent",
    "context": {
        "params": ["input.txt", ["line1", "line2"]],
        "paramTypes": ["java.lang.String", "java.util.List"]
    },
    "scheduleLog": "Stage readFile completed in 150ms"
}
```


---

## 6. 核心机制实现

### 6.1 分布式锁设计（Redisson RLock）

#### 6.1.1 锁策略概述

使用 Redisson 的 RLock 实现任务获取的原子性，避免多个 Worker 重复拉取同一任务。

```
┌─────────────┐     ┌─────────────┐     ┌─────────────┐
│  Worker-A   │     │  Worker-B   │     │  Worker-C   │
└──────┬──────┘     └──────┬──────┘     └──────┬──────┘
       │                   │                   │
       │ tryLock           │ tryLock           │ tryLock
       ▼                   ▼                   ▼
┌─────────────────────────────────────────────────────┐
│                    Redis RLock                       │
│           Key: task:acquire:{taskType}              │
└─────────────────────────────────────────────────────┘
       │                   │                   │
       │ 获得锁 ✓          │ 等待...           │ 等待...
       ▼                   │                   │
┌─────────────┐            │                   │
│ 查询并锁定   │            │                   │
│ PENDING任务 │            │                   │
└──────┬──────┘            │                   │
       │                   │                   │
       │ 释放锁            │                   │
       ▼                   ▼                   ▼
                     下一个Worker获得锁...
```

#### 6.1.2 锁粒度设计

| 锁类型 | Key格式 | 用途 | 持有时间 |
|--------|---------|------|----------|
| 任务获取锁 | `task:acquire:{taskType}` | 防止重复拉取 | 5-10秒 |
| 分表扩容锁 | `table:expand:{taskType}` | 防止并发建表 | 30秒 |
| 配置更新锁 | `config:update:{taskType}` | 配置变更互斥 | 10秒 |

#### 6.1.3 实现代码

```java
@Service
@RequiredArgsConstructor
public class TaskAcquireService {
    
    private final RedissonClient redisson;
    private final TaskRepository taskRepository;
    private final TableRouter tableRouter;
    
    private static final String ACQUIRE_LOCK_PREFIX = "task:acquire:";
    private static final long LOCK_WAIT_TIME = 3000;   // 等待3秒
    private static final long LOCK_LEASE_TIME = 10000; // 持有10秒
    
    /**
     * 获取并锁定任务
     */
    public List<Task> acquireTasks(String taskType, String executorId, int limit) {
        String lockKey = ACQUIRE_LOCK_PREFIX + taskType;
        RLock lock = redisson.getLock(lockKey);
        
        try {
            // 尝试获取锁
            boolean acquired = lock.tryLock(LOCK_WAIT_TIME, LOCK_LEASE_TIME, TimeUnit.MILLISECONDS);
            if (!acquired) {
                log.warn("获取任务锁超时: taskType={}", taskType);
                return Collections.emptyList();
            }
            
            // 获取分表位置
            SchedulePos pos = tableRouter.getPos(taskType);
            String tableName = tableRouter.getTableName(taskType, pos.getBeginPos());
            
            // 查询PENDING任务
            List<Task> tasks = taskRepository.findPendingTasks(tableName, taskType, limit);
            
            if (tasks.isEmpty()) {
                return Collections.emptyList();
            }
            
            // 批量锁定任务
            long now = System.currentTimeMillis();
            List<String> taskIds = tasks.stream().map(Task::getTaskId).toList();
            taskRepository.batchLock(tableName, taskIds, executorId, now);
            
            // 更新内存状态
            tasks.forEach(t -> t.lock(executorId));
            
            log.info("成功获取任务: taskType={}, count={}", taskType, tasks.size());
            return tasks;
            
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TaskAcquireException("获取任务被中断", e);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}
```


#### 6.1.4 Redisson 配置

```yaml
# application.yml
spring:
  redis:
    host: localhost
    port: 6379
    password: 
    database: 0
    
redisson:
  single-server-config:
    address: "redis://localhost:6379"
    connection-pool-size: 64
    connection-minimum-idle-size: 10
    idle-connection-timeout: 10000
    connect-timeout: 10000
    timeout: 3000
    retry-attempts: 3
    retry-interval: 1500
```

```java
@Configuration
public class RedissonConfig {
    
    @Bean
    public RedissonClient redissonClient() {
        Config config = new Config();
        config.useSingleServer()
              .setAddress("redis://localhost:6379")
              .setConnectionPoolSize(64)
              .setConnectionMinimumIdleSize(10);
        return Redisson.create(config);
    }
}
```

### 6.2 动态分表机制

#### 6.2.1 分表策略

采用**基于游标的滚动分表**，通过 `begin_pos` 和 `end_pos` 管理表的生命周期。

```
状态1: 单表模式                状态2: 双表模式                状态3: 新单表模式
┌─────────────────┐           ┌─────────────────┐           ┌─────────────────┐
│ begin=1, end=1  │           │ begin=1, end=2  │           │ begin=2, end=2  │
│                 │           │                 │           │                 │
│  ┌───────────┐  │           │  ┌───────────┐  │           │  ┌───────────┐  │
│  │  Table 1  │  │  扩容     │  │  Table 1  │  │  归档     │  │  Table 1  │  │
│  │  读+写    │  │ ────────▶ │  │  只读消费  │  │ ────────▶ │  │  已归档   │  │
│  └───────────┘  │           │  └───────────┘  │           │  └───────────┘  │
│                 │           │  ┌───────────┐  │           │  ┌───────────┐  │
│                 │           │  │  Table 2  │  │           │  │  Table 2  │  │
│                 │           │  │  读+写    │  │           │  │  读+写    │  │
│                 │           │  └───────────┘  │           │  └───────────┘  │
└─────────────────┘           └─────────────────┘           └─────────────────┘
```

**约束**：`begin_pos <= end_pos <= begin_pos + 1`（最多两张活跃表）

#### 6.2.2 分表路由实现

```java
@Component
@RequiredArgsConstructor
public class TableRouter {
    
    private final SchedulePosRepository posRepository;
    private final ScheduleConfigRepository configRepository;
    private final RedissonClient redisson;
    private final JdbcTemplate jdbcTemplate;
    
    private static final String EXPAND_LOCK_PREFIX = "table:expand:";
    
    /**
     * 获取写入表名
     */
    public String getWriteTable(String taskType) {
        SchedulePos pos = posRepository.findByTaskType(taskType);
        return buildTableName(taskType, pos.getEndPos());
    }
    
    /**
     * 获取消费表名
     */
    public String getReadTable(String taskType) {
        SchedulePos pos = posRepository.findByTaskType(taskType);
        return buildTableName(taskType, pos.getBeginPos());
    }
    
    /**
     * 检查并触发分表扩容
     */
    public void checkAndExpand(String taskType) {
        SchedulePos pos = posRepository.findByTaskType(taskType);
        
        // 约束检查：只有单表模式才能扩容
        if (pos.getEndPos() > pos.getBeginPos()) {
            log.debug("当前处于双表模式，跳过扩容检查");
            return;
        }
        
        ScheduleConfig config = configRepository.findByTaskType(taskType);
        String currentTable = buildTableName(taskType, pos.getEndPos());
        long rowCount = countRows(currentTable);
        
        if (rowCount < config.getPartitionThreshold()) {
            return;
        }
        
        // 加锁扩容
        String lockKey = EXPAND_LOCK_PREFIX + taskType;
        RLock lock = redisson.getLock(lockKey);
        
        try {
            if (lock.tryLock(5, 30, TimeUnit.SECONDS)) {
                doExpand(taskType, pos);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
    
    private void doExpand(String taskType, SchedulePos pos) {
        int newPartition = pos.getEndPos() + 1;
        String newTable = buildTableName(taskType, newPartition);
        
        // 1. 创建新表
        createTable(newTable);
        
        // 2. 更新游标
        posRepository.updateEndPos(taskType, newPartition);
        
        log.info("分表扩容完成: taskType={}, newTable={}", taskType, newTable);
    }
    
    /**
     * 推进消费游标（旧表清空后调用）
     */
    public void advanceBeginPos(String taskType) {
        SchedulePos pos = posRepository.findByTaskType(taskType);
        
        if (pos.getBeginPos() >= pos.getEndPos()) {
            return; // 已是最新表
        }
        
        String oldTable = buildTableName(taskType, pos.getBeginPos());
        long aliveCount = countAliveTasks(oldTable);
        
        if (aliveCount == 0) {
            posRepository.updateBeginPos(taskType, pos.getBeginPos() + 1);
            log.info("消费游标推进: taskType={}, newBeginPos={}", taskType, pos.getBeginPos() + 1);
            
            // 可选：归档旧表
            archiveTable(oldTable);
        }
    }
    
    private String buildTableName(String taskType, int partition) {
        return String.format("t_%s_task_%d", taskType.toLowerCase(), partition);
    }
    
    private long countAliveTasks(String tableName) {
        String sql = "SELECT COUNT(*) FROM " + tableName + 
                     " WHERE status IN (1, 2)"; // PENDING or EXECUTING
        return jdbcTemplate.queryForObject(sql, Long.class);
    }
}
```


### 6.3 多阶段任务执行

#### 6.3.1 执行流程

```
┌──────────────────────────────────────────────────────────────────────────┐
│                           多阶段任务执行流程                               │
└──────────────────────────────────────────────────────────────────────────┘

  创建任务                Worker拉取              执行阶段1
     │                       │                      │
     ▼                       ▼                      ▼
┌─────────┐  存储   ┌─────────────┐  锁定   ┌─────────────┐
│ Client  │ ──────▶ │   Server    │ ──────▶ │   Worker    │
└─────────┘         └─────────────┘         └──────┬──────┘
                                                   │
                    ┌──────────────────────────────┘
                    │
                    ▼
            ┌───────────────┐
            │ 执行 readFile │
            └───────┬───────┘
                    │
                    │ 返回 TaskRet + NextStage
                    ▼
            ┌───────────────┐
            │ 有下一阶段?    │
            └───────┬───────┘
                    │
           Yes      │      No
            ┌───────┴───────┐
            ▼               ▼
    ┌───────────────┐  ┌───────────────┐
    │ transitionTo  │  │   complete    │
    │ processContent│  │   SUCCESS     │
    │ status=PENDING│  └───────────────┘
    └───────┬───────┘
            │
            │ 重新进入调度队列
            ▼
    ┌───────────────┐
    │ Worker再次拉取│
    │ 执行阶段2...  │
    └───────────────┘
```

#### 6.3.2 任务处理器接口

```java
/**
 * 任务处理器接口
 * @param <T> 返回结果类型
 */
public interface TaskHandler<T> {
    
    /**
     * 入口方法（首次执行）
     */
    TaskResult<T> handleProcess(TaskContext context);
    
    /**
     * 所有阶段完成后的后置处理
     */
    default void handleFinish(TaskContext context) {}
    
    /**
     * 最终失败后的兜底处理
     */
    default void handleError(TaskContext context, String errorMsg) {}
}

/**
 * 任务执行结果
 */
public class TaskResult<T> {
    private T result;              // 业务结果
    private NextStage nextStage;   // 下一阶段信息（null表示结束）
    
    public static <T> TaskResult<T> success(T result) {
        return new TaskResult<>(result, null);
    }
    
    public static <T> TaskResult<T> next(T result, NextStage nextStage) {
        return new TaskResult<>(result, nextStage);
    }
}

/**
 * 下一阶段描述
 */
public class NextStage {
    private String stageName;      // 方法名
    private TaskContext context;   // 新上下文
}
```

#### 6.3.3 多阶段任务示例

```java
/**
 * 文件处理任务（三阶段）
 */
public class FileProcessorHandler implements TaskHandler<Object> {
    
    @Override
    public TaskResult<Object> handleProcess(TaskContext context) {
        // 入口阶段：读取文件
        return readFile(context);
    }
    
    /**
     * 阶段1：读取文件
     */
    public TaskResult<Object> readFile(TaskContext context) {
        String filePath = (String) context.getParams()[0];
        
        // 读取文件内容
        List<String> lines = Files.readAllLines(Path.of(filePath));
        
        // 构造下一阶段上下文
        NextStage next = NextStage.builder()
            .stageName("processContent")
            .context(TaskContext.of(
                new Object[]{filePath, lines},
                new String[]{"java.lang.String", "java.util.List"}
            ))
            .build();
        
        return TaskResult.next("文件读取成功", next);
    }
    
    /**
     * 阶段2：处理内容
     */
    public TaskResult<Object> processContent(TaskContext context) {
        String filePath = (String) context.getParams()[0];
        List<String> lines = (List<String>) context.getParams()[1];
        
        // 统计单词数
        int wordCount = lines.stream()
            .mapToInt(line -> line.split("\\s+").length)
            .sum();
        
        // 构造下一阶段
        NextStage next = NextStage.builder()
            .stageName("writeResult")
            .context(TaskContext.of(
                new Object[]{filePath + ".result", wordCount},
                new String[]{"java.lang.String", "java.lang.Integer"}
            ))
            .build();
        
        return TaskResult.next("内容处理完成", next);
    }
    
    /**
     * 阶段3：写入结果（最终阶段）
     */
    public TaskResult<Object> writeResult(TaskContext context) {
        String outputPath = (String) context.getParams()[0];
        Integer wordCount = (Integer) context.getParams()[1];
        
        Files.writeString(Path.of(outputPath), "Word count: " + wordCount);
        
        // 无下一阶段，返回成功
        return TaskResult.success("结果写入完成");
    }
    
    @Override
    public void handleFinish(TaskContext context) {
        log.info("文件处理任务全部完成");
    }
    
    @Override
    public void handleError(TaskContext context, String errorMsg) {
        log.error("文件处理任务失败: {}", errorMsg);
    }
}
```


### 6.4 Worker 执行引擎

#### 6.4.1 执行器架构

```java
/**
 * 任务执行引擎（Worker核心组件）
 */
@Component
@RequiredArgsConstructor
public class TaskExecutor {
    
    private final TaskHandlerLoader handlerLoader;
    private final TaskServerClient serverClient;
    private final TaskLifecycleManager lifecycleManager;
    
    /**
     * 执行任务
     */
    public void execute(Task task) {
        lifecycleManager.onExecute(task);
        long startTime = System.currentTimeMillis();
        
        try {
            // 1. 获取处理器实例
            TaskHandler<?> handler = handlerLoader.getHandler();
            
            // 2. 反射调用当前阶段方法
            TaskResult<?> result = invokeStage(handler, task);
            
            // 3. 处理执行结果
            long costTime = System.currentTimeMillis() - startTime;
            handleResult(task, result, costTime);
            
        } catch (Exception e) {
            long costTime = System.currentTimeMillis() - startTime;
            handleError(task, e, costTime);
        }
    }
    
    private TaskResult<?> invokeStage(TaskHandler<?> handler, Task task) throws Exception {
        String stageName = task.getCurrentStage();
        TaskContext context = TaskContext.fromJson(task.getContext());
        
        // 入口阶段直接调用 handleProcess
        if ("handleProcess".equals(stageName)) {
            return handler.handleProcess(context);
        }
        
        // 其他阶段通过反射调用
        Method method = handler.getClass().getMethod(stageName, TaskContext.class);
        return (TaskResult<?>) method.invoke(handler, context);
    }
    
    private void handleResult(Task task, TaskResult<?> result, long costTime) {
        TaskUpdateRequest request = new TaskUpdateRequest();
        request.setTaskId(task.getTaskId());
        request.setCostTimeMs(costTime);
        
        if (result.getNextStage() != null) {
            // 有下一阶段
            NextStage next = result.getNextStage();
            request.setNextStage(next.getStageName());
            request.setContext(next.getContext().toJson());
            request.setStatus(TaskStatus.PENDING.getCode());
        } else {
            // 任务完成
            request.setStatus(TaskStatus.SUCCESS.getCode());
        }
        
        serverClient.updateTask(request);
        lifecycleManager.onFinish(task, result);
    }
    
    private void handleError(Task task, Exception e, long costTime) {
        TaskUpdateRequest request = new TaskUpdateRequest();
        request.setTaskId(task.getTaskId());
        request.setErrorMsg(e.getMessage());
        request.setCostTimeMs(costTime);
        request.setFailed(true);
        
        serverClient.updateTask(request);
        lifecycleManager.onError(task, e);
    }
}
```

#### 6.4.2 调度循环

```java
/**
 * Worker调度器（单任务类型）
 */
@Component
@RequiredArgsConstructor
public class WorkerScheduler {
    
    private final WorkerConfig config;
    private final TaskServerClient serverClient;
    private final TaskExecutor taskExecutor;
    
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
    private final ExecutorService workerPool;
    
    @PostConstruct
    public void start() {
        // 初始化工作线程池（虚拟线程）
        workerPool = Executors.newVirtualThreadPerTaskExecutor();
        
        // 启动调度循环
        scheduler.scheduleWithFixedDelay(
            this::pollAndExecute,
            0,
            config.getPollIntervalMs(),
            TimeUnit.MILLISECONDS
        );
        
        log.info("Worker启动: taskType={}, executorId={}", 
                 config.getTaskType(), config.getExecutorId());
    }
    
    private void pollAndExecute() {
        try {
            // 计算可用槽位
            int availableSlots = calculateAvailableSlots();
            if (availableSlots <= 0) {
                return;
            }
            
            // 拉取任务
            List<Task> tasks = serverClient.acquireTasks(
                config.getTaskType(),
                config.getExecutorId(),
                availableSlots
            );
            
            // 提交执行
            for (Task task : tasks) {
                workerPool.submit(() -> taskExecutor.execute(task));
            }
            
        } catch (Exception e) {
            log.error("调度循环异常", e);
        }
    }
    
    private int calculateAvailableSlots() {
        // 简化实现：固定并发数
        return config.getMaxConcurrentTasks();
    }
    
    @PreDestroy
    public void shutdown() {
        scheduler.shutdown();
        workerPool.shutdown();
    }
}
```


### 6.5 故障恢复机制

#### 6.5.1 超时检测

```java
/**
 * 任务超时检测服务
 */
@Service
@RequiredArgsConstructor
public class TaskTimeoutDetector {
    
    private final TaskRepository taskRepository;
    private final ScheduleConfigRepository configRepository;
    private final TableRouter tableRouter;
    
    /**
     * 扫描超时任务（定时执行）
     */
    @Scheduled(fixedDelay = 60000) // 每分钟执行
    public void detectTimeoutTasks() {
        List<ScheduleConfig> configs = configRepository.findAllEnabled();
        
        for (ScheduleConfig config : configs) {
            processTimeoutTasks(config);
        }
    }
    
    private void processTimeoutTasks(ScheduleConfig config) {
        String taskType = config.getTaskType();
        long maxProcessingTime = config.getMaxProcessingTimeMs();
        long timeoutThreshold = System.currentTimeMillis() - maxProcessingTime;
        
        // 获取当前活跃表
        SchedulePos pos = tableRouter.getPos(taskType);
        
        for (int p = pos.getBeginPos(); p <= pos.getEndPos(); p++) {
            String tableName = tableRouter.getTableName(taskType, p);
            
            // 查询超时的EXECUTING任务
            List<Task> timeoutTasks = taskRepository.findTimeoutTasks(
                tableName, 
                TaskStatus.EXECUTING.getCode(),
                timeoutThreshold
            );
            
            for (Task task : timeoutTasks) {
                handleTimeoutTask(tableName, task);
            }
        }
    }
    
    private void handleTimeoutTask(String tableName, Task task) {
        task.fail("任务执行超时");
        
        if (task.getStatus() == TaskStatus.PENDING.getCode()) {
            // 可重试，重新排队
            taskRepository.updateForRetry(tableName, task);
            log.info("超时任务重试: taskId={}, retry={}/{}", 
                     task.getTaskId(), task.getCurrentRetry(), task.getMaxRetries());
        } else {
            // 不可重试，标记失败
            taskRepository.updateStatus(tableName, task.getTaskId(), TaskStatus.FAILED.getCode());
            log.warn("超时任务失败: taskId={}", task.getTaskId());
        }
    }
}
```

#### 6.5.2 重试策略

```java
/**
 * 指数退避重试
 * 
 * 公式: delay = baseInterval * 2^(retryCount-1)
 * 
 * 示例（baseInterval=10秒）:
 * - 第1次重试: 10秒后
 * - 第2次重试: 20秒后
 * - 第3次重试: 40秒后
 */
public class ExponentialBackoff {
    
    public static long calculateDelay(long baseIntervalMs, int retryCount) {
        if (retryCount <= 0) return baseIntervalMs;
        return baseIntervalMs << (retryCount - 1);
    }
}
```

### 6.6 优先级调度

#### 6.6.1 核心原理

```
优先级排序公式: orderTime = modifyTime - priority

┌─────────────────────────────────────────────────────────────────┐
│  示例（当前时间 = 1000ms）                                        │
├─────────────────────────────────────────────────────────────────┤
│  任务A: priority=50  (NORMAL)  → orderTime = 1000-50  = 950     │
│  任务B: priority=75  (HIGH)    → orderTime = 1000-75  = 925     │
│  任务C: priority=200 (URGENT)  → orderTime = 1000-200 = 800     │
├─────────────────────────────────────────────────────────────────┤
│  数据库查询: ORDER BY order_time ASC                             │
│  执行顺序: C(800) → B(925) → A(950)                              │
│  结论: priority越大，orderTime越小，越优先执行                    │
└─────────────────────────────────────────────────────────────────┘
```

#### 6.6.2 优先级应用场景

```java
// 场景1：创建任务时设置优先级
Task task = Task.create("FileProcessor", "user_001", "readFile", context, Priority.HIGH);
// orderTime = now - 75

// 场景2：任务进入下一阶段（保持优先级）
task.transitionTo("processContent", newContext);
// orderTime = now - task.priority (优先级继承)

// 场景3：任务重试（延迟 + 优先级）
task.fail("网络超时");
// orderTime = (now + retryDelay) - task.priority

// 场景4：动态调整优先级
task.setPriority(Priority.URGENT);
// orderTime = now - 200 (立即提升优先级)
```

#### 6.6.3 SQL查询

```sql
-- 按优先级拉取任务（orderTime已包含优先级计算）
SELECT * FROM t_file_processor_task_1
WHERE status = 1  -- PENDING
ORDER BY order_time ASC
LIMIT 10;
```


### 6.7 任务ID生成

```java
/**
 * 任务ID生成器（雪花算法）
 * 
 * ID格式: {snowflakeId}_{taskType}_{sequence}
 * 示例: 1734012345678901234_FileProcessor_001
 */
@Component
public class TaskIdGenerator {
    
    private final Snowflake snowflake;
    
    public TaskIdGenerator(@Value("${worker.id:1}") long workerId,
                           @Value("${datacenter.id:1}") long datacenterId) {
        this.snowflake = new Snowflake(workerId, datacenterId);
    }
    
    public String generate(String taskType) {
        long id = snowflake.nextId();
        return String.format("%d_%s", id, taskType);
    }
    
    /**
     * 从taskId解析任务类型
     */
    public String parseTaskType(String taskId) {
        int idx = taskId.indexOf('_');
        return idx > 0 ? taskId.substring(idx + 1) : null;
    }
}
```

---

## 7. Worker 配置与部署

### 7.1 Worker 配置

```yaml
# worker application.yml
scheduler:
  worker:
    executor-id: worker-001          # Worker唯一标识
    poll-interval-ms: 5000           # 拉取间隔
    max-concurrent-tasks: 10         # 最大并发任务数
    
    # 绑定的任务类型（单一职能）
    task-type: FileProcessor
    handler-class: com.example.handler.FileProcessorHandler
    
  server:
    url: http://localhost:8080       # Server地址
    
  http:
    connect-timeout-ms: 10000
    read-timeout-ms: 30000
```

### 7.2 多Worker部署

```
┌─────────────────────────────────────────────────────────────────┐
│                        部署架构                                  │
└─────────────────────────────────────────────────────────────────┘

                    ┌─────────────────┐
                    │   Load Balancer │
                    └────────┬────────┘
                             │
        ┌────────────────────┼────────────────────┐
        │                    │                    │
        ▼                    ▼                    ▼
┌───────────────┐    ┌───────────────┐    ┌───────────────┐
│  Server-1     │    │  Server-2     │    │  Server-3     │
│  (无状态)     │    │  (无状态)     │    │  (无状态)     │
└───────┬───────┘    └───────┬───────┘    └───────┬───────┘
        │                    │                    │
        └────────────────────┼────────────────────┘
                             │
              ┌──────────────┼──────────────┐
              │              │              │
              ▼              ▼              ▼
        ┌──────────┐   ┌──────────┐   ┌──────────┐
        │  MySQL   │   │  Redis   │   │  Redis   │
        │  Master  │   │  Master  │   │  Slave   │
        └──────────┘   └──────────┘   └──────────┘

┌─────────────────────────────────────────────────────────────────┐
│                      Worker 集群                                 │
├─────────────────────────────────────────────────────────────────┤
│                                                                  │
│  ┌─────────────────┐  ┌─────────────────┐  ┌─────────────────┐  │
│  │ Worker-A1       │  │ Worker-A2       │  │ Worker-A3       │  │
│  │ FileProcessor   │  │ FileProcessor   │  │ FileProcessor   │  │
│  └─────────────────┘  └─────────────────┘  └─────────────────┘  │
│                                                                  │
│  ┌─────────────────┐  ┌─────────────────┐                       │
│  │ Worker-B1       │  │ Worker-B2       │                       │
│  │ ImageProcessor  │  │ ImageProcessor  │                       │
│  └─────────────────┘  └─────────────────┘                       │
│                                                                  │
│  ┌─────────────────┐                                            │
│  │ Worker-C1       │                                            │
│  │ EmailSender     │                                            │
│  └─────────────────┘                                            │
│                                                                  │
└─────────────────────────────────────────────────────────────────┘
```

**部署说明**：
- 每种任务类型可部署多个 Worker 实例
- Worker 通过 Redisson 分布式锁避免重复拉取
- Server 无状态，可水平扩展


---

## 8. 技术选型

### 8.1 核心依赖

| 组件 | 版本 | 用途 |
|------|------|------|
| Spring Boot | 3.2.x | 基础框架 |
| MyBatis | 3.0.x | ORM |
| Redisson | 3.25.x | 分布式锁 |
| Druid | 1.2.x | 连接池 |
| MySQL | 8.x | 数据存储 |
| FastJSON2 | 2.0.x | JSON序列化 |
| OkHttp | 4.12.x | HTTP客户端 |
| Hutool | 5.8.x | 工具类（雪花算法） |

### 8.2 Maven依赖

```xml
<dependencies>
    <!-- Spring Boot -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-web</artifactId>
    </dependency>
    
    <!-- MyBatis -->
    <dependency>
        <groupId>org.mybatis.spring.boot</groupId>
        <artifactId>mybatis-spring-boot-starter</artifactId>
        <version>3.0.3</version>
    </dependency>
    
    <!-- Redisson -->
    <dependency>
        <groupId>org.redisson</groupId>
        <artifactId>redisson-spring-boot-starter</artifactId>
        <version>3.25.0</version>
    </dependency>
    
    <!-- Druid -->
    <dependency>
        <groupId>com.alibaba</groupId>
        <artifactId>druid-spring-boot-3-starter</artifactId>
        <version>1.2.20</version>
    </dependency>
    
    <!-- MySQL -->
    <dependency>
        <groupId>com.mysql</groupId>
        <artifactId>mysql-connector-j</artifactId>
        <version>8.2.0</version>
    </dependency>
    
    <!-- FastJSON2 -->
    <dependency>
        <groupId>com.alibaba.fastjson2</groupId>
        <artifactId>fastjson2</artifactId>
        <version>2.0.43</version>
    </dependency>
    
    <!-- OkHttp -->
    <dependency>
        <groupId>com.squareup.okhttp3</groupId>
        <artifactId>okhttp</artifactId>
        <version>4.12.0</version>
    </dependency>
    
    <!-- Hutool -->
    <dependency>
        <groupId>cn.hutool</groupId>
        <artifactId>hutool-core</artifactId>
        <version>5.8.23</version>
    </dependency>
    
    <!-- Lombok -->
    <dependency>
        <groupId>org.projectlombok</groupId>
        <artifactId>lombok</artifactId>
        <scope>provided</scope>
    </dependency>
</dependencies>
```

### 8.3 配置示例

```yaml
# Server application.yml
spring:
  datasource:
    driver-class-name: com.mysql.cj.jdbc.Driver
    url: jdbc:mysql://localhost:3306/task_scheduler?serverTimezone=GMT%2B8&useSSL=false
    username: root
    password: ******
    type: com.alibaba.druid.pool.DruidDataSource
    druid:
      initial-size: 5
      min-idle: 5
      max-active: 20
      max-wait: 1000
      
  redis:
    host: localhost
    port: 6379
    
mybatis:
  mapper-locations: classpath:mappers/*.xml
  configuration:
    map-underscore-to-camel-case: true
    
# 虚拟线程支持
  threads:
    virtual:
      enabled: true
```

---

## 9. 监控与运维

### 9.1 关键指标

| 指标 | 描述 | 告警阈值 |
|------|------|----------|
| `task.pending.count` | 待处理任务数 | > 10000 |
| `task.executing.count` | 执行中任务数 | > 1000 |
| `task.failed.rate` | 任务失败率 | > 5% |
| `task.acquire.latency` | 任务获取延迟 | > 1s |
| `lock.wait.timeout` | 锁等待超时次数 | > 10/min |

### 9.2 健康检查

```java
@Component
public class TaskSchedulerHealthIndicator implements HealthIndicator {
    
    @Override
    public Health health() {
        // 检查数据库
        if (!isDatabaseHealthy()) {
            return Health.down().withDetail("db", "连接失败").build();
        }
        
        // 检查Redis
        if (!isRedisHealthy()) {
            return Health.down().withDetail("redis", "连接失败").build();
        }
        
        // 检查任务积压
        long pendingCount = taskRepository.countPending();
        if (pendingCount > 10000) {
            return Health.down()
                .withDetail("pending", pendingCount)
                .withDetail("reason", "任务积压")
                .build();
        }
        
        return Health.up().withDetail("pending", pendingCount).build();
    }
}
```


---

## 10. 设计总结

### 10.1 架构特点

| 特性 | 实现方式 | 优势 |
|------|----------|------|
| **高性能** | 虚拟线程 + 批量操作 + 索引优化 | 支持高并发任务处理 |
| **高可用** | Server无状态 + Worker水平扩展 | 无单点故障 |
| **强一致** | Redisson RLock 分布式锁 | 避免任务重复执行 |
| **可扩展** | 动态分表 + 多任务类型 | 支持海量任务存储 |
| **易运维** | 配置热更新 + 健康检查 | 降低运维成本 |

### 10.2 核心流程图

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                            任务完整生命周期                                   │
└─────────────────────────────────────────────────────────────────────────────┘

  Client                    Server                    Worker
    │                         │                         │
    │  1. 创建任务             │                         │
    │ ───────────────────────▶│                         │
    │                         │                         │
    │                         │ 2. 存储任务              │
    │                         │ (分表路由)               │
    │                         │                         │
    │                         │◀─────────────────────── │ 3. 拉取任务
    │                         │                         │    (RLock加锁)
    │                         │ 4. 返回任务列表          │
    │                         │ ───────────────────────▶│
    │                         │                         │
    │                         │                         │ 5. 执行阶段1
    │                         │                         │    (反射调用)
    │                         │                         │
    │                         │◀─────────────────────── │ 6. 上报结果
    │                         │                         │    (有下一阶段)
    │                         │                         │
    │                         │ 7. 更新任务              │
    │                         │ status=PENDING          │
    │                         │ stage=阶段2             │
    │                         │                         │
    │                         │◀─────────────────────── │ 8. 再次拉取
    │                         │                         │
    │                         │ ───────────────────────▶│ 9. 执行阶段2
    │                         │                         │
    │                         │                         │    ...
    │                         │                         │
    │                         │◀─────────────────────── │ N. 最终上报
    │                         │                         │    (无下一阶段)
    │                         │                         │
    │                         │ N+1. 更新任务           │
    │                         │ status=SUCCESS          │
    │                         │                         │
```

### 10.3 与原方案对比

| 对比项 | 原方案 | 新方案 | 改进点 |
|--------|--------|--------|--------|
| 并发控制 | 数据库乐观锁 | Redisson RLock | 更强一致性，避免CAS竞争 |
| 锁粒度 | 行级锁 | 任务类型级锁 | 减少锁冲突，提升吞吐 |
| 模块结构 | 过度分层 | 精简四层 | 降低复杂度 |
| 配置管理 | 分散 | 统一配置表 | 便于管理 |
| 分表策略 | 保留 | 保留 | 游标滚动分表 |
| 优先级 | 保留 | 保留 | orderTime = modifyTime - priority |

### 10.4 适用场景

✅ **适合**：
- 异步任务处理（文件处理、数据同步、消息推送）
- 多阶段工作流（审批流程、订单处理）
- 定时任务调度
- 批量数据处理

❌ **不适合**：
- 实时性要求极高（< 100ms）的场景
- 需要事务强一致的场景
- 任务间有复杂依赖关系的场景（建议用工作流引擎）

---

## 附录 A：建表脚本

```sql
-- 1. 任务配置表
CREATE TABLE `t_schedule_config` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `task_type` VARCHAR(64) NOT NULL COMMENT '任务类型',
    `display_name` VARCHAR(128) COMMENT '显示名称',
    `schedule_limit` INT NOT NULL DEFAULT 100,
    `schedule_interval_ms` BIGINT NOT NULL DEFAULT 5000,
    `max_processing_time_ms` BIGINT NOT NULL DEFAULT 300000,
    `default_max_retries` INT NOT NULL DEFAULT 3,
    `default_retry_interval_ms` BIGINT NOT NULL DEFAULT 10000,
    `partition_threshold` INT NOT NULL DEFAULT 5000000,
    `enabled` TINYINT NOT NULL DEFAULT 1,
    `created_at` BIGINT NOT NULL,
    `updated_at` BIGINT NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_task_type` (`task_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 2. 分表游标表
CREATE TABLE `t_schedule_pos` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `task_type` VARCHAR(64) NOT NULL,
    `begin_pos` INT NOT NULL DEFAULT 1,
    `end_pos` INT NOT NULL DEFAULT 1,
    `created_at` BIGINT NOT NULL,
    `updated_at` BIGINT NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_task_type` (`task_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 3. 任务表模板（按需创建）
-- 表名: t_{task_type}_task_{partition}
CREATE TABLE `t_file_processor_task_1` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `task_id` VARCHAR(128) NOT NULL,
    `user_id` VARCHAR(64) NOT NULL,
    `task_type` VARCHAR(64) NOT NULL,
    `current_stage` VARCHAR(64) NOT NULL,
    `context` JSON NOT NULL,
    `status` TINYINT NOT NULL DEFAULT 1,
    `priority` INT NOT NULL DEFAULT 50,
    `order_time` BIGINT NOT NULL,
    `executor_id` VARCHAR(64) DEFAULT NULL,
    `locked_at` BIGINT DEFAULT NULL,
    `max_retries` INT NOT NULL DEFAULT 3,
    `retry_interval_ms` BIGINT NOT NULL DEFAULT 10000,
    `current_retry` INT NOT NULL DEFAULT 0,
    `schedule_log` JSON DEFAULT NULL,
    `error_msg` VARCHAR(1024) DEFAULT NULL,
    `created_at` BIGINT NOT NULL,
    `updated_at` BIGINT NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_task_id` (`task_id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_status_order` (`status`, `order_time`),
    KEY `idx_executor_locked` (`executor_id`, `locked_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

---

## 附录 B：10条测试用例

| # | 场景 | 输入 | 预期结果 |
|---|------|------|----------|
| 1 | 创建普通任务 | taskType=FileProcessor, priority=50 | 任务创建成功，status=PENDING |
| 2 | 创建高优先级任务 | priority=200 | orderTime = now - 200，排序靠前 |
| 3 | Worker拉取任务 | limit=10 | 返回最多10条，按orderTime升序 |
| 4 | 并发拉取（2个Worker） | 同时请求 | 只有1个Worker获得锁并拉取成功 |
| 5 | 任务进入下一阶段 | nextStage=processContent | status=PENDING，stage更新 |
| 6 | 任务执行成功 | 无nextStage | status=SUCCESS |
| 7 | 任务失败可重试 | currentRetry=1, maxRetries=3 | status=PENDING，currentRetry=2 |
| 8 | 任务失败不可重试 | currentRetry=3, maxRetries=3 | status=FAILED |
| 9 | 超时检测 | lockedAt超过maxProcessingTime | 触发重试或标记失败 |
| 10 | 分表扩容 | 当前表行数>阈值 | 创建新表，endPos+1 |
