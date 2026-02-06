package com.scheduler.server.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * TableRouter 表名生成测试
 */
class TableRouterTest {

    @Test
    void testBuildTableName_FileProcessor() {
        TableRouter router = new TableRouter();
        
        // FileProcessor -> t_fileprocessor_task_1
        String tableName = router.buildTableName("FileProcessor", 1);
        assertEquals("t_fileprocessor_task_1", tableName);
    }
    
    @Test
    void testBuildTableName_EmailSender() {
        TableRouter router = new TableRouter();
        
        // EmailSender -> t_emailsender_task_1
        String tableName = router.buildTableName("EmailSender", 1);
        assertEquals("t_emailsender_task_1", tableName);
    }
    
    @Test
    void testBuildTableName_DataProcessor() {
        TableRouter router = new TableRouter();
        
        // DataProcessor -> t_dataprocessor_task_2
        String tableName = router.buildTableName("DataProcessor", 2);
        assertEquals("t_dataprocessor_task_2", tableName);
    }
    
    @Test
    void testBuildTableName_SimpleTask() {
        TableRouter router = new TableRouter();
        
        // Simple -> t_simple_task_1
        String tableName = router.buildTableName("Simple", 1);
        assertEquals("t_simple_task_1", tableName);
    }
    
    @Test
    void testBuildTableName_WithUnderscore() {
        TableRouter router = new TableRouter();
        
        // file_processor -> t_file_processor_task_1
        String tableName = router.buildTableName("file_processor", 1);
        assertEquals("t_file_processor_task_1", tableName);
    }
    
    @Test
    void testBuildTableName_AllUpperCase() {
        TableRouter router = new TableRouter();
        
        // TASK -> t_task_task_1
        String tableName = router.buildTableName("TASK", 1);
        assertEquals("t_task_task_1", tableName);
    }
    
    @Test
    void testBuildTableName_MultipleUpperCase() {
        TableRouter router = new TableRouter();
        
        // HTTPProcessor -> t_httpprocessor_task_1
        String tableName = router.buildTableName("HTTPProcessor", 1);
        assertEquals("t_httpprocessor_task_1", tableName);
    }
}
