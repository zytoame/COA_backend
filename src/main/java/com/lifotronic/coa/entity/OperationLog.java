package com.lifotronic.coa.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.lifotronic.coa.enums.OperationTypeEnum;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Data
@TableName("operation_log")
@Accessors(chain = true)
public class OperationLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 操作模块
     */
    private String module;

    /**
     * 操作类型
     */
    private OperationTypeEnum type;

    /**
     * 操作描述
     */
    private String description;

    /**
     * 请求URI
     */
    private String requestUri;

    /**
     * 请求方法
     */
    private String requestMethod;

    /**
     * 请求参数（JSON格式）
     */
    private String requestParams;

    /**
     * 返回结果（JSON格式）
     */
    private String responseResult;

    /**
     * 操作状态（0-失败，1-成功）
     */
    private Integer status;

    /**
     * 错误消息
     */
    private String errorMessage;

    /**
     * 操作耗时（毫秒）
     */
    private Long elapsedTime;

    /**
     * 操作人ID
     */
    private String operatorId;

    /**
     * 操作IP地址
     */
    private String ipAddress;

    /**
     * 浏览器类型
     */
    private String extraData;

    /**
     * 操作时间
     */
    private LocalDateTime operationTime;

    /**
     * 创建时间
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /**
     * 业务标识
     */
    private String bizNo;

    /**
     * 状态枚举
     */
    public enum Status {
        FAILURE(0, "失败"),
        SUCCESS(1, "成功");

        private final Integer code;
        private final String description;

        Status(Integer code, String description) {
            this.code = code;
            this.description = description;
        }

        public Integer getCode() {
            return code;
        }

        public String getDescription() {
            return description;
        }

        public static Status fromCode(Integer code) {
            for (Status status : Status.values()) {
                if (status.code.equals(code)) {
                    return status;
                }
            }
            return SUCCESS;
        }
    }
}
