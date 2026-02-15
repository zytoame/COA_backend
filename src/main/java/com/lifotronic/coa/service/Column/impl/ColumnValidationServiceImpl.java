package com.lifotronic.coa.service.Column.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lifotronic.coa.common.exception.BusinessException;
import com.lifotronic.coa.domain.dto.GlycationDataDTO;
import com.lifotronic.coa.domain.dto.ThalassemiaDataDTO;
import com.lifotronic.coa.domain.dto.response.validation.ColumnValidationResult;
import com.lifotronic.coa.entity.Column.Standard;
import com.lifotronic.coa.service.Column.IColumnValidationService;
import com.lifotronic.coa.service.report.IStandardService;
import com.lifotronic.coa.utils.math.CalculationUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ColumnValidationServiceImpl implements IColumnValidationService {

    private final IStandardService standardService;

    /**
     * 验证糖化标准
     */
    @Override
    public ColumnValidationResult validateGlycationColumn(GlycationDataDTO data) {
        ColumnValidationResult gResult = new ColumnValidationResult();
        gResult.setStandardType("glycation");

        String columnSn = data.getDeviceData().getRecords().getColumnSn();
        gResult.setColumnSn(columnSn);

        log.info("=== 开始糖化层析柱验证 ===");
        log.info("糖化模式的层析柱SN: {}", columnSn);

        try {
            //1.获取层析柱标准
            Standard standard = standardService.getColumnStandard(columnSn);
            if(standard == null){
                gResult.setQualified(false);
                gResult.setFailureReason("未找到对应的层析柱标准");
                return gResult;
            }
            log.info("查询到的标准: {}", standard);

            //2.验证各项指标
            GlycationDataDTO.Records records = data.getDeviceData().getRecords();

            //温度
            boolean tempQualified = isValueRange(records.getSetTemperature(), standard.getMinTemperature(), standard.getMaxTemperature());
            gResult.setTemperatureQualified(tempQualified);
            gResult.setSetTemperature(records.getSetTemperature());

            //压力
            boolean pressureQualified = isValueRange(records.getPressure(),
                    standard.getMinPressure(), standard.getMaxPressure());
            gResult.setPressureQualified(pressureQualified);
            gResult.setPressure(records.getPressure());

            //出峰时间
            boolean peakTimeQualified = isValueRange(records.getPeakTime(),
                    standard.getMinPeakTime(), standard.getMaxPeakTime());
            gResult.setPeakTimeQualified(peakTimeQualified);
            gResult.setPeakTime(records.getPeakTime());

            //cv值
            List<BigDecimal> evRecords = parseEvRecords(data.getDeviceData().getEvRecords());
            BigDecimal cvValue = CalculationUtil.calculateCV(evRecords);
            gResult.setCvValue(cvValue);
            boolean cvQualified = cvValue.compareTo(standard.getMaxCv()) <= 0;
            gResult.setCvQualified(cvQualified);
            gResult.setCvValue(cvValue);

            //质控品失效日期
            String qc1Date = data.getDeviceData().getQcRecords().getQc1ExpiryDate();
            String qc2Date = data.getDeviceData().getQcRecords().getQc2ExpiryDate();
            boolean qcQualified = validateQcExpiry(qc1Date, qc2Date, gResult);

            //3.综合判断
            boolean isQualified = tempQualified && pressureQualified && peakTimeQualified && cvQualified && qcQualified;
            gResult.setQualified(isQualified);
            gResult.setStandardType(standard.getColumnPrefix() + (standard.getSeconds() != null ? standard.getSeconds() : ""));

            //4. 不合格
            if (!isQualified) {
                setFailureReasonAndSuggestion(gResult, standard);
            }

            log.info("层析柱验证结果: SN={}, 合格={}", columnSn, isQualified);
        } catch (Exception e) {
            log.error("层析柱验证失败: {}", data, e);
            throw new BusinessException("层析柱验证异常", e);
        }

        return gResult;
    }

    /**
     * 验证地贫标准
     */
    @Override
    public ColumnValidationResult validateThalassemiaColumn(ThalassemiaDataDTO data) {
        ColumnValidationResult tResult = new ColumnValidationResult();
        tResult.setStandardType("thalassemia");

        String columnSn = data.getDeviceData().getRecords().getColumnSn();
        tResult.setColumnSn(columnSn);

        log.info("=== 开始地贫层析柱验证 ===");
        log.info("地贫模式的层析柱SN: {}", columnSn);

        try {
            //1.获取层析柱标准
            Standard standard = standardService.getColumnStandard(columnSn);
            if(standard == null){
                tResult.setQualified(false);
                tResult.setFailureReason("未找到对应的层析柱标准");
                return tResult;
            }
            log.info("查询到的标准是: {}", standard);

            //2.验证各项指标
            ThalassemiaDataDTO.Records records = data.getDeviceData().getRecords();

            //温度
            boolean tempQualified = isValueRange(records.getSetTemperature(),
                    standard.getMinTemperature(), standard.getMaxTemperature());
            tResult.setTemperatureQualified(tempQualified);
            tResult.setSetTemperature(records.getSetTemperature());

            //压力
            boolean pressureQualified = isValueRange(records.getPressure(),
                    standard.getMinPressure(), standard.getMaxPressure());
            tResult.setPressureQualified(pressureQualified);
            tResult.setPressure(records.getPressure());

            //出峰时间
            boolean fPeakTimeQualified = isValueRange(records.getFPeakTime(),
                    standard.getMinPeakTime(), standard.getMaxPeakTime());
            tResult.setPeakTimeQualified(fPeakTimeQualified);
            boolean a1cPeakTimeQualified = isValueRange(records.getA1cPeakTime(),
                    standard.getMinPeakTime(), standard.getMaxPeakTime());
            tResult.setPeakTimeQualified(a1cPeakTimeQualified);
            boolean a2PeakTimeQualified = isValueRange(records.getA2PeakTime(),
                    standard.getMinPeakTime(), standard.getMaxPeakTime());
            tResult.setPeakTimeQualified(a2PeakTimeQualified);

            boolean tPeakTimeQualified = fPeakTimeQualified && a1cPeakTimeQualified && a2PeakTimeQualified;
            tResult.setPeakTimeQualified(tPeakTimeQualified);

            // 使用HbA1c的出峰时间
            tResult.setPeakTime(records.getA1cPeakTime());

            //cv值
            List<BigDecimal> fEvRecords = parseEvRecords(data.getDeviceData().getEvRecords().getFEV());
            BigDecimal fCvValue = CalculationUtil.calculateCV(fEvRecords);
            tResult.setFCvValue(fCvValue);

            List<BigDecimal> a1cEvRecords = parseEvRecords(data.getDeviceData().getEvRecords().getA1cEV());
            BigDecimal a1cCvValue = CalculationUtil.calculateCV(a1cEvRecords);
            tResult.setA1cCValue(a1cCvValue);

            List<BigDecimal> a2EvRecords = parseEvRecords(data.getDeviceData().getEvRecords().getA2EV());
            BigDecimal a2CvValue = CalculationUtil.calculateCV(a2EvRecords);
            tResult.setA2CValue(a2CvValue);

            boolean fCvQualified = fCvValue.compareTo(standard.getMaxCv()) <= 0;
            boolean a1cCvQualified = a1cCvValue.compareTo(standard.getMaxCv()) <= 0;
            boolean a2CvQualified = a2CvValue.compareTo(standard.getMaxCv()) <= 0;
            // 设置各个cv值的合格状态
            tResult.setFCvQualified(fCvQualified);
            tResult.setA1cCvQualified(a1cCvQualified);
            tResult.setA2CvQualified(a2CvQualified);

            boolean tCvQualified = fCvQualified && a1cCvQualified && a2CvQualified;

            tResult.setCvQualified(tCvQualified);
            // TODO使用HbA2的cv值
            tResult.setCvValue(a2CvValue);

            //质控品失效日期
            String qc1ExpiryDate = data.getDeviceData().getQcRecords().getQc1ExpiryDate();
            String qc2ExpiryDate = data.getDeviceData().getQcRecords().getQc2ExpiryDate();
            boolean qcQualified = validateQcExpiry(qc1ExpiryDate, qc2ExpiryDate, tResult);

            //3.综合判断
            boolean isQualified = tempQualified && pressureQualified && tPeakTimeQualified && tCvQualified && qcQualified;
            tResult.setQualified(isQualified);
            tResult.setStandardType(standard.getColumnPrefix() + (standard.getSeconds() != null ? standard.getSeconds() : ""));

            //4. 不合格
            if (!isQualified) {
                setFailureReasonAndSuggestion(tResult, standard);
            }

            log.info("地贫层析柱验证结果: SN={}, 合格={}", columnSn, isQualified);
        } catch (Exception e) {
            log.error("层析柱验证失败: {}", data, e);
            throw new BusinessException("层析柱验证异常", e);
        }

        return tResult;
    }

    private void setFailureReasonAndSuggestion(ColumnValidationResult result, Standard standard) {
        StringBuilder reason = new StringBuilder();
        StringBuilder suggestion = new StringBuilder();

        if (!result.isTemperatureQualified()) {
            reason.append("温度不合格; ");
            suggestion.append(String.format("温度%.1f℃应在%.1f-%.1f℃范围内; ",
                    result.getSetTemperature(), standard.getMinTemperature(), standard.getMaxTemperature()));
        }

        if (!result.isPressureQualified()) {
            reason.append("压力不合格; ");
            suggestion.append(String.format("压力%.1fMPa应在%.1f-%.1fMPa范围内; ",
                    result.getPressure(), standard.getMinPressure(), standard.getMaxPressure()));
        }

        if (!result.isPeakTimeQualified()) {
            reason.append("出峰时间不合格; ");
            suggestion.append(String.format("出峰时间%.1f应在%.1f-%.1fs范围内; ",
                    result.getPeakTime(), standard.getMinPeakTime(), standard.getMaxPeakTime()));
            if(!result.isFPeakTimeQualified()){
                reason.append("HbF出峰时间不达标");
            }
            if(!result.isA1cPeakTimeQualified()){
                reason.append("HbA1c出峰时间不达标");
            }
            if(!result.isA2PeakTimeQualified()){
                reason.append("HbA2出峰时间不达标");
            }
        }

        if (!result.isCvQualified()) {
            reason.append("重复性不合格; ");
            suggestion.append(String.format("CV值%.1f%%应≤%.1f%%; ", result.getCvValue(), standard.getMaxCv()));
            if(!result.isA1cCvQualified()){
                reason.append("HbA1c的cv值不合格");
            }
            if(!result.isA2CvQualified()){
                reason.append("HbA2的cv值不合格");
            }
            if(!result.isFCvQualified()){
                reason.append("HbF的cv值不合格");
            }
        }

        // 质控品有效期不合格原因
        if (!result.isQcValidityQualified()) {
            reason.append("质控品已过期; ");
            suggestion.append("请使用在有效期内的质控品; ");

            // 具体指出哪个质控品过期
            if (!result.isQc1Valid() && !result.isQc2Valid()) {
                reason.append("(QC1和QC2均过期)");
            } else if (!result.isQc1Valid()) {
                reason.append("(QC1过期)");
            } else if (!result.isQc2Valid()) {
                reason.append("(QC2过期)");
            }
        }

        result.setFailureReason(reason.toString());
        result.setSuggestion(suggestion.toString());
    }


    @Override
    public boolean isValueRange(BigDecimal value, BigDecimal min, BigDecimal max) {
        if(value == null){
            return false;
        }
        return value.compareTo(min) >= 0 && value.compareTo(max) <= 0;
    }

    private boolean validateQcExpiry(String qc1Date, String qc2Date, ColumnValidationResult result){
        try {

            boolean qc1Valid = CalculationUtil.isWithinExpiryDate(qc1Date);
            result.setQc1Valid(qc1Valid);
            boolean qc2Valid = CalculationUtil.isWithinExpiryDate(qc2Date);
            result.setQc2Valid(qc2Valid);

            boolean qcValid = qc1Valid && qc2Valid;
            result.setQcValidityQualified(qcValid);

            if (!qcValid){
                log.warn("质控品有效期验证失败: QC1有效={}, QC2有效={}", qc1Valid, qc2Valid);
            }
            return qcValid;
        } catch (Exception e) {
            log.error("质控品有效期验证异常", e);
            // 验证异常时，默认不通过以确保安全
            result.setQc1Valid(false);
            result.setQc2Valid(false);
            result.setQcValidityQualified(false);
            return false;
        }

    }

    // 解析EV records为list
    private List<BigDecimal> parseEvRecords(String evRecords) {
        if(evRecords == null || evRecords.trim().isEmpty()) {
            return new ArrayList<>();
        }
        try {
            ObjectMapper mapper = new ObjectMapper();
            return mapper.readValue(evRecords,
                    mapper.getTypeFactory().constructCollectionType(List.class, BigDecimal.class));
        } catch (JsonProcessingException e) {
            log.error("解析EV_records失败: {}", evRecords, e);
            return new ArrayList<>();
        }
    }
}
