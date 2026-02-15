package com.lifotronic.coa.entity.message;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("device_message_audit")
public class DeviceMessageAudit {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("inbox_id")
    private Long inboxId;

    @TableField("column_sn")
    private String columnSn;

    @TableField("operator_id")
    private String operatorId;

    private String action;

    @TableField("field_path")
    private String fieldPath;

    @TableField("old_value")
    private String oldValue;

    @TableField("new_value")
    private String newValue;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
