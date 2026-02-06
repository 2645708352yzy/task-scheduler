#!/usr/bin/env python3
"""
TaskScheduler 任务生成器
定时向Server发送请求创建Print和Face任务
"""

import os
import time
import random
import requests
import logging
import json
from datetime import datetime

# 配置日志
logging.basicConfig(
    level=logging.INFO,
    format='%(asctime)s - %(levelname)s - %(message)s'
)
logger = logging.getLogger(__name__)

# 从环境变量读取配置
SERVER_URL = os.getenv('SERVER_URL', 'http://localhost:8080')
PRINT_INTERVAL = int(os.getenv('PRINT_INTERVAL', '5'))  # Print任务生成间隔(秒)
PRINT_BATCH_SIZE = int(os.getenv('PRINT_BATCH_SIZE', '3'))  # Print任务批次大小
FACE_INTERVAL = int(os.getenv('FACE_INTERVAL', '15'))  # Face任务生成间隔(秒)
FACE_BATCH_SIZE = int(os.getenv('FACE_BATCH_SIZE', '1'))  # Face任务批次大小

# API端点
CREATE_TASK_URL = f"{SERVER_URL}/api/v1/tasks"


def create_print_task(batch_num, task_num):
    """创建Print任务"""
    task_data = {
        "userId": f"user_print_{batch_num}",
        "taskType": "Print",
        "priority": random.randint(1, 100),
        "context": json.dumps({
            "message": f"Print task batch {batch_num} - {task_num}",
            "timestamp": datetime.now().isoformat(),
            "batchNum": batch_num,
            "taskNum": task_num
        })
    }
    
    try:
        response = requests.post(
            CREATE_TASK_URL,
            json=task_data,
            timeout=10,
            headers={"Content-Type": "application/json"}
        )
        if response.status_code == 200:
            result = response.json()
            if result.get("code") == 0:
                logger.info(f"✅ Print任务创建成功: {result.get('data')}")
                return True
            else:
                logger.warning(f"⚠️ Print任务创建失败: {result.get('message')}")
        else:
            logger.warning(f"⚠️ Print任务创建失败: HTTP {response.status_code}")
    except Exception as e:
        logger.error(f"❌ Print任务创建异常: {e}")
    return False


def create_face_task(batch_num, task_num):
    """创建Face任务"""
    # Face任务使用示例数据目录
    data_dirs = ["nezha", "taiyi", "aobing", "difa"]
    data_dir = random.choice(data_dirs)
    
    task_data = {
        "userId": f"user_face_{batch_num}",
        "taskType": "Face",
        "priority": random.randint(50, 100),  # Face任务优先级稍高
        "context": json.dumps({
            "dataDir": f"data/{data_dir}",
            "testDir": f"test/{data_dir}",
            "modelType": "shrink",
            "batchNum": batch_num,
            "taskNum": task_num,
            "timestamp": datetime.now().isoformat()
        })
    }
    
    try:
        response = requests.post(
            CREATE_TASK_URL,
            json=task_data,
            timeout=10,
            headers={"Content-Type": "application/json"}
        )
        if response.status_code == 200:
            result = response.json()
            if result.get("code") == 0:
                logger.info(f"✅ Face任务创建成功: {result.get('data')}")
                return True
            else:
                logger.warning(f"⚠️ Face任务创建失败: {result.get('message')}")
        else:
            logger.warning(f"⚠️ Face任务创建失败: HTTP {response.status_code}")
    except Exception as e:
        logger.error(f"❌ Face任务创建异常: {e}")
    return False


def wait_for_server():
    """等待Server启动"""
    logger.info(f"⏳ 等待Server启动: {SERVER_URL}")
    max_retries = 60
    for i in range(max_retries):
        try:
            response = requests.get(f"{SERVER_URL}/actuator/health", timeout=5)
            if response.status_code == 200:
                logger.info("✅ Server已就绪")
                return True
        except:
            pass
        time.sleep(2)
    logger.error("❌ 等待Server超时")
    return False


def main():
    """主循环"""
    logger.info("=" * 60)
    logger.info("TaskScheduler 任务生成器启动")
    logger.info(f"Server URL: {SERVER_URL}")
    logger.info(f"Print任务: 每{PRINT_INTERVAL}秒生成{PRINT_BATCH_SIZE}个")
    logger.info(f"Face任务: 每{FACE_INTERVAL}秒生成{FACE_BATCH_SIZE}个")
    logger.info("=" * 60)
    
    # 等待Server就绪
    if not wait_for_server():
        return
    
    print_batch = 0
    face_batch = 0
    
    print_next_time = time.time()
    face_next_time = time.time()
    
    while True:
        current_time = time.time()
        
        # 生成Print任务
        if current_time >= print_next_time:
            print_batch += 1
            logger.info(f"📝 生成Print任务批次 #{print_batch}")
            success_count = 0
            for i in range(PRINT_BATCH_SIZE):
                if create_print_task(print_batch, i + 1):
                    success_count += 1
                time.sleep(0.1)  # 间隔100ms避免请求过快
            logger.info(f"📊 Print批次 #{print_batch} 完成: {success_count}/{PRINT_BATCH_SIZE}")
            print_next_time = current_time + PRINT_INTERVAL
        
        # 生成Face任务
        if current_time >= face_next_time:
            face_batch += 1
            logger.info(f"🎭 生成Face任务批次 #{face_batch}")
            success_count = 0
            for i in range(FACE_BATCH_SIZE):
                if create_face_task(face_batch, i + 1):
                    success_count += 1
                time.sleep(0.1)
            logger.info(f"📊 Face批次 #{face_batch} 完成: {success_count}/{FACE_BATCH_SIZE}")
            face_next_time = current_time + FACE_INTERVAL
        
        # 短暂休眠避免CPU空转
        time.sleep(0.5)


if __name__ == "__main__":
    main()
