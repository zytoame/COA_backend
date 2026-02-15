package com.lifotronic.coa.utils.log;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class JsonUtils {
    @Resource
    private ObjectMapper objectMapper;

    private static final int MAX_ERROR_MESSAGE_LENGTH = 1000;
    private static final int MAX_REQUEST_PARAMS_LENGTH = 2000;

    // 截断字符串
    private String truncate(String s, int maxLen) {
        if (s == null) {
            return null;
        }
        if (maxLen <= 0) {
            return "";
        }
        return s.length() > maxLen ? s.substring(0, maxLen) + "..." : s;
    }

    /**
     * 截断请求参数
     */
    public String truncateRequestParams(String requestParams) {
        return truncate(requestParams, MAX_REQUEST_PARAMS_LENGTH);
    }
    
    /**
     * 对象转JSON
     */
    public String toJson(Object obj) {
        if (obj == null) {
            return null;
        }
        if (obj instanceof String) {
            // 如果已经是字符串，直接返回
            return (String) obj;
        }
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            log.warn("对象转JSON失败", e);
            return null;
        }
    }

    /**
     * JSON转对象
     */
    public <T> T fromJson(String json, Class<T> clazz) {
        if (json == null || json.trim().isEmpty()) return null;

        try {
            return objectMapper.readValue(json, clazz);
        } catch (Exception e) {
            log.warn("JSON转对象失败, class: {}", clazz.getSimpleName(), e);
            return null;
        }
    }

    /**
     * 截断错误信息
     */
    public String truncateErrorMessage(String errorMessage) {
        if (errorMessage == null) return null;
        if (errorMessage.length() > MAX_ERROR_MESSAGE_LENGTH) {
            return errorMessage.substring(0, MAX_ERROR_MESSAGE_LENGTH) + "...";
        }
        return errorMessage;
    }
}
