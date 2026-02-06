@echo off
chcp 65001 >nul
echo ============================================
echo TaskScheduler 一键启动脚本
echo ============================================
echo.

:: 检查Docker是否安装
docker --version >nul 2>&1
if errorlevel 1 (
    echo [错误] Docker未安装，请先安装Docker Desktop
    exit /b 1
)

:: 检查Docker是否运行
docker info >nul 2>&1
if errorlevel 1 (
    echo [错误] Docker未运行，请启动Docker Desktop
    exit /b 1
)

echo [1/6] 正在启动MySQL...
docker-compose down 2>nul
docker-compose up -d
if errorlevel 1 (
    echo [错误] MySQL启动失败
    exit /b 1
)
echo [1/6] MySQL容器已启动，等待就绪...
echo     账号: root
echo     密码: 12345678
echo     端口: 3306
echo.

:: 等待MySQL就绪
echo [2/6] 等待MySQL数据库就绪...
set /a retries=0
:wait_mysql
ping -n 2 127.0.0.1 >nul
docker exec task-scheduler-mysql mysqladmin ping -p12345678 >nul 2>&1
if errorlevel 1 (
    set /a retries+=1
    if !retries! gtr 30 (
        echo [错误] MySQL启动超时
        exit /b 1
    )
    echo     等待中... (!retries!/30)
    goto wait_mysql
)
echo [2/6] MySQL已就绪 ✓
echo.

:: 给数据库一点初始化时间
echo [3/6] 等待数据库初始化...
ping -n 4 127.0.0.1 >nul
echo [3/6] 数据库初始化完成 ✓
echo.

echo [4/6] 正在构建项目...
call mvn clean install -DskipTests -q
if errorlevel 1 (
    echo [错误] 项目构建失败
    exit /b 1
)
echo [4/6] 项目构建完成 ✓
echo.

echo [5/6] 正在启动 Scheduler Server...
start "TaskScheduler Server" cmd /c "cd scheduler-server && mvn spring-boot:run"
echo [5/6] Server启动中，等待就绪...

:: 等待Server就绪
set /a retries=0
:wait_server
timeout /t 2 /nobreak >nul
curl -s http://localhost:8080/actuator/health 2>nul | findstr "UP" >nul
if errorlevel 1 (
    set /a retries+=1
    if !retries! gtr 30 (
        echo [警告] Server启动超时，请手动检查
        goto start_workers
    )
    echo     等待中... (!retries!/30)
    goto wait_server
)
echo [5/6] Server已就绪 ✓
echo.

:start_workers
echo [6/6] 正在启动 Workers...
start "Worker Print" cmd /c "cd scheduler-worker && mvn spring-boot:run -Dspring-boot.run.profiles=print"
timeout /t 3 /nobreak >nul
start "Worker Face" cmd /c "cd scheduler-worker && mvn spring-boot:run -Dspring-boot.run.profiles=face"
echo [6/6] Workers已启动 ✓
echo.

echo ============================================
echo 所有服务已启动！
echo ============================================
echo.
echo 服务访问地址:
echo   - Server API:     http://localhost:8080
echo   - Health Check:   http://localhost:8080/actuator/health
echo   - Druid监控:      http://localhost:8080/druid (admin/admin)
echo.
echo 任务生成:
echo   请手动运行: python task-generator/task_generator.py
echo   或在新终端中执行:
echo     cd task-generator
echo     pip install requests
echo     python task_generator.py
echo.
echo 停止服务:
echo   - 关闭Server窗口:   点击 Server 终端窗口关闭
echo   - 关闭Worker窗口:   点击 Worker 终端窗口关闭
echo   - 停止MySQL:        docker-compose down
echo.
pause
