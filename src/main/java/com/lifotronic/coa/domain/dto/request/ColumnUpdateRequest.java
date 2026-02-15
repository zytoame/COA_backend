package com.lifotronic.coa.domain.dto.request;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Data
public class ColumnUpdateRequest {
    private String columnSn;

    private BigDecimal setTemperature;
    private BigDecimal pressure;
    private BigDecimal peakTime;
    private BigDecimal cvValue;

    private Map<String, List<BigDecimal>> repeatabilityData;

    private List<ChangeLogItem> changeLogs;

    @Data
    public static class ChangeLogItem {
        /**
         * 字段路径，例如 detectionData.repeatabilityTest.rawValues.HbA1c[0]
         */
        private String fieldPath;
        private String oldValue;
        private String newValue;
        /**
         * user / auto
         */
        private String source;
        /**
         * ISO-8601 字符串
         */
        private String changedAt;
    }
}
