package com.scheduler.server.generator;

import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 定时任务生成器
 * 独立于Spring运行，用于定时创建Print和Face任务
 *
 * 使用方式:
 * 1. 确保Server已启动 (http://localhost:8080)
 * 2. 运行: mvn exec:java -pl scheduler-server -Dexec.mainClass="com.scheduler.server.generator.TaskGenerator"
 *    或直接在IDE中运行main方法
 */
public class TaskGenerator {

    private static final String SERVER_URL = "http://localhost:8080";
 private static final String CREATE_TASK_API = SERVER_URL + "/api/v1/tasks";

    // Print任务配置：每5秒执行，每次创建3个
    private static final int PRINT_INTERVAL_SECONDS = 5;
    private static final int PRINT_BATCH_SIZE = 3;

    // Face任务配置：每15秒执行，每次创建1个
    private static final int FACE_INTERVAL_SECONDS = 15;
    private static final int FACE_BATCH_SIZE = 1;

    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);
    private final Random random = new Random();
    private final AtomicInteger printBatchCounter = new AtomicInteger(0);
    private final AtomicInteger faceBatchCounter = new AtomicInteger(0);

    public static void main(String[] args) {
        System.out.println("========================================");
        System.out.println("TaskGenerator 启动");
        System.out.println("Server URL: " + SERVER_URL);
        System.out.println("Print任务: 每" + PRINT_INTERVAL_SECONDS + "秒创建" + PRINT_BATCH_SIZE + "个");
        System.out.println("Face任务: 每" + FACE_INTERVAL_SECONDS + "秒创建" + FACE_BATCH_SIZE + "个");
        System.out.println("========================================");
        System.out.println();

        TaskGenerator generator = new TaskGenerator();
        generator.start();

        // 添加关闭钩子
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\n正在关闭 TaskGenerator...");
            generator.stop();
        }));
    }

    /**
     * 启动任务生成器
     */
    public void start() {
        // 等待Server就绪
        waitForServer();

        // 启动Print任务定时器
        scheduler.scheduleAtFixedRate(
            this::generatePrintTasks,
            0,
            PRINT_INTERVAL_SECONDS,
            TimeUnit.SECONDS
        );

        // 启动Face任务定时器
        scheduler.scheduleAtFixedRate(
            this::generateFaceTasks,
            0,
            FACE_INTERVAL_SECONDS,
            TimeUnit.SECONDS
        );

        System.out.println("TaskGenerator 已启动，按 Ctrl+C 停止");
    }

    /**
     * 停止任务生成器
     */
    public void stop() {
        scheduler.shutdown();
        try {
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            scheduler.shutdownNow();
        }
    }

    /**
     * 生成Print任务
     */
    private void generatePrintTasks() {
        int batchNum = printBatchCounter.incrementAndGet();
        System.out.println("[Print] 开始生成任务批次 #" + batchNum);

        int successCount = 0;
        for (int i = 1; i <= PRINT_BATCH_SIZE; i++) {
            if (createPrintTask(batchNum, i)) {
                successCount++;
            }
            sleep(100); // 间隔100ms
        }

        System.out.println("[Print] 批次 #" + batchNum + " 完成: " + successCount + "/" + PRINT_BATCH_SIZE + " 成功");
    }

    /**
     * 生成Face任务
     */
    private void generateFaceTasks() {
        int batchNum = faceBatchCounter.incrementAndGet();
        System.out.println("[Face] 开始生成任务批次 #" + batchNum);

        int successCount = 0;
        for (int i = 1; i <= FACE_BATCH_SIZE; i++) {
 if (createFaceTask(batchNum, i)) {
                successCount++;
            }
            sleep(100);
        }

        System.out.println("[Face] 批次 #" + batchNum + " 完成: " + successCount + "/" + FACE_BATCH_SIZE + " 成功");
    }

    /**
     * 创建Print任务
     */
    private boolean createPrintTask(int batchNum, int taskNum) {
        String json = String.format(
            "{\"userId\":\"user_print_%d\",\"taskType\":\"Print\",\"priority\":%d,\"context\":\"{\\\"message\\\":\\\"Print task batch %d - %d\\\",\\\"batchNum\\\":%d,\\\"taskNum\\\":%d}\"}",
            batchNum,
            random.nextInt(100) + 1,
            batchNum, taskNum,
            batchNum, taskNum
        );

        String result = postJson(CREATE_TASK_API, json);
        if (result != null && result.contains("\"code\":0")) {
            System.out.println("[Print] 任务创建成功: " + extractTaskId(result));
            return true;
        } else {
            System.err.println("[Print] 任务创建失败: " + result);
            return false;
        }
    }

    /**
     * 创建Face任务
     */
    private boolean createFaceTask(int batchNum, int taskNum) {
        String[] dataDirs = {"nezha", "taiyi", "aobing", "difa"};
        String dataDir = dataDirs[random.nextInt(dataDirs.length)];

        String json = String.format(
            "{\"userId\":\"user_face_%d\",\"taskType\":\"Face\",\"priority\":%d,\"context\":\"{\\\"dataDir\\\":\\\"data/%s\\\",\\\"testDir\\\":\\\"test/%s\\\",\\\"modelType\\\":\\\"shrink\\\",\\\"batchNum\\\":%d,\\\"taskNum\\\":%d}\"}",
            batchNum,
            random.nextInt(50) + 50, // Face任务优先级50-100
            dataDir, dataDir,
            batchNum, taskNum
        );

        String result = postJson(CREATE_TASK_API, json);
        if (result != null && result.contains("\"code\":0")) {
            System.out.println("[Face] 任务创建成功: " + extractTaskId(result));
            return true;
        } else {
            System.err.println("[Face] 任务创建失败: " + result);
            return false;
        }
    }

    /**
     * 发送POST请求
     */
    private String postJson(String urlStr, String json) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Accept", "application/json");
            conn.setDoOutput(true);
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);

            // 发送请求体
            conn.getOutputStream().write(json.getBytes(StandardCharsets.UTF_8));

            // 读取响应
            int responseCode = conn.getResponseCode();
            if (responseCode == 200) {
                return new String(conn.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            } else {
                return new String(conn.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (Exception e) {
            System.err.println("HTTP请求异常: " + e.getMessage());
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    /**
     * 从响应中提取任务ID
     */
    private String extractTaskId(String response) {
        try {
            // 简单提取data字段
            int start = response.indexOf("\"data\":\"");
            if (start != -1) {
                start += 8;
                int end = response.indexOf("\"", start);
                if (end != -1) {
                    return response.substring(start, end);
                }
            }
        } catch (Exception e) {
            // 忽略解析错误
        }
        return "unknown";
    }

    /**
     * 等待Server就绪
     */
    private void waitForServer() {
        System.out.println("等待Server就绪...");
        String healthUrl = SERVER_URL + "/actuator/health";

        for (int i = 0; i < 30; i++) {
            try {
                URL url = new URL(healthUrl);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(2000);
                conn.setReadTimeout(2000);

                int code = conn.getResponseCode();
                conn.disconnect();

                if (code == 200) {
                    System.out.println("Server已就绪!");
                    return;
                }
            } catch (Exception e) {
                // 忽略异常，继续等待
            }

            System.out.println("  等待中... (" + (i + 1) + "/30)");
            sleep(2000);
        }

        System.err.println("警告: Server等待超时，将继续尝试运行...");
    }

    /**
     * 休眠
     */
    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
