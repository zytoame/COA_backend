package com.lifotronic.coa.entity.message;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("device_message_inbox")
public class DeviceMessageInbox {

    public static final String STATUS_RECEIVED = "RECEIVED";         // 已接收，待处理
    public static final String STATUS_PROCESSED = "PROCESSED";       // 已处理，成功
    public static final String STATUS_UNDETERMINED = "UNDETERMINED"; // 已处理，结果不确定（需人工复核）
    public static final String STATUS_FAILED = "FAILED";             // 已处理，失败

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("column_sn")
    private String columnSn;

    private String mode;

    private String topic;

    @TableField("raw_json")
    private String rawJson;

    @TableField("missing_fields")
    private String missingFields;

    private String status;

    @TableField("error_message")
    private String errorMessage;

    @TableField("received_at")
    private LocalDateTime receivedAt;

    @TableField("processed_at")
    private LocalDateTime processedAt;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
