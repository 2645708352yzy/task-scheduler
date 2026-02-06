@echo off
echo ============================================
echo TaskScheduler 停止脚本
echo ============================================
echo.

echo [1/2] 正在停止MySQL...
docker-compose down
echo [1/2] MySQL已停止 ✓
echo.

echo [2/2] 提示:
echo   Server和Worker运行在独立窗口中，请手动关闭以下窗口:
echo     - TaskScheduler Server
echo     - Worker Print
echo     - Worker Face
echo.
echo   或者使用任务管理器结束Java进程。
echo.
pause
