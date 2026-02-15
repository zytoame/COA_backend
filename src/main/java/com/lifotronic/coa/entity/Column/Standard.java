package com.lifotronic.coa.entity.Column;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Data;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("standard")
public class Standard {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @TableField("column_prefix")
    private String columnPrefix;

    @TableField("seconds")
    private Integer seconds;

    @TableField("min_temperature")
    private BigDecimal minTemperature;

    @TableField("max_temperature")
    private BigDecimal maxTemperature;

    @TableField("min_pressure")
    private BigDecimal minPressure;

    @TableField("max_pressure")
    private BigDecimal maxPressure;

    @TableField("min_peak_time")
    private BigDecimal minPeakTime;

    @TableField("max_peak_time")
    private BigDecimal maxPeakTime;

    @TableField("max_cv")
    private BigDecimal maxCv;

    @TableField("repeatability_test")
    private String repeatabilityTest;

    @TableField("product_name")
    private String productName;

    @TableField("standard_type")
    private StandardType standardType;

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
