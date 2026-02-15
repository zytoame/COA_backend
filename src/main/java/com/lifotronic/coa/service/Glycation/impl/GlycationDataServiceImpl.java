package com.lifotronic.coa.service.Glycation.impl;

import com.lifotronic.coa.common.exception.DbException;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.lifotronic.coa.domain.dto.GlycationDataDTO;
import com.lifotronic.coa.entity.business.Glycation.GlycationCalibration;
import com.lifotronic.coa.entity.business.Glycation.GlycationInspection;
import com.lifotronic.coa.entity.business.Glycation.GlycationQualityControl;
import com.lifotronic.coa.entity.Column.Repeatability;
import com.lifotronic.coa.mapper.Glycation.*;
import com.lifotronic.coa.mapper.Column.RepeatabilityMapper;
import com.lifotronic.coa.service.Glycation.IGlycationDataService;
import com.lifotronic.coa.utils.math.CalculationUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.dao.DuplicateKeyException;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class GlycationDataServiceImpl implements IGlycationDataService {
    private final GlycationInspectionMapper glycationInspectionMapper;
    private final GlycationCalibrationMapper glycationCalibrationMapper;
    private final GlycationQualityControlMapper glycationQualityControlMapper;
    private final RepeatabilityMapper repeatabilityMapper;

    public GlycationDataServiceImpl(GlycationInspectionMapper glycationInspectionMapper, GlycationCalibrationMapper glycationCalibrationMapper, GlycationQualityControlMapper glycationQualityControlMapper, RepeatabilityMapper repeatabilityMapper) {
        this.glycationInspectionMapper = glycationInspectionMapper;
        this.glycationCalibrationMapper = glycationCalibrationMapper;
        this.glycationQualityControlMapper = glycationQualityControlMapper;
        this.repeatabilityMapper = repeatabilityMapper;
    }

    @Override
    public void saveGlycationData(GlycationDataDTO data) {
        try {
            // 3. 保存检测数据
            saveInspectionData(data);

            // 4. 保存校准品数据
            saveCalibrationData(data);

            // 5. 保存质控品数据
            saveQualityControlData(data);

            // 6. 保存重复性数据
            saveRepeatabilityData(data);

            log.info("糖化数据保存成功，层析柱编号: {}", data.getDeviceData().getRecords()
                    .getColumnSn());
        } catch (Exception e) {
            log.error("保存糖化数据失败，层析柱编号: {}", data.getDeviceData().getRecords()
                    .getColumnSn(), e);
            if (e instanceof DbException) {
                throw (DbException) e;
            }
            throw new DbException("保存糖化数据失败", e);
        }
    }

    private void saveInspectionData(GlycationDataDTO data) {
        try {
            GlycationInspection inspection = new GlycationInspection();
            inspection.setColumnSn(data.getDeviceData().getRecords().getColumnSn());
            inspection.setSetTemperature(data.getDeviceData().getRecords().getSetTemperature());
            inspection.setPressure(data.getDeviceData().getRecords().getPressure());
            inspection.setPeakTime(data.getDeviceData().getRecords().getPeakTime());
            inspection.setInspectionDate(data.getDeviceData().getRecords().getInspectionDate());

            GlycationInspection existing = glycationInspectionMapper.selectOne(
                    new QueryWrapper<GlycationInspection>()
                            .eq("column_sn", inspection.getColumnSn())
                            .orderByDesc("updated_at")
                            .last("limit 1")
            );
            if (existing != null) {
                inspection.setId(existing.getId());
                glycationInspectionMapper.updateById(inspection);
            } else {
                glycationInspectionMapper.insert(inspection);
            }

            log.info("糖化基本数据保存成功: {}", data.getDeviceData().getRecords());
        } catch (Exception e) {
            log.error("保存糖化检测数据失败: {}", data.getDeviceData().getRecords(), e);
            throw new DbException("保存糖化检测数据失败", e);
        }
    }

    private void saveCalibrationData(GlycationDataDTO data) {
        try {
            GlycationCalibration calibration = new GlycationCalibration();
            calibration.setColumnSn(data.getDeviceData().getRecords().getColumnSn());
            calibration.setC1Lot(data.getDeviceData().getCRecords().getC1Lot());
            calibration.setC2Lot(data.getDeviceData().getCRecords().getC2Lot());
            calibration.setC2Conc(data.getDeviceData().getCRecords().getC2Conc());
            calibration.setC1Conc(data.getDeviceData().getCRecords().getC1Conc());
            calibration.setKValue(data.getDeviceData().getCRecords().getK());
            calibration.setBValue(data.getDeviceData().getCRecords().getB());

            GlycationCalibration existing = glycationCalibrationMapper.selectOne(
                    new QueryWrapper<GlycationCalibration>()
                            .eq("column_sn", calibration.getColumnSn())
                            .orderByDesc("created_at")
                            .last("limit 1")
            );
            if (existing != null) {
                calibration.setId(existing.getId());
                glycationCalibrationMapper.updateById(calibration);
            } else {
                glycationCalibrationMapper.insert(calibration);
            }
            log.info("新增糖化校准数据: {}", data.getDeviceData().getCRecords());
        } catch (Exception e) {
            log.warn("保存糖化校准数据失败，sn：{}", data.getDeviceData().getRecords().getColumnSn(), e);
            throw new DbException("保存糖化校准数据失败", e);
        }

    }

    private void saveQualityControlData(GlycationDataDTO data) {
        if(data.getDeviceData().getQcRecords() != null) {
            List<GlycationQualityControl> qualityControls = new ArrayList<>();
            //QC1处理
            if(data.getDeviceData().getQcRecords().getQc1Lot() != null) {
                GlycationQualityControl qc1 = createQC1(data);
                qualityControls.add(qc1);
            }else {
                log.warn("QC1数据已存在，跳过插入");
            }

            // QC2处理
            if(data.getDeviceData().getQcRecords().getQc2Lot() != null) {
                GlycationQualityControl qc2 = createQC2(data);
                qualityControls.add(qc2);
                log.info("准备插入QC2数据");
            }else {
                log.warn("QC2数据已存在，跳过插入");
            }

            try {
                for (GlycationQualityControl qc : qualityControls) {
                    GlycationQualityControl existing = glycationQualityControlMapper.selectOne(
                            new QueryWrapper<GlycationQualityControl>()
                                    .eq("column_sn", qc.getColumnSn())
                                    .eq("qc_type", qc.getQcType())
                                    .orderByDesc("created_at")
                                    .last("limit 1")
                    );
                    if (existing != null) {
                        qc.setId(existing.getId());
                        glycationQualityControlMapper.updateById(qc);
                    } else {
                        glycationQualityControlMapper.insert(qc);
                    }
                }
                log.info("质控数据插入成功: {}", data.getDeviceData().getQcRecords());
            } catch (DuplicateKeyException e) {
                log.info("质控数据已存在，跳过插入，columnSn={}", data.getDeviceData().getRecords().getColumnSn());
            } catch (Exception e) {
                log.error("质控数据插入失败，columnSn={}", data.getDeviceData().getRecords().getColumnSn(), e);
                throw new DbException("质控数据插入失败", e);
            }
        }

    }

    private GlycationQualityControl createQC1(GlycationDataDTO data) {
        GlycationQualityControl qc1 = new GlycationQualityControl();
        qc1.setQcType("QC1");
        qc1.setColumnSn(data.getDeviceData().getRecords().getColumnSn());
        qc1.setLot(data.getDeviceData().getQcRecords().getQc1Lot());
        qc1.setConcentration(data.getDeviceData().getQcRecords().getQc1Conc());
        qc1.setTargetValue(data.getDeviceData().getQcRecords().getQc1Target());
        qc1.setTestValue(data.getDeviceData().getQcRecords().getQc1TestValue());
        qc1.setAllowed_deviation(data.getDeviceData().getQcRecords().getQc1Sd());
        qc1.setExpiryDate(CalculationUtil.parseFlexibleDate(data.getDeviceData().getQcRecords().getQc1ExpiryDate()));
        return qc1;
    }

    private GlycationQualityControl createQC2(GlycationDataDTO data) {
        GlycationQualityControl qc2 = new GlycationQualityControl();
        qc2.setQcType("QC2");
        qc2.setColumnSn(data.getDeviceData().getRecords().getColumnSn());
        qc2.setLot(data.getDeviceData().getQcRecords().getQc2Lot());
        qc2.setConcentration(data.getDeviceData().getQcRecords().getQc2Conc());
        qc2.setTargetValue(data.getDeviceData().getQcRecords().getQc2Target());
        qc2.setTestValue(data.getDeviceData().getQcRecords().getQc2TestValue());
        qc2.setAllowed_deviation(data.getDeviceData().getQcRecords().getQc2Sd());
        qc2.setExpiryDate(CalculationUtil.parseFlexibleDate(data.getDeviceData().getQcRecords().getQc2ExpiryDate()));
        return qc2;
    }

    private void saveRepeatabilityData(GlycationDataDTO data) {
        String evRecords = data.getDeviceData().getEvRecords();
        if(evRecords != null && !evRecords.trim().isEmpty()) {
            String columnSn = data.getDeviceData().getRecords().getColumnSn();
            try{
                Repeatability repeatability = new Repeatability();
                repeatability.setColumnSn(columnSn);
                repeatability.setType("HbA1c");
                repeatability.setTestValue(evRecords);

                Repeatability existing = repeatabilityMapper.selectOne(
                        new QueryWrapper<Repeatability>()
                                .eq("column_sn", columnSn)
                                .eq("type", repeatability.getType())
                                .orderByDesc("updated_at")
                                .last("limit 1")
                );
                if (existing != null) {
                    repeatability.setId(existing.getId());
                    repeatabilityMapper.updateById(repeatability);
                } else {
                    repeatabilityMapper.insert(repeatability);
                }
                log.info("成功保存重复性数据");
            } catch (DuplicateKeyException e) {
                log.info("重复性数据已存在，跳过插入，columnSn={}", columnSn);
            } catch (Exception e) {
                throw new DbException("重复性数据插入出现异常", e);
            }

            log.info("糖化重复性测值保存成功");
        } else {
            log.warn("重复性测值为空");
        }
    }
}
