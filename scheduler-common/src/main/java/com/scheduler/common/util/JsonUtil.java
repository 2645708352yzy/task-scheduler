package com.scheduler.common.util;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONReader;
import com.alibaba.fastjson2.JSONWriter;
import com.scheduler.common.constant.ErrorCode;
import com.scheduler.common.exception.SerializationException;

/**
 * JSON 工具类（基于 FastJSON2）
 * 
 * 功能：
 * 1. 对象序列化为 JSON 字符串
 * 2. JSON 字符串反序列化为对象
 * 3. 统一异常处理
 */
public class JsonUtil {
    
    private JsonUtil() {
        // 工具类，禁止实例化
    }
    
    /**
     * 对象转 JSON 字符串
     * 
     * @param obj 对象
     * @return JSON 字符串
     * @throws SerializationException 序列化失败时抛出
     */
    public static String toJson(Object obj) {
        if (obj == null) {
            return null;
        }
        
        try {
            return JSON.toJSONString(obj, JSONWriter.Feature.WriteNulls);
        } catch (JSONException e) {
            throw new SerializationException(
                "对象序列化失败: " + e.getMessage(), 
                e);
        }
    }
    
    /**
     * 对象转 JSON 字符串（美化格式）
     * 
     * @param obj 对象
     * @return 格式化的 JSON 字符串
     * @throws SerializationException 序列化失败时抛出
     */
    public static String toJsonPretty(Object obj) {
        if (obj == null) {
            return null;
        }
        
        try {
            return JSON.toJSONString(obj, 
                JSONWriter.Feature.PrettyFormat,
                JSONWriter.Feature.WriteNulls);
        } catch (JSONException e) {
            throw new SerializationException(
                "对象序列化失败: " + e.getMessage(), 
                e);
        }
    }
    
    /**
     * JSON 字符串转对象
     * 
     * @param json JSON 字符串
     * @param clazz 目标类型
     * @param <T> 泛型类型
     * @return 对象实例
     * @throws SerializationException 反序列化失败时抛出
     */
    public static <T> T fromJson(String json, Class<T> clazz) {
        if (json == null || json.trim().isEmpty()) {
            return null;
        }
        
        try {
            return JSON.parseObject(json, clazz, JSONReader.Feature.SupportAutoType);
        } catch (JSONException e) {
            throw new SerializationException(
                "JSON 反序列化失败: " + e.getMessage(), 
                e);
        }
    }
    
    /**
     * 验证 JSON 字符串是否合法
     * 
     * @param json JSON 字符串
     * @return true-合法, false-非法
     */
    public static boolean isValidJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            return false;
        }
        
        try {
            JSON.parse(json);
            return true;
        } catch (JSONException e) {
            return false;
        }
    }
    
    /**
     * 深拷贝对象（通过 JSON 序列化/反序列化）
     * 
     * @param obj 源对象
     * @param clazz 目标类型
     * @param <T> 泛型类型
     * @return 拷贝后的对象
     * @throws SerializationException 拷贝失败时抛出
     */
    public static <T> T deepCopy(Object obj, Class<T> clazz) {
        if (obj == null) {
            return null;
        }
        
        String json = toJson(obj);
        return fromJson(json, clazz);
    }
}
