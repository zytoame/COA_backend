package com.lifotronic.coa.entity.business.Thalassemia;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("thalassemia_calibration")
public class ThalassemiaCalibration {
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
     * c1批号
     */
    @TableField("c1_lot")
    private String c1Lot;

    /**
     * c2批号
     */
    @TableField("c2_lot")
    private String c2Lot;

    /**
     * c1f浓度
     */
    @TableField("c1_f_conc")
    private BigDecimal c1FConc;

    /**
     * c1a1c浓度
     */
    @TableField("c1_a1c_conc")
    private BigDecimal c1A1cConc;

    /**
     * c1a2浓度
     */
    @TableField("c1_a2_conc")
    private BigDecimal c1A2Conc;

    /**
     * c2f浓度
     */
    @TableField("c2_f_conc")
    private BigDecimal c2FConc;

    /**
     * c2a1c浓度
     */
    @TableField("c2_a1c_conc")
    private BigDecimal c2A1cConc;

    /**
     * c2a2浓度
     */
    @TableField("c2_a2_conc")
    private BigDecimal c2A2Conc;

    /**
     * fK值
     */
    @TableField("f_k_value")
    private BigDecimal fKValue;

    /**
     * fb值
     */
    @TableField("f_b_value")
    private BigDecimal fBValue;

    /**
     * a1cK值
     */
    @TableField("a1c_k_value")
    private BigDecimal a1cKValue;

    /**
     * a1cb值
     */
    @TableField("a1c_b_value")
    private BigDecimal a1cBValue;

    /**
     * a2K值
     */
    @TableField("a2_k_value")
    private BigDecimal a2KValue;

    /**
     * a2b值
     */
    @TableField("a2_b_value")
    private BigDecimal a2BValue;

    /**
     * 测试日期
     */
    @TableField("test_date")
    private LocalDate testDate;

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
