#!/bin/bash

echo "============================================"
echo "TaskScheduler 停止脚本"
echo "============================================"
echo

echo "[1/2] 正在停止MySQL..."
docker-compose down
echo "[1/2] MySQL已停止 ✓"
echo

# 尝试从.pids文件读取进程ID并停止
if [ -f .pids ]; then
    echo "[2/2] 正在停止Server和Workers..."
    for pid in $(cat .pids); do
        if kill -0 $pid 2>/dev/null; then
            kill $pid 2>/dev/null
            echo "    已停止进程: $pid"
        fi
    done
    rm .pids
    echo "[2/2] Server和Workers已停止 ✓"
else
    echo "[2/2] 提示:"
    echo "  请手动停止Server和Worker进程:"
    echo "    pkill -f 'scheduler-server'"
    echo "    pkill -f 'scheduler-worker'"
fi
echo

echo "============================================"
echo "所有服务已停止"
echo "============================================"
