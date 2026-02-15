package com.lifotronic.coa.domain.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ThalassemiaDataDTO {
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
        private EVRecords evRecords;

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

        @JsonProperty("env_temperature")
        private BigDecimal envTemperature;

        @JsonProperty("set_temperature")
        private BigDecimal setTemperature;

        private BigDecimal pressure;

        @JsonProperty("f_peak_time")
        private BigDecimal fPeakTime;

        @JsonProperty("a1c_peak_time")
        private BigDecimal a1cPeakTime;

        @JsonProperty("a2_peak_time")
        private BigDecimal a2PeakTime;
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
    public static class EVRecords {
        @JsonProperty("f_EV")
        private String fEV;  // HbF EV值数组

        @JsonProperty("a1c_EV")
        private String a1cEV;  // HbA1c EV值数组

        @JsonProperty("a2_EV")
        private String a2EV;  // HbA2 EV值数组
    }

    @Data
    public static class CRecords {
        @JsonProperty("c1_lot")
        private String c1Lot;

        @JsonProperty("c1_f_conc")
        private BigDecimal c1FConc;// 校准品C1的HbF浓度
        @JsonProperty("c1_a1c_conc")
        private BigDecimal c1A1cConc;// 校准品C1的HbA1c浓度
        @JsonProperty("c1_a2_conc")
        private BigDecimal c1A2Conc;// 校准品C1的HbA2浓度
        @JsonProperty("c2_lot")
        private String c2Lot;// 校准品C2批号
        @JsonProperty("c2_f_conc")
        private BigDecimal c2FConc;// 校准品C1的HbF浓度
        @JsonProperty("c2_a1c_conc")
        private BigDecimal c2A1cConc;// 校准品C1的HbA1c浓度
        @JsonProperty("c2_a2_conc")
        private BigDecimal c2A2Conc;// 校准品C1的HbA2浓度

        @JsonProperty("f_k")
        private BigDecimal fK;

        @JsonProperty("f_b")
        private BigDecimal fB;

        @JsonProperty("a1c_k")
        private BigDecimal a1cK;

        @JsonProperty("a1c_b")
        private BigDecimal a1cB;

        @JsonProperty("a2_k")
        private BigDecimal a2K;

        @JsonProperty("a2_b")
        private BigDecimal a2B;
    }

    @Data
    public static class QcRecords {
        @JsonProperty("qc1_lot")
        private String qc1Lot;

        @JsonProperty("qc1_expiry_date")
        private String qc1ExpiryDate;

        //f
        @JsonProperty("qc1_f_target")
        private BigDecimal qc1FTarget;

        @JsonProperty("qc1_f_conc")
        private String qc1FConc;

        @JsonProperty("qc1_f_test_value")
        private BigDecimal qc1FTestValue;

        //a1c
        @JsonProperty("qc1_a1c_target")
        private BigDecimal qc1A1cTarget;

        @JsonProperty("qc1_a1c_conc")
        private String qc1A1cConc;

        @JsonProperty("qc1_a1c_test_value")
        private BigDecimal qc1A1cTestValue;

        //a2
        @JsonProperty("qc1_a2_target")
        private BigDecimal qc1A2Target;

        @JsonProperty("qc1_a2_conc")
        private String qc1A2Conc;

        @JsonProperty("qc1_a2_test_value")
        private BigDecimal qc1A2TestValue;



        @JsonProperty("qc2_lot")
        private String qc2Lot;

        @JsonProperty("qc2_expiry_date")
        private String qc2ExpiryDate;

        //f
        @JsonProperty("qc2_f_target")
        private BigDecimal qc2FTarget;

        @JsonProperty("qc2_f_conc")
        private String qc2FConc;

        @JsonProperty("qc2_f_test_value")
        private BigDecimal qc2FTestValue;

        //a1c
        @JsonProperty("qc2_a1c_target")
        private BigDecimal qc2A1cTarget;

        @JsonProperty("qc2_a1c_conc")
        private String qc2A1cConc;

        @JsonProperty("qc2_a1c_test_value")
        private BigDecimal qc2A1cTestValue;

        //a2
        @JsonProperty("qc2_a2_target")
        private BigDecimal qc2A2Target;

        @JsonProperty("qc2_a2_conc")
        private String qc2A2Conc;

        @JsonProperty("qc2_a2_test_value")
        private BigDecimal qc2A2TestValue;
    }
}
