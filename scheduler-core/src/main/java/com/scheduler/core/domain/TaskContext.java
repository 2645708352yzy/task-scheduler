package com.scheduler.core.domain;

import com.scheduler.common.util.JsonUtil;
import lombok.Data;

import java.util.HashMap;
import java.util.Map;

/**
 * 任务上下文
 * 
 * 职责：
 * 1. 封装任务执行所需的参数和环境变量
 * 2. 提供 JSON 序列化/反序列化
 * 3. 支持阶段间参数传递
 */
@Data
public class TaskContext {
    
    /**
     * 方法参数（JSON 字符串）
     * 存储任务处理方法的输入参数
     */
    private String params;
    
    /**
     * 参数类型列表
     * 用于反射调用时确定参数类型
     */
    private String[] paramTypes;
    
    /**
     * 环境变量
     * 存储任务执行过程中的上下文信息
     */
    private Map<String, String> env;
    
    /**
     * 创建空上下文
     * 
     * @return 空上下文实例
     */
    public static TaskContext empty() {
        TaskContext context = new TaskContext();
        context.setParams("{}");
        context.setParamTypes(new String[0]);
        context.setEnv(new HashMap<>());
        return context;
    }
    
    /**
     * 创建上下文（仅参数）
     * 
     * @param params 参数 JSON 字符串
     * @return 上下文实例
     */
    public static TaskContext of(String params) {
        TaskContext context = new TaskContext();
        context.setParams(params);
        context.setParamTypes(new String[0]);
        context.setEnv(new HashMap<>());
        return context;
    }
    
    /**
     * 创建上下文（参数 + 环境变量）
     * 
     * @param params 参数 JSON 字符串
     * @param env 环境变量
     * @return 上下文实例
     */
    public static TaskContext of(String params, Map<String, String> env) {
        TaskContext context = new TaskContext();
        context.setParams(params);
        context.setParamTypes(new String[0]);
        context.setEnv(env != null ? env : new HashMap<>());
        return context;
    }
    
    /**
     * 创建上下文（完整参数）
     * 
     * @param params 参数 JSON 字符串
     * @param paramTypes 参数类型列表
     * @param env 环境变量
     * @return 上下文实例
     */
    public static TaskContext of(String params, String[] paramTypes, Map<String, String> env) {
        TaskContext context = new TaskContext();
        context.setParams(params);
        context.setParamTypes(paramTypes != null ? paramTypes : new String[0]);
        context.setEnv(env != null ? env : new HashMap<>());
        return context;
    }
    
    /**
     * 转换为 JSON 字符串
     * 
     * @return JSON 字符串
     */
    public String toJson() {
        return JsonUtil.toJson(this);
    }
    
    /**
     * 从 JSON 字符串创建上下文
     * 
     * @param json JSON 字符串
     * @return 上下文实例
     */
    public static TaskContext fromJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            return empty();
        }
        return JsonUtil.fromJson(json, TaskContext.class);
    }
    
    /**
     * 获取环境变量
     * 
     * @param key 键
     * @return 值，不存在返回 null
     */
    public String getEnv(String key) {
        return env != null ? env.get(key) : null;
    }
    
    /**
     * 设置环境变量
     * 
     * @param key 键
     * @param value 值
     */
    public void putEnv(String key, String value) {
        if (env == null) {
            env = new HashMap<>();
        }
        env.put(key, value);
    }
    
    /**
     * 判断是否包含环境变量
     * 
     * @param key 键
     * @return true-包含, false-不包含
     */
    public boolean hasEnv(String key) {
        return env != null && env.containsKey(key);
    }
    
    /**
     * 获取参数对象
     * 
     * @param clazz 参数类型
     * @param <T> 泛型类型
     * @return 参数对象
     */
    public <T> T getParamsAs(Class<T> clazz) {
        if (params == null || params.trim().isEmpty()) {
            return null;
        }
        return JsonUtil.fromJson(params, clazz);
    }
    
    /**
     * 设置参数对象
     * 
     * @param paramsObj 参数对象
     */
    public void setParamsObj(Object paramsObj) {
        this.params = JsonUtil.toJson(paramsObj);
    }
}
