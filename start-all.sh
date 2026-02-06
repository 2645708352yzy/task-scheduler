#!/bin/bash

# TaskScheduler 一键启动脚本

set -e

echo "============================================"
echo "TaskScheduler 一键启动脚本"
echo "============================================"
echo

# 检查Docker是否安装
if ! command -v docker &> /dev/null; then
    echo "[错误] Docker未安装，请先安装Docker"
    exit 1
fi

# 检查Docker是否运行
if ! docker info &> /dev/null; then
    echo "[错误] Docker未运行，请启动Docker服务"
    exit 1
fi

echo "[1/6] 正在启动MySQL..."
docker-compose down 2>/dev/null || true
docker-compose up -d
if [ $? -ne 0 ]; then
    echo "[错误] MySQL启动失败"
    exit 1
fi
echo "[1/6] MySQL容器已启动，等待就绪..."
echo "    账号: root"
echo "    密码: 12345678"
echo "    端口: 3306"
echo

# 等待MySQL就绪
echo "[2/6] 等待MySQL数据库就绪..."
retries=0
while ! docker exec task-scheduler-mysql mysqladmin ping -p12345678 > /dev/null 2>&1; do
    retries=$((retries + 1))
    if [ $retries -gt 30 ]; then
        echo "[错误] MySQL启动超时"
        exit 1
    fi
    echo "    等待中... ($retries/30)"
    sleep 2
done
echo "[2/6] MySQL已就绪 ✓"
echo

# 给数据库一点初始化时间
echo "[3/6] 等待数据库初始化..."
sleep 5
echo "[3/6] 数据库初始化完成 ✓"
echo

echo "[4/6] 正在构建项目..."
mvn clean install -DskipTests -q
if [ $? -ne 0 ]; then
    echo "[错误] 项目构建失败"
    exit 1
fi
echo "[4/6] 项目构建完成 ✓"
echo

echo "[5/6] 正在启动 Scheduler Server..."
cd scheduler-server
mvn spring-boot:run > ../server.log 2>&1 &
SERVER_PID=$!
cd ..
echo "[5/6] Server启动中(PID: $SERVER_PID)，等待就绪..."

# 等待Server就绪
retries=0
while ! curl -s http://localhost:8080/actuator/health 2>/dev/null | grep -q "UP"; do
    retries=$((retries + 1))
    if [ $retries -gt 30 ]; then
        echo "[警告] Server启动超时，请手动检查日志: tail -f server.log"
        break
    fi
    echo "    等待中... ($retries/30)"
    sleep 2
done

if [ $retries -le 30 ]; then
    echo "[5/6] Server已就绪 ✓"
fi
echo

echo "[6/6] 正在启动 Workers..."
cd scheduler-worker
mvn spring-boot:run -Dspring-boot.run.profiles=print > ../worker-print.log 2>&1 &
PRINT_PID=$!
echo "    Worker Print 已启动 (PID: $PRINT_PID)"

sleep 3

mvn spring-boot:run -Dspring-boot.run.profiles=face > ../worker-face.log 2>&1 &
FACE_PID=$!
echo "    Worker Face 已启动 (PID: $FACE_PID)"
cd ..
echo "[6/6] Workers已启动 ✓"
echo

echo "============================================"
echo "所有服务已启动！"
echo "============================================"
echo
echo "服务访问地址:"
echo "  - Server API:     http://localhost:8080"
echo "  - Health Check:   http://localhost:8080/actuator/health"
echo "  - Druid监控:      http://localhost:8080/druid (admin/admin)"
echo
echo "日志文件:"
echo "  - Server日志:     tail -f server.log"
echo "  - Print Worker:   tail -f worker-print.log"
echo "  - Face Worker:    tail -f worker-face.log"
echo
echo "任务生成:"
echo "  请手动运行: python task-generator/task_generator.py"
echo "  或执行:"
echo "    cd task-generator"
echo "    pip install requests"
echo "    python task_generator.py"
echo
echo "停止服务:"
echo "  - 停止Server:     kill $SERVER_PID"
echo "  - 停止Workers:    kill $PRINT_PID $FACE_PID"
echo "  - 停止MySQL:      docker-compose down"
echo
echo "进程ID已保存到: .pids"
echo "$SERVER_PID $PRINT_PID $FACE_PID" > .pids
