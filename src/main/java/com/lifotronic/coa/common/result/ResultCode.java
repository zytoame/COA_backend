package com.lifotronic.coa.common.result;

import lombok.Getter;

/**
 * 响应码枚举
 */
@Getter
public enum ResultCode {
    
    /**
     * 成功
     */
    SUCCESS(200, "操作成功"),
    
    /**
     * 失败
     */
    ERROR(500, "操作失败"),
    
    /**
     * 参数错误
     */
    PARAM_ERROR(400, "参数错误"),
    
    /**
     * 未授权
     */
    UNAUTHORIZED(401, "未授权"),
    
    /**
     * 禁止访问
     */
    FORBIDDEN(403, "禁止访问"),
    
    /**
     * 资源不存在
     */
    NOT_FOUND(404, "资源不存在"),
    
    /**
     * 业务异常
     */
    BUSINESS_ERROR(600, "业务异常"),
    
    /**
     * 企业微信相关错误
     */
    WECOM_ERROR(700, "企业微信接口调用失败"),
    
    /**
     * 用户不存在
     */
    USER_NOT_FOUND(800, "用户不存在"),
    
    /**
     * 用户已禁用
     */
    USER_DISABLED(801, "用户已禁用"),
    
    /**
     * Token无效
     */
    TOKEN_INVALID(802, "Token无效或已过期"),
    
    /**
     * 登录失败
     */
    LOGIN_ERROR(803, "登录失败");

    private final Integer code;
    private final String message;
    
    ResultCode(Integer code, String message) {
        this.code = code;
        this.message = message;
    }
}

