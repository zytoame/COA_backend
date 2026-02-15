package com.lifotronic.coa.service.Thalassemia.impl;

import com.lifotronic.coa.common.exception.DbException;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.lifotronic.coa.domain.dto.ThalassemiaDataDTO;
import com.lifotronic.coa.entity.Column.Repeatability;
import com.lifotronic.coa.entity.business.Thalassemia.ThalassemiaCalibration;
import com.lifotronic.coa.entity.business.Thalassemia.ThalassemiaInspection;
import com.lifotronic.coa.entity.business.Thalassemia.ThalassemiaQualityControl;
import com.lifotronic.coa.mapper.Column.RepeatabilityMapper;
import com.lifotronic.coa.mapper.Thalassemia.ThaCalibrationMapper;
import com.lifotronic.coa.mapper.Thalassemia.ThaInspectionMapper;
import com.lifotronic.coa.mapper.Thalassemia.ThaQualityControlMapper;
import com.lifotronic.coa.service.Thalassemia.IThaDataService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.dao.DuplicateKeyException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class ThaDataServiceImpl implements IThaDataService {
    private final ThaInspectionMapper thaInspectionMapper;
    private final ThaCalibrationMapper thaCalibrationMapper;
    private final ThaQualityControlMapper thaQualityControlMapper;
    private final RepeatabilityMapper RepeatabilityMapper;

    public ThaDataServiceImpl(ThaInspectionMapper thaInspectionMapper, ThaCalibrationMapper thaCalibrationMapper, ThaQualityControlMapper thaQualityControlMapper, RepeatabilityMapper RepeatabilityMapper) {
        this.thaInspectionMapper = thaInspectionMapper;
        this.thaCalibrationMapper = thaCalibrationMapper;
        this.thaQualityControlMapper = thaQualityControlMapper;
        this.RepeatabilityMapper = RepeatabilityMapper;
    }

    @Override
    public void saveThalassemiaData(ThalassemiaDataDTO data) {
        try {
            // 1. 保存检测数据
            saveInspectionData(data);

            // 3. 保存校准品数据
            saveCalibrationData(data);

            // 4. 保存质控品数据
            saveQualityControlData(data);

            // 5. 保存重复性数据
            saveRepeatabilityData(data);

            log.info("地贫数据保存成功，层析柱编号: {}", data.getDeviceData().getRecords().getColumnSn());
        } catch (Exception e) {
            log.error("保存地贫数据失败，层析柱编号: {}", data.getDeviceData().getRecords().getColumnSn(), e);
            if (e instanceof DbException) {
                throw (DbException) e;
            }
            throw new DbException("保存地贫数据失败", e);
        }
    }

    private void saveInspectionData(ThalassemiaDataDTO data) {
        try {
            ThalassemiaInspection inspection = new ThalassemiaInspection();
            ThalassemiaDataDTO.Records records = data.getDeviceData().getRecords();

            inspection.setColumnSn(records.getColumnSn());
            inspection.setEnvTemperature(records.getEnvTemperature());
            inspection.setSetTemperature(records.getSetTemperature());
            inspection.setPressure(records.getPressure());
            inspection.setFPeakTime(records.getFPeakTime());
            inspection.setA1cPeakTime(records.getA1cPeakTime());
            inspection.setA2PeakTime(records.getA2PeakTime());
            inspection.setInspectionDate(LocalDate.parse(records.getInspectionDate()));


            ThalassemiaInspection existing = thaInspectionMapper.selectOne(
                    new QueryWrapper<ThalassemiaInspection>()
                            .eq("column_sn", inspection.getColumnSn())
                            .orderByDesc("updated_at")
                            .last("limit 1")
            );
            if (existing != null) {
                inspection.setId(existing.getId());
                thaInspectionMapper.updateById(inspection);
            } else {
                thaInspectionMapper.insert(inspection);
            }

            log.info("地贫基本数据保存成功: {}", records);
        } catch (Exception e) {
            log.error("保存地贫检测数据失败: {}", data.getDeviceData().getRecords(), e);
            throw new DbException("保存地贫检测数据失败", e);
        }
    }

    private void saveCalibrationData(ThalassemiaDataDTO data) {
        try {
            ThalassemiaCalibration calibration = new ThalassemiaCalibration();
            ThalassemiaDataDTO.CRecords cRecords = data.getDeviceData().getCRecords();

            calibration.setColumnSn(data.getDeviceData().getRecords().getColumnSn());
            calibration.setC1Lot(cRecords.getC1Lot());
            calibration.setC2Lot(cRecords.getC2Lot());

            calibration.setC1FConc(cRecords.getC1FConc());
            calibration.setC1A1cConc(cRecords.getC1A1cConc());
            calibration.setC1A2Conc(cRecords.getC1A2Conc());

            calibration.setC2A1cConc(cRecords.getC2A1cConc());
            calibration.setC2A2Conc(cRecords.getC2A2Conc());
            calibration.setC2FConc(cRecords.getC2FConc());

            calibration.setFKValue(cRecords.getFK());
            calibration.setFBValue(cRecords.getFB());
            calibration.setA1cKValue(cRecords.getA1cK());
            calibration.setA1cBValue(cRecords.getA1cB());
            calibration.setA2KValue(cRecords.getA2K());
            calibration.setA2BValue(cRecords.getA2B());

            ThalassemiaCalibration existing = thaCalibrationMapper.selectOne(
                    new QueryWrapper<ThalassemiaCalibration>()
                            .eq("column_sn", calibration.getColumnSn())
                            .orderByDesc("created_at")
                            .last("limit 1")
            );
            if (existing != null) {
                calibration.setId(existing.getId());
                thaCalibrationMapper.updateById(calibration);
            } else {
                thaCalibrationMapper.insert(calibration);
            }
            log.info("新增地贫校准数据: {}", cRecords);
        } catch (Exception e) {
            log.warn("保存地贫校准数据失败，sn：{}", data.getDeviceData().getRecords().getColumnSn(), e);
            throw new DbException("保存地贫校准数据失败", e);
        }
    }

    private void saveQualityControlData(ThalassemiaDataDTO data) {
        if (data.getDeviceData().getQcRecords() != null) {
            List<ThalassemiaQualityControl> qualityControls = new ArrayList<>();
            ThalassemiaDataDTO.QcRecords qcRecords = data.getDeviceData().getQcRecords();

            // QC1处理
            if (qcRecords.getQc1Lot() != null) {
                qualityControls.add(createQC1(data));
                log.info("准备插入QC1数据");
            } else {
                log.warn("QC1数据为空，跳过插入");
            }

            // QC2处理
            if (qcRecords.getQc2Lot() != null) {
                qualityControls.add(createQC2(data));
                log.info("准备插入QC2数据");
            } else {
                log.warn("QC2数据为空，跳过插入");
            }

            try {
                for (ThalassemiaQualityControl qc : qualityControls) {
                    ThalassemiaQualityControl existing = thaQualityControlMapper.selectOne(
                            new QueryWrapper<ThalassemiaQualityControl>()
                                    .eq("column_sn", qc.getColumnSn())
                                    .eq("qc_type", qc.getQcType())
                                    .orderByDesc("created_at")
                                    .last("limit 1")
                    );
                    if (existing != null) {
                        qc.setId(existing.getId());
                        thaQualityControlMapper.updateById(qc);
                    } else {
                        thaQualityControlMapper.insert(qc);
                    }
                }
                log.info("质控数据保存成功，共{}条记录", qualityControls.size());
            } catch (DuplicateKeyException e) {
                log.info("质控数据已存在，跳过插入，columnSn={}", data.getDeviceData().getRecords().getColumnSn());
            } catch (Exception e) {
                log.error("质控数据插入失败，columnSn={}", data.getDeviceData().getRecords().getColumnSn(), e);
                throw new DbException("质控数据插入失败", e);
            }
        }
    }

    private void saveRepeatabilityData(ThalassemiaDataDTO data) {
        ThalassemiaDataDTO.EVRecords evRecords = data.getDeviceData().getEvRecords();
        if (evRecords != null) {
            String columnSn = data.getDeviceData().getRecords().getColumnSn();
            List<Repeatability> repeatabilityList = new ArrayList<>();

            try {
                // 保存F重复性数据
                if (evRecords.getFEV() != null && !evRecords.getFEV().trim().isEmpty()) {
                    Repeatability fRepeatability = new Repeatability();
                    fRepeatability.setColumnSn(columnSn);
                    fRepeatability.setType("HbF");
                    fRepeatability.setTestValue(evRecords.getFEV());
                    fRepeatability.setCreatedAt(LocalDateTime.now());
                    repeatabilityList.add(fRepeatability);
                }

                // 保存A1c重复性数据
                if (evRecords.getA1cEV() != null && !evRecords.getA1cEV().trim().isEmpty()) {
                    Repeatability a1cRepeatability = new Repeatability();
                    a1cRepeatability.setColumnSn(columnSn);
                    a1cRepeatability.setType("HbA1c");
                    a1cRepeatability.setTestValue(evRecords.getA1cEV());
                    a1cRepeatability.setCreatedAt(LocalDateTime.now());
                    repeatabilityList.add(a1cRepeatability);
                }

                // 保存A2重复性数据
                if (evRecords.getA2EV() != null && !evRecords.getA2EV().trim().isEmpty()) {
                    Repeatability a2Repeatability = new Repeatability();
                    a2Repeatability.setColumnSn(columnSn);
                    a2Repeatability.setType("HbA2");
                    a2Repeatability.setTestValue(evRecords.getA2EV());
                    a2Repeatability.setCreatedAt(LocalDateTime.now());
                    repeatabilityList.add(a2Repeatability);
                }

                // 批量插入
                for (Repeatability r : repeatabilityList) {
                    try {
                        Repeatability existing = RepeatabilityMapper.selectOne(
                                new QueryWrapper<Repeatability>()
                                        .eq("column_sn", columnSn)
                                        .eq("type", r.getType())
                                        .orderByDesc("updated_at")
                                        .last("limit 1")
                        );
                        if (existing != null) {
                            r.setId(existing.getId());
                            RepeatabilityMapper.updateById(r);
                        } else {
                            RepeatabilityMapper.insert(r);
                        }
                    } catch (DuplicateKeyException e) {
                        log.info("重复性数据已存在，跳过插入，columnSn={}, type={}", columnSn, r.getType());
                    }
                }
                log.info("成功插入{}条重复性数据", repeatabilityList.size());
            } catch (Exception e) {
                log.error("重复性数据插入失败: {}", e.getMessage());
                throw new DbException("重复性数据插入出现异常", e);
            }
        } else {
            log.warn("重复性数据为空");
        }
    }

    private ThalassemiaQualityControl createQC1(ThalassemiaDataDTO data) {
        ThalassemiaQualityControl qc1 = new ThalassemiaQualityControl();
        ThalassemiaDataDTO.QcRecords qcRecords = data.getDeviceData().getQcRecords();
        // QC1质控
        if (qcRecords.getQc1Lot() != null) {
            qc1.setQcType("QC1");
            qc1.setColumnSn(data.getDeviceData().getRecords().getColumnSn());
            qc1.setLot(qcRecords.getQc1Lot());
            qc1.setExpiryDate(LocalDate.parse(qcRecords.getQc1ExpiryDate()));

            qc1.setA1cConc(qcRecords.getQc1A1cConc());
            qc1.setA1cTestValue(qcRecords.getQc1A1cTestValue());
            qc1.setA1cTargetValue(qcRecords.getQc1A1cTarget());

            qc1.setA2Conc(qcRecords.getQc1A2Conc());
            qc1.setA2TestValue(qcRecords.getQc1A2TestValue());
            qc1.setA2TargetValue(qcRecords.getQc1A2Target());

            qc1.setFConc(qcRecords.getQc1FConc());
            qc1.setFTestValue(qcRecords.getQc1FTestValue());
            qc1.setFTargetValue(qcRecords.getQc1FTarget());
        }
        return qc1;
    }

    private ThalassemiaQualityControl createQC2(ThalassemiaDataDTO data) {
        ThalassemiaQualityControl qc2 = new ThalassemiaQualityControl();
        ThalassemiaDataDTO.QcRecords qcRecords = data.getDeviceData().getQcRecords();
        // QC2质控
        if (qcRecords.getQc2Lot() != null) {
            qc2.setQcType("QC2");
            qc2.setColumnSn(data.getDeviceData().getRecords().getColumnSn());
            qc2.setLot(qcRecords.getQc1Lot());

            qc2.setA1cConc(qcRecords.getQc2A1cConc());
            qc2.setA1cTestValue(qcRecords.getQc2A1cTestValue());
            qc2.setA1cTargetValue(qcRecords.getQc2A1cTarget());

            qc2.setA2Conc(qcRecords.getQc2A2Conc());
            qc2.setA2TestValue(qcRecords.getQc2A2TestValue());
            qc2.setA2TargetValue(qcRecords.getQc2A2Target());

            qc2.setFConc(qcRecords.getQc2FConc());
            qc2.setFTestValue(qcRecords.getQc2FTestValue());
            qc2.setFTargetValue(qcRecords.getQc2FTarget());

            qc2.setExpiryDate(LocalDate.parse(qcRecords.getQc1ExpiryDate()));
        }
        return qc2;
    }
}
