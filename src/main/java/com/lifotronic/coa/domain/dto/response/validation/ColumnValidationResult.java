package com.lifotronic.coa.domain.dto.response.validation;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ColumnValidationResult {
    private boolean isQualified;          // 是否合格
    private String columnSn;              // 层析柱序列号
    private String standardType;          // 使用的标准类型
    private BigDecimal cvValue;           // 计算的CV值
    private BigDecimal setTemperature;
    private BigDecimal pressure;
    private BigDecimal peakTime;
    private String failureReason;
    private String suggestion;

    private BigDecimal fCvValue;
    private BigDecimal a1cCValue;
    private BigDecimal a2CValue;

    private boolean temperatureQualified; // 温度是否合格
    private boolean pressureQualified;    // 压力是否合格
    private boolean peakTimeQualified;    // 出峰时间是否合格
    private boolean cvQualified;          // CV值是否合格
    private boolean qc1Valid;
    private boolean qc2Valid;
    private boolean qcValidityQualified; // 质控品有效期是否合格

    // 地贫特有
    private boolean fPeakTimeQualified;    // HbF出峰时间是否合格
    private boolean a1cPeakTimeQualified;  // HbA1c出峰时间是否合格
    private boolean a2PeakTimeQualified;   // HbA2出峰时间是否合格

    private boolean fCvQualified;    // HbF的cv值是否合格
    private boolean a1cCvQualified;  // HbA1c的cv值是否合格
    private boolean a2CvQualified;   // HbA2的cv值是否合格
}
