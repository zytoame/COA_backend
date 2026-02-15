package com.lifotronic.coa.log;

import com.lifotronic.coa.common.result.Result;
import com.lifotronic.coa.domain.dto.response.ApiResult;
import lombok.Data;
import lombok.experimental.Accessors;
import org.springframework.http.ResponseEntity;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import static java.time.Duration.between;

/**
 * 日志记录上下文
 */
@Data
@Accessors(chain = true)
public class LogRecordContext {

    // 方法信息
    private Object target;
    private Method method;
    private Object[] args;
    private Object result;
    private Throwable throwable;
    private Boolean success;

    // 执行信息
    private LocalDateTime startTime;
    private LocalDateTime endTime;

    // 日志内容
    private String successTemplate;
    private String failTemplate;
    private String description;

    // 业务信息
    private String module;
    private String type;
    private String bizNo;
    private String bizType;
    private Map<String, Object> extraData;

    // 操作人信息
    private String operatorId;

    // 请求信息
    private String ipAddress;
    private String userAgent;
    private String requestUri;
    private String requestMethod;
    private String requestParams;

    // 响应d
    private String responseResult;

    // 模版变量
    private Map<String, Object> variables;

    // 配置
    private boolean async = true;
    private boolean recordParams = true;
    private boolean recordResult = false;

    public LogRecordContext(){
        this.variables = new HashMap<>();
        this.extraData = new HashMap<>();
    }
    /**
     * 添加模版变量
     */
    public LogRecordContext addVariable(String key, Object value){
        this.variables.put(key, value);
        return this;
    }

    /**
     * 添加额外数据
     */
    public LogRecordContext addExtraData(String key, Object value){
        this.extraData.put(key, value);
        return this;
    }

    /**
     * 获取执行耗时（ms）
     */
    public Long getElapsedTime(){
        if (startTime == null || endTime == null){
            return null;
        }
        return between(startTime, endTime).toMillis();
    }

    /**
     * 是否执行成功
     */
    public boolean isSuccess(){
        if(success != null){
            return success;
        }
        if(throwable != null){
            return false;
        }
        Object actualResult = result;
        if (actualResult instanceof ResponseEntity<?> responseEntity) {
            actualResult = responseEntity.getBody();
        }
        if (actualResult instanceof Map<?, ?> map) {
            Object ok = map.get("success");
            if (ok instanceof Boolean b) {
                return b;
            }
        }
        if (actualResult instanceof ApiResult apiResult) {
            return Boolean.TRUE.equals(apiResult.getSuccess());
        }
        if (actualResult instanceof Result<?> commonResult) {
            return commonResult.isSuccess();
        }
        if(actualResult instanceof Boolean){
            return (Boolean)actualResult;
        }
        return true;
    }

    /**
     * 设置成功状态
     */
    public LogRecordContext setSuccess(boolean success) {
        this.success = success;
        return this;
    }
}
