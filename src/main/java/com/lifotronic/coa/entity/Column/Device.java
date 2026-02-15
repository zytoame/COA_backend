package com.lifotronic.coa.entity.Column;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 设备信息表
 */
@Data
@TableName("device")
public class Device {
    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("SN")
    private String sn;

    private String model;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
