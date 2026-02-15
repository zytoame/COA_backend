package com.lifotronic.coa.entity.Column;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Data;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 层析柱基本信息表
 */
@Data
@TableName("chromatography_columns")
public class ChromatographyColumn {
    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("product_sn")
    private String productSn;

    @TableField("column_sn")
    private String columnSn;

    @TableField("preprocess_column_sn")
    private String preprocessColumnSn;

    private Integer seconds;

    @TableField("standard_type")
    private String standardType;

    @TableField("production_date")
    private LocalDate productionDate;

    @TableField("expiry_date")
    private LocalDate expiryDate;

    private String aufnr;

    @TableField("SN")
    private String deviceSn;

    private String mode;

    @TableField("inspection_date")
    private LocalDate inspectionDate;

    private String status;

    @TableField("set_temperature")
    private BigDecimal setTemperature;

    private BigDecimal pressure;

    @TableField("peak_time")
    private BigDecimal peakTime;

    @TableField("cv_value")
    private BigDecimal cvValue;

    @TableField("suggestion")
    private String suggestion;

    private String auditor;

    @TableField("audit_time")
    private LocalDateTime auditTime;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @Getter
    public enum StandardType {
        EN("EN","英文"),
        CN("CN","中文");

        @EnumValue  // 指定数据库中存储的值
        @JsonValue  // 序列化时使用这个值
        private final String value;

        private final String description;

        StandardType(String value, String description) {
            this.value = value;
            this.description = description;
        }

    }
}
