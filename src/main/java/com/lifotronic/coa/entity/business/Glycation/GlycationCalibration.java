package com.lifotronic.coa.entity.business.Glycation;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 糖化模式校准品
 */
@Data
@TableName("glycation_calibration")
public class GlycationCalibration {
    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("column_sn")
    private String columnSn;

    @TableField("c1_lot")
    private String c1Lot;

    @TableField("c2_lot")
    private String c2Lot;

    @TableField("c1_conc")
    private BigDecimal c1Conc;

    @TableField("c2_conc")
    private BigDecimal c2Conc;

    @TableField("k_value")
    private BigDecimal kValue;

    @TableField("b_value")
    private BigDecimal bValue;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
