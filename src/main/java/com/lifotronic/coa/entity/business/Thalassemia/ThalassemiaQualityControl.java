package com.lifotronic.coa.entity.business.Thalassemia;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("thalassemia_quality_control")
public class ThalassemiaQualityControl {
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
     * 质控品类型
     */
    @TableField("qc_type")
    private String qcType;

    /**
     * 批号
     */
    @TableField("lot")
    private String lot;

    /**
     * 有效期
     */
    @TableField("expiry_date")
    private LocalDate expiryDate;

    /**
     * f靶值
     */
    @TableField("f_target_value")
    private BigDecimal fTargetValue;

    /**
     * f浓度
     */
    @TableField("f_concentration")
    private String fConc;

    /**
     * f测试值
     */
    @TableField("f_test_value")
    private BigDecimal fTestValue;

    /**
     * a1c靶值
     */
    @TableField("a1c_target_value")
    private BigDecimal a1cTargetValue;

    /**
     * a1c浓度
     */
    @TableField("a1c_concentration")
    private String a1cConc;

    /**
     * a1c测试值
     */
    @TableField("a1c_test_value")
    private BigDecimal a1cTestValue;

    /**
     * a2靶值
     */
    @TableField("a2_target_value")
    private BigDecimal a2TargetValue;

    /**
     * a2浓度
     */
    @TableField("a2_concentration")
    private String a2Conc;

    /**
     * a2测试值
     */
    @TableField("a2_test_value")
    private BigDecimal a2TestValue;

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
