# TaskScheduler-多阶段任务+定时任务调度框架

## 项目简介

TaskScheduler 是一个 Java 实现的异步任务调度框架，面向"多阶段任务处理"场景，提供任务创建、状态追踪、自动重试、优先级调度等核心能力。

系统采用 `Server-Worker` 架构：Server 负责统一调度与持久化管理，Worker 以 Pull 模式拉取任务执行。

目前已支持：
- **Print任务**：简单的打印任务，演示多阶段任务编排
- **Face任务**：人脸识别任务（数据预处理→模型训练→模型验证），结合Python实现

## 核心特性

- **多阶段任务编排**：任务按阶段推进，阶段间通过 `context` 做参数与结果传递
- **长轮询 Pull**：Worker 在无任务时挂起等待通知，降低空轮询与 DB 空查
- **优先级调度**：基于 `orderTime = baseTime - priority` 的排序策略
- **动态分表**：按任务量滚动分表，分离冷热数据
- **故障恢复**：超时检测 + 指数退避重试

## 技术栈

- **Java 21** + **Spring Boot 3.2.0**
- **MyBatis 3.0.3** - ORM 框架
- **MySQL 8.x** - 数据存储（Docker运行）
- **Python 3.x** - Face任务处理

## 快速开始（一键启动）

### 环境要求

- Docker Desktop 或 Docker Engine（用于运行MySQL）
- Maven 3.6+
- JDK 21+
- Python 3.x + pip（用于Face任务和任务生成器）

### 一键启动

**Windows:**
```powershell
.\start-all.bat
```

**Linux/Mac:**
```bash
chmod +x start-all.sh
./start-all.sh
```

启动完成后：
- **MySQL**: localhost:3306 (root/12345678)
- **Server API**: http://localhost:8080
- **Druid监控**: http://localhost:8080/druid (admin/admin)

### 启动任务生成器

新开一个终端：

**方式一：Java版（推荐，无需Python）**

```bash
cd scheduler-server
mvn exec:java -Dexec.mainClass="com.scheduler.server.generator.TaskGenerator"
```

或在IDE中直接运行 `TaskGenerator.java` 的 main 方法。

**方式二：Python版**

```bash
# 安装依赖
pip install requests

# 启动任务生成器
cd task-generator
python task_generator.py
```

任务生成频率：
- **Print任务**：每5秒生成3个
- **Face任务**：每15秒生成1个

### 停止服务

**Windows:**
```powershell
.\stop-all.bat
```

**Linux/Mac:**
```bash
./stop-all.sh
```

## 手动启动（分步）

如果你想手动控制每个步骤：

### 1. 启动MySQL（Docker）

```bash
docker-compose up -d

# 等待MySQL就绪
docker exec task-scheduler-mysql mysqladmin ping -p12345678
```

### 2. 构建项目

```bash
mvn clean install -DskipTests
```

### 3. 启动Server

```bash
cd scheduler-server
mvn spring-boot:run
```

### 4. 启动Workers（各开一个终端）

```bash
# Print Worker
cd scheduler-worker
mvn spring-boot:run -Dspring-boot.run.profiles=print

# Face Worker（另一个终端）
cd scheduler-worker
mvn spring-boot:run -Dspring-boot.run.profiles=face
```

### 5. 启动任务生成器（可选）

**Java版（推荐）：**
```bash
cd scheduler-server
mvn exec:java -Dexec.mainClass="com.scheduler.server.generator.TaskGenerator"
```

**Python版：**
```bash
cd task-generator
pip install requests
python task_generator.py
```

## 项目结构

```
task-scheduler/
├── scheduler-common/        # 公共模块
├── scheduler-core/          # 核心模块
├── scheduler-server/        # Server端
│   └── src/main/resources/sql/
│       ├── schema.sql       # 数据库表结构
│       └── data.sql         # 初始数据(Print+Face)
├── scheduler-worker/        # Worker端
├── task-generator/          # 定时任务生成器（Python版）
│   └── task_generator.py
├── scheduler-server/src/test/java/com/scheduler/server/generator/
│   └── TaskGenerator.java   # 定时任务生成器（Java版）
├── Face-Recongnition/       # 人脸识别Python代码
│   ├── requirements.txt     # Python依赖
│   └── face_task_executor.py
├── docker-compose.yml       # MySQL Docker配置
├── start-all.bat            # Windows一键启动
├── start-all.sh             # Linux/Mac一键启动
├── stop-all.bat             # Windows停止脚本
├── stop-all.sh              # Linux/Mac停止脚本
└── README.md
```

## API接口

### 创建任务

```bash
# 创建Print任务
curl -X POST http://localhost:8080/api/v1/tasks \
  -H "Content-Type: application/json" \
  -d '{
    "userId": "user001",
    "taskType": "Print",
    "priority": 50,
    "context": "{\"message\": \"Hello World\"}"
  }'

# 创建Face任务
curl -X POST http://localhost:8080/api/v1/tasks \
  -H "Content-Type: application/json" \
  -d '{
    "userId": "user001",
    "taskType": "Face",
    "priority": 80,
    "context": "{\"dataDir\": \"data/nezha\", \"testDir\": \"test/nezha\", \"modelType\": \"shrink\"}"
  }'
```

### 查询任务

```bash
curl http://localhost:8080/api/v1/tasks/{taskId}
```

### 分页查询任务列表

```bash
curl "http://localhost:8080/api/v1/tasks?userId=user001&taskType=Print&page=1&pageSize=10"
```

## 系统架构

```
┌─────────────────┐
│  Task Generator │  (Python脚本，定时产生任务)
│   (Optional)    │
└────────┬────────┘
         │ HTTP POST /api/v1/tasks
         ▼
┌─────────────────┐     ┌─────────────────┐
│  Scheduler      │────▶│  Scheduler      │
│  Server         │     │  Worker (Print) │
│  (Java)         │     │  (Java)         │
│  Port: 8080     │     │                 │
└────────┬────────┘     └─────────────────┘
         │
         │              ┌─────────────────┐
         └─────────────▶│  Scheduler      │
            HTTP Pull   │  Worker (Face)  │
                        │  (Java + Python)│
                        └─────────────────┘
         │
         ▼
┌─────────────────┐
│     MySQL       │  (Docker)
│  root/12345678  │
│   Port: 3306    │
└─────────────────┘
```

## 配置说明

### 数据库配置

默认使用Docker运行的MySQL：
- URL: `jdbc:mysql://localhost:3306/task_scheduler`
- 用户名: `root`
- 密码: `12345678`

如需修改，请编辑：
- `scheduler-server/src/main/resources/application.yml`
- `docker-compose.yml`

### Face任务配置

Face任务需要在Worker所在机器安装Python依赖：

```bash
cd Face-Recongnition
pip install -r requirements.txt
```

配置项（在 `scheduler-worker/src/main/resources/application.yml`）：
```yaml
face:
  python:
    path: python              # Python解释器路径
  script:
    path: Face-Recongnition/face_task_executor.py
  working:
    dir: Face-Recongnition
  output:
    dir: /tmp/face-results    # 输出目录
```

## 许可证

MIT License
