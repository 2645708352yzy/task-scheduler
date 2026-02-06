package com.scheduler.worker;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.context.annotation.ComponentScan;

/**
 * Worker 应用启动类
 * 
 * Worker 负责从 Server 拉取任务并执行
 */
@Slf4j
@SpringBootApplication(exclude = {DataSourceAutoConfiguration.class})
@ComponentScan(basePackages = {
    "com.scheduler.worker",
    "com.scheduler.common"
})
public class WorkerApplication {
    
    public static void main(String[] args) {
        log.info("启动 TaskScheduler Worker 应用...");
        SpringApplication.run(WorkerApplication.class, args);
        log.info("TaskScheduler Worker 应用启动完成");
    }
}
