package com.lifotronic.coa.entity.business.Glycation;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 糖化模式质控品数据
 */
@Data
@TableName("glycation_quality_control")
public class GlycationQualityControl {
    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("column_sn")
    private String columnSn;

    @TableField("qc_type")
    private String qcType;

    private String lot;

    @TableField("target_value")
    private BigDecimal targetValue;

    @TableField("allowed_deviation")
    private BigDecimal allowed_deviation;

    @TableField("expiry_date")
    private LocalDate expiryDate;

    private String concentration;

    @TableField("test_value")
    private BigDecimal testValue;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
