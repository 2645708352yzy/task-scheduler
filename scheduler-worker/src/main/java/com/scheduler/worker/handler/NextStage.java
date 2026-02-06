package com.scheduler.worker.handler;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 下一阶段信息
 * 
 * 用于多阶段任务的阶段转换
 * 
 * 需求：11.2
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class NextStage {
    
    /**
     * 下一阶段名称
     * 
     * 对应 TaskHandler 中的方法名
     */
    private String stageName;
    
    /**
     * 下一阶段的上下文
     * 
     * JSON 格式的上下文数据，传递给下一阶段
     */
    private String context;
    
    /**
     * 创建下一阶段信息
     * 
     * @param stageName 阶段名称
     * @param context 上下文数据
     * @return 下一阶段信息
     */
    public static NextStage of(String stageName, String context) {
        return new NextStage(stageName, context);
    }
}
