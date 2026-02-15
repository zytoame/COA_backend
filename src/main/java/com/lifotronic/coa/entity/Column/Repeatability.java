package com.lifotronic.coa.entity.Column;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 重复性数值
 */
@Data
@TableName("repeatability")
public class Repeatability {
    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("column_sn")
    private String columnSn;

    @TableField("type")
    private String type; // 值类型：HbF, HbA1c, HbA2

    @TableField("test_value")
    private String testValue; // 存储所有测试值的JSON字符串

    @TableField("test_size")
    private Integer testSize; // 重复性值的数量

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
