package com.lifotronic.coa.domain.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Slf4j
@Data
public class GlycationDataDTO {
    @JsonProperty("Version")
    private String version;

    @JsonProperty("device_data")
    private DeviceData deviceData;

    @Data
    public static class DeviceData {
        @JsonAlias({"SN", "sn", "Sn"})
        private String sn;
        private String model;

        @JsonProperty("mode")
        private String mode;

        @JsonProperty("records")
        private Records records;

        @JsonProperty("EV_records")
        private JsonNode evRecords;

        public String getEvRecords() {
            if (evRecords == null || evRecords.isNull()) {
                return null;
            }
            if (evRecords.isTextual()) {
                return evRecords.asText();
            }
            return evRecords.toString();
        }

        @JsonProperty("r_records")
        private RRecords rRecords;

        @JsonProperty("c_records")
        private CRecords cRecords;

        @JsonProperty("qc_records")
        private QcRecords qcRecords;

    }

    @Data
    public static class Records {
        @JsonProperty("column_sn")
        private String columnSn;

        @JsonProperty("pre_column_sn")
        private String preColumnSn;

        @JsonProperty("second")
        private Integer second;

        @JsonProperty("inspection_date")
        private String inspectionDate;

        @JsonProperty("set_temperature")
        private BigDecimal setTemperature;

        private BigDecimal pressure;

        @JsonProperty("peak_time")
        private BigDecimal peakTime;

        // 解析日期
        public LocalDate getInspectionDate() {
            if (this.inspectionDate == null || this.inspectionDate.isBlank()) {
                return null;
            }
            try {
                return LocalDate.parse(this.inspectionDate, DateTimeFormatter.ofPattern("yyyy-MM-dd"));
            } catch (Exception e) {
                return null;
            }
        }

    }

    @Data
    public static class RRecords {
        @JsonProperty("r_a_lot")
        private String rALot;

        @JsonProperty("r_b_lot")
        private String rBLot;

        @JsonProperty("r_c_lot")
        private String rCLot;

        @JsonProperty("r_d_lot")
        private String rDLot;

        @JsonProperty("r_l_lot")
        private String rLLot;
    }

    @Data
    public static class CRecords {
        @JsonProperty("c1_lot")
        private String c1Lot;

        @JsonProperty("c1_conc")
        private BigDecimal c1Conc;

        @JsonProperty("c2_lot")
        private String c2Lot;

        @JsonProperty("c2_conc")
        private BigDecimal c2Conc;

        private BigDecimal k;
        private BigDecimal b;
    }


    @Data
    public static class QcRecords {
        @JsonProperty("qc1_lot")
        private String qc1Lot;

        @JsonProperty("qc1_target")
        private BigDecimal qc1Target;

        @JsonProperty("qc1_SD")
        private BigDecimal qc1Sd;

        @JsonProperty("qc1_expiry_date")
        private String qc1ExpiryDate;

        @JsonProperty("qc1_conc")
        private String qc1Conc;

        @JsonProperty("qc1_test_value")
        private BigDecimal qc1TestValue;

        @JsonProperty("qc2_lot")
        private String qc2Lot;

        @JsonProperty("qc2_target")
        private BigDecimal qc2Target;

        @JsonProperty("qc2_SD")
        private BigDecimal qc2Sd;

        @JsonProperty("qc2_expiry_date")
        private String qc2ExpiryDate;

        @JsonProperty("qc2_conc")
        private String qc2Conc;

        @JsonProperty("qc2_test_value")
        private BigDecimal qc2TestValue;

    }
}