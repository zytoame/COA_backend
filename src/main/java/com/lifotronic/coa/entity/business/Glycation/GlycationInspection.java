package com.lifotronic.coa.entity.business.Glycation;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 糖化模式检测表
 */
@Data
@TableName("glycation_inspection")
public class GlycationInspection {
    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("column_sn")
    private String columnSn;

    @TableField("set_temperature")
    private BigDecimal setTemperature;

    private BigDecimal pressure;

    @TableField("peak_time")
    private BigDecimal peakTime;

    @TableField("cv_value")
    private BigDecimal cvValue;

    @TableField("inspection_date")
    private LocalDate inspectionDate;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
