# TaskScheduler 长轮询 Pull 方案详细设计

## 1. 背景与目标

当前系统采用 Server-Worker 架构，Worker 通过 `POST /api/v1/tasks/acquire` 拉取任务执行。为了进一步降低空转请求、提升任务到达后的触达速度，本方案参考 Kafka 的 Pull 模式，将“短轮询”升级为“长轮询 Pull”。

**目标**
- Worker 仍保持 Pull 模式，不引入 Server 主动 Push 任务的强耦合。
- 在无任务时降低无效请求与数据库查询次数。
- 在有新任务时缩短从入库到 Worker 获取的延迟。
- 兼容现有 REST API，尽量最小化改动范围。

**非目标**
- 不改造为 Netty 自定义协议或 gRPC 双向流。
- 不改变任务状态机与锁定语义（仍以数据库状态+分布式锁保证不重复拉取）。

## 2. 现状与问题

当前 Worker 以固定间隔（例如 5s）轮询：
- 无任务时：请求仍会产生，Server 仍会查库并返回空，造成网络与 DB 压力。
- 有任务时：平均额外等待约为轮询间隔的一半。

## 3. 方案总览

方案核心是把 acquire 变成 Kafka 风格的 `poll(timeout)`：
- Worker 发起一次 acquire 请求，携带 `waitTimeMs`。
- Server 先快速尝试获取任务：
  - 若有任务：立即返回。
  - 若无任务：将请求挂起，直到出现新任务通知或超时。
- **前提：Server 单实例部署。**
- 新任务创建成功后，在同一进程内触发通知，唤醒挂起请求，让其再次尝试获取并返回。

```mermaid
flowchart LR
  C[Client] --> S[Server]
  W[Worker] -->|acquire wait| S
  S --> DB[MySQL]
  C -->|create task| S
  S -->|notify taskType| S
```

## 4. 接口与协议设计

### 4.1 Acquire 请求字段扩展

在 `scheduler-common` 的 `TaskAcquireRequest` 中新增字段：
- `waitTimeMs`: Long，长轮询等待时间（毫秒）
  - `0` 表示不等待，等价于当前“立即返回空列表”的行为
  - 建议默认值 `20000`（20s），由 Worker 配置驱动

示例请求：
```json
{
  "taskType": "FileProcessor",
  "executorId": "worker-1",
  "batchSize": 10,
  "lockWaitTimeMs": 1000,
  "lockLeaseTimeMs": 30000,
  "waitTimeMs": 20000
}
```

### 4.2 Acquire 响应语义

响应仍为任务列表：
- 有任务：返回 `count > 0`
- 无任务：可能来自两种情况
  - 超时：等待 `waitTimeMs` 后仍无任务
  - 快速空：`waitTimeMs=0` 或参数不允许等待

为了让 Worker 行为可控，约定：
- **任务列表为空时，Worker 立即发起下一次 `poll`（不额外 sleep）**
- **只有当网络异常或服务不可用时，Worker 才做退避 sleep**

## 5. Server 端详细设计

### 5.1 关键点

Server 端要同时满足两件事：
- 不占用业务线程长期阻塞（否则长轮询会耗尽线程）
- 能在新任务到达时唤醒挂起请求

建议实现方式：
- 控制层使用 Spring MVC 异步返回（例如 `DeferredResult`）
- 单实例前提下，使用进程内通知作为“新任务到达”信号源

### 5.2 处理流程

```mermaid
sequenceDiagram
  participant W as Worker
  participant S as Server
  participant DB as MySQL

  W->>S: acquire waitTimeMs
  S->>DB: tryAcquire query
  alt got tasks
    DB-->>S: tasks
    S-->>W: tasks
  else no tasks
    DB-->>S: empty
    Note over S: hold request in memory
    alt notify arrives in process
      S->>DB: tryAcquire again
      DB-->>S: tasks or empty
      S-->>W: tasks or empty
    else timeout
      S-->>W: empty
    end
  end
```

### 5.3 内存结构

按 `taskType` 维度维护挂起请求队列：
- `pendingContexts: Map<String, Queue<PendingRequest>>`

`PendingRequest` 需要保存：
- `taskType`
- `executorId`
- `batchSize`
- `lockWaitTimeMs`
- `lockLeaseTimeMs`
- `deferredResult`

这样在收到通知后，Server 能对每个挂起请求执行一次 `tryAcquire`，真正拿到任务后再返回给对应 Worker。

### 5.4 通知机制

前提：Server 单实例部署，因此不需要跨实例的消息总线。

当任务创建成功后，在同一进程内触发通知：
- 触发点：任务写入数据库并成功提交事务之后
- 参数：`taskType`

通知处理逻辑：
- 取出该 `taskType` 对应的等待队列
- 逐个触发 `tryAcquire`，拿到任务的请求立即返回

事务顺序约定：
- 必须在事务提交后再通知，避免“通知先到、DB 还查不到”的空唤醒

### 5.5 惊群控制策略

Kafka 也会通过批量与分区降低惊群。这里可选实现：
- **唤醒限额**：每次通知最多处理 `N` 个挂起请求（例如 `N=10`），避免一次通知唤醒过多请求。
- **Worker 侧随机抖动**：当连续空结果过多时，随机 sleep `0-100ms`，降低同一时刻的争抢。

### 5.6 超时与清理

挂起请求必须处理以下生命周期：
- 超时回调：返回空列表
- 完成回调：从 `pendingContexts` 中移除
- Server 关闭：不强制保证，依赖客户端超时重试

## 6. Worker 端详细设计

### 6.1 拉取循环

Worker 不再使用固定间隔定时器，而是使用“持续 poll”：
- 先根据 `maxConcurrentTasks - currentExecutingTasks` 计算可用槽位
- 有槽位则发起 acquire
- 返回任务则提交执行
- 返回空则立即下一次 poll
- 网络异常则按 `retryDelayMs` 退避

### 6.2 超时配置建议

Worker 的 HTTP `readTimeoutMs` 必须大于 `waitTimeMs`：
- `waitTimeMs=20000`
- `readTimeoutMs=30000` 或更大

## 7. 一致性与幂等语义

本方案不改变现有一致性策略：
- Server 单实例前提下，Server 端通过 `taskType` 粒度的进程内互斥锁保证同一时刻只有一个获取者执行“查+锁定”关键区。
- `batchLock` 将任务从 `PENDING` 原子更新到 `EXECUTING`，并写入 `executorId` 与 `lockedAt`。
- Worker 上报执行结果时仍走现有 `update` 逻辑。

## 8. 兼容性与迁移步骤

建议按以下步骤灰度：
- Step 1：后端支持 `waitTimeMs` 字段，默认值为 `0`（不影响现有 Worker）。
- Step 2：Worker 端配置开启长轮询，将 `waitTimeMs` 设为 10-20s。
- Step 3：观察指标（DB QPS、空 acquire 比例、平均获取延迟），逐步扩大开启范围。
- Step 4：将原 `poll-interval-ms` 的含义调整为 `waitTimeMs`，并保持向后兼容。

## 9. 关键指标与预期收益

预期变化（以大量空闲时段为主）：
- 空 acquire 请求数显著下降（从固定频率降为约 `1 / waitTimeMs` 量级）
- DB `findPendingTasks` 空查次数显著下降
- 任务到达后的拉取延迟从“秒级平均”降低到“接近实时”

## 10. 用例与预期结果

假定 `taskType=FileProcessor`，`waitTimeMs=20000`，`batchSize=10`：

1. 无任务，单 Worker 发起 acquire：Server 挂起，约 20s 超时返回空列表。
2. 无任务，1000 Worker 发起 acquire：Server 维持挂起连接，DB 不被频繁空查打爆。
3. Worker 发起 acquire 后 3s 内有任务入库：Server 在同一进程内触发通知后返回任务，延迟约为几十毫秒到数百毫秒。
4. 短时间入库 100 个任务：多次唤醒后分批被多个 Worker 拉走，单次最多返回 `batchSize`。
5. 多 Worker 并发拉同一 `taskType`：分布式锁保证不会出现同一任务被重复锁定为 EXECUTING。
6. 进程内通知未触发（例如创建入口异常提前返回）：长轮询会在超时后重试，最多延迟一个 `waitTimeMs` 周期。
7. Server 重启：挂起请求断开，Worker 侧会在网络异常后退避并重连。
8. Worker 超过最大并发：可用槽位为 0，Worker 进入短暂等待，不再发起 acquire。
9. DB 短暂抖动导致 tryAcquire 异常：Server 返回错误，Worker 退避重试，不影响任务正确性。
10. 任务创建非常频繁：通知触发频繁，建议启用“唤醒限额”与 Worker 随机抖动以降低争抢开销。

## 11. 备选方案简要对比

- 继续短轮询：实现简单，但空转严重、平均延迟高。
- HTTP 长轮询 Pull：实现成本中等，兼容 REST，收益明显。
- Netty 自定义协议：性能更高，但协议与运维复杂度显著上升，不适合 v1 快速迭代阶段。
- gRPC 双向流：兼具长连接与双向能力，但引入新通信栈，改造范围大于本方案。

