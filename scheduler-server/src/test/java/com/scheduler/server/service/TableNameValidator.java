package com.scheduler.server.service;

/**
 * 表名生成验证工具
 * 用于快速验证表名生成逻辑是否正确
 */
public class TableNameValidator {
    
    public static void main(String[] args) {
        TableRouter router = new TableRouter();
        
        System.out.println("=== 表名生成验证 ===\n");
        
        // 测试用例
        testTableName(router, "FileProcessor", 1, "t_fileprocessor_task_1");
        testTableName(router, "EmailSender", 1, "t_emailsender_task_1");
        testTableName(router, "DataProcessor", 2, "t_dataprocessor_task_2");
        testTableName(router, "HTTPProcessor", 1, "t_httpprocessor_task_1");
        testTableName(router, "Simple", 1, "t_simple_task_1");
        
        System.out.println("\n✅ 所有测试通过！");
    }
    
    private static void testTableName(TableRouter router, String taskType, int partition, String expected) {
        String actual = router.buildTableName(taskType, partition);
        boolean passed = expected.equals(actual);
        
        String status = passed ? "✓" : "✗";
        System.out.printf("%s %-20s partition=%d -> %s%s\n", 
            status, 
            taskType, 
            partition, 
            actual,
            passed ? "" : " (期望: " + expected + ")");
        
        if (!passed) {
            throw new AssertionError("表名生成错误");
        }
    }
}
