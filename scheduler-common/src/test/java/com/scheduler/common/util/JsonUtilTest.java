package com.scheduler.common.util;

import com.scheduler.common.exception.SerializationException;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

/**
 * JsonUtil 测试
 */
class JsonUtilTest {
    
    @Test
    void testToJson() {
        Map<String, Object> map = new HashMap<>();
        map.put("name", "test");
        map.put("age", 18);
        
        String json = JsonUtil.toJson(map);
        
        assertThat(json).isNotNull();
        assertThat(json).contains("name");
        assertThat(json).contains("test");
    }
    
    @Test
    void testToJsonWithNull() {
        String json = JsonUtil.toJson(null);
        assertThat(json).isNull();
    }
    
    @Test
    void testFromJson() {
        String json = "{\"name\":\"test\",\"age\":18}";
        
        @SuppressWarnings("unchecked")
        Map<String, Object> map = JsonUtil.fromJson(json, Map.class);
        
        assertThat(map).isNotNull();
        assertThat(map.get("name")).isEqualTo("test");
        assertThat(map.get("age")).isEqualTo(18);
    }
    
    @Test
    void testFromJsonWithNull() {
        Map<String, Object> map = JsonUtil.fromJson(null, Map.class);
        assertThat(map).isNull();
    }
    
    @Test
    void testFromJsonWithEmpty() {
        Map<String, Object> map = JsonUtil.fromJson("", Map.class);
        assertThat(map).isNull();
    }
    
    @Test
    void testFromJsonWithInvalidJson() {
        assertThatThrownBy(() -> JsonUtil.fromJson("{invalid}", Map.class))
            .isInstanceOf(SerializationException.class);
    }
    
    @Test
    void testIsValidJson() {
        assertThat(JsonUtil.isValidJson("{\"name\":\"test\"}")).isTrue();
        assertThat(JsonUtil.isValidJson("[1,2,3]")).isTrue();
        assertThat(JsonUtil.isValidJson("\"string\"")).isTrue();
        
        assertThat(JsonUtil.isValidJson(null)).isFalse();
        assertThat(JsonUtil.isValidJson("")).isFalse();
        assertThat(JsonUtil.isValidJson("{invalid}")).isFalse();
    }
    
    @Test
    void testDeepCopy() {
        Map<String, Object> original = new HashMap<>();
        original.put("name", "test");
        original.put("age", 18);
        
        @SuppressWarnings("unchecked")
        Map<String, Object> copy = JsonUtil.deepCopy(original, Map.class);
        
        assertThat(copy).isNotNull();
        assertThat(copy).isNotSameAs(original);
        assertThat(copy.get("name")).isEqualTo("test");
        assertThat(copy.get("age")).isEqualTo(18);
        
        // 修改拷贝不影响原对象
        copy.put("name", "modified");
        assertThat(original.get("name")).isEqualTo("test");
    }
}
