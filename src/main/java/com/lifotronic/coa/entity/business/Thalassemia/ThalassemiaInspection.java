package com.lifotronic.coa.entity.business.Thalassemia;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("thalalssemia_inspection")
public class ThalassemiaInspection {
    /**
     * 主键ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 层析柱序列号
     */
    @TableField("column_sn")
    private String columnSn;

    /**
     * 环境温度
     */
    @TableField("env_temperature")
    private BigDecimal envTemperature;

    /**
     * 设置温度
     */
    @TableField("set_temperature")
    private BigDecimal setTemperature;

    /**
     * 压力值
     */
    @TableField("pressure")
    private BigDecimal pressure;

    /**
     * f出峰时间
     */
    @TableField("f_peak_time")
    private BigDecimal fPeakTime;

    /**
     * a1c出峰时间
     */
    @TableField("a1c_peak_time")
    private BigDecimal a1cPeakTime;

    /**
     * a2出峰时间
     */
    @TableField("a2_peak_time")
    private BigDecimal a2PeakTime;

    /**
     * fCV值
     */
    @TableField("f_cv_value")
    private BigDecimal fCvValue;

    /**
     * a1cCV值
     */
    @TableField("a1c_cv_value")
    private BigDecimal a1cCvValue;

    /**
     * a2CV值
     */
    @TableField("a2_cv_value")
    private BigDecimal a2CvValue;

    /**
     * 检测日期
     */
    @TableField("inspection_date")
    private LocalDate inspectionDate;

    /**
     * 创建时间
     */
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /**
     * 更新时间
     */
    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
