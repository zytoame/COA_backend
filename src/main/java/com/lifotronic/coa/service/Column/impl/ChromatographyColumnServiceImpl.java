package com.lifotronic.coa.service.Column.impl;

import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lifotronic.coa.common.exception.BusinessException;
import com.lifotronic.coa.annotation.LogRecord;
import com.lifotronic.coa.domain.dto.request.ColumnUpdateRequest;
import com.lifotronic.coa.entity.Column.ChromatographyColumn;
import com.lifotronic.coa.entity.Column.ReagentInfo;
import com.lifotronic.coa.entity.Column.Repeatability;
import com.lifotronic.coa.entity.Column.Report;
import com.lifotronic.coa.entity.Column.Standard;
import com.lifotronic.coa.entity.business.Glycation.GlycationCalibration;
import com.lifotronic.coa.entity.business.Glycation.GlycationInspection;
import com.lifotronic.coa.entity.business.Glycation.GlycationQualityControl;
import com.lifotronic.coa.entity.business.Thalassemia.ThalassemiaCalibration;
import com.lifotronic.coa.entity.business.Thalassemia.ThalassemiaInspection;
import com.lifotronic.coa.entity.business.Thalassemia.ThalassemiaQualityControl;
import com.lifotronic.coa.mapper.Column.ChromatographyColumnMapper;
import com.lifotronic.coa.service.Column.IChromatographyColumnService;
import com.lifotronic.coa.service.Column.IColumnValidationService;
import com.lifotronic.coa.service.Column.IReagentInfoService;
import com.lifotronic.coa.service.Column.IRepeatabilityService;
import com.lifotronic.coa.service.Glycation.IGlycationCalibrationService;
import com.lifotronic.coa.service.Glycation.IGlycationInspectionService;
import com.lifotronic.coa.service.Glycation.IGlycationQualityControlService;
import com.lifotronic.coa.service.Thalassemia.IThaCalibrationService;
import com.lifotronic.coa.service.Thalassemia.IThaInspectionService;
import com.lifotronic.coa.service.Thalassemia.IThaQCService;
import com.lifotronic.coa.service.report.IStandardService;
import com.lifotronic.coa.mapper.report.ReportMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ChromatographyColumnServiceImpl extends ServiceImpl<ChromatographyColumnMapper, ChromatographyColumn> implements IChromatographyColumnService {
    private final ChromatographyColumnMapper chromatographyColumnMapper;
    private final IRepeatabilityService repeatabilityService;
    private final IReagentInfoService reagentInfoService;
    private final IStandardService standardService;
    private final IColumnValidationService columnValidationService;
    private final IGlycationCalibrationService glycationCalibrationService;
    private final IGlycationInspectionService glycationInspectionService;
    private final IGlycationQualityControlService glycationQualityControlService;
    private final IThaCalibrationService thaCalibrationService;
    private final IThaInspectionService thaInspectionService;
    private final IThaQCService thaQCService;
    private final ReportMapper reportMapper;

    @Override
    public ChromatographyColumn getChromatographyColumn(String columnSn) {
        return chromatographyColumnMapper.selectOne(
                new QueryWrapper<ChromatographyColumn>()
                        .eq("column_sn", columnSn)
                        .orderByDesc("updated_at")
                        .last("limit 1")
        );
    }

    @Override
    public ChromatographyColumn getByProductSn(String productSn) {
        return chromatographyColumnMapper.selectOne(new LambdaQueryWrapper<ChromatographyColumn>()
                .eq(ChromatographyColumn::getProductSn, productSn)
                .orderByDesc(ChromatographyColumn::getUpdatedAt)
                .last("limit 1"));
    }

    /**
     * 更新并验证层析柱
     */
    @LogRecord(
            module = "column",
            type = "update",
            success = "更新层析柱数据并验证成功，columnSn={{#p0.columnSn}} {{#changeSummary}}",
            fail = "更新层析柱数据并验证失败，columnSn={{#p0.columnSn}} {{#changeSummary}}",
            bizNo = "{{#p0.columnSn}}"
    )
    @Override
    public boolean updateAndValidate(ColumnUpdateRequest request) {
        // 获取层析柱和标准
        ChromatographyColumn column = getChromatographyColumn(request.getColumnSn());
        Standard standard = standardService.getColumnStandard(request.getColumnSn());

        if(request.getSetTemperature() != null) {
            column.setSetTemperature(request.getSetTemperature());
        }
        if (request.getPressure() != null) {
            column.setPressure(request.getPressure());
        }
        if (request.getPeakTime() != null) {
            column.setPeakTime(request.getPeakTime());
        }
        if (request.getCvValue() != null) {
            column.setCvValue(request.getCvValue());
        }
        if (request.getRepeatabilityData() != null) {
            updateRepeatabilityData(column.getColumnSn(), request.getRepeatabilityData());
        }

        boolean tempOk = columnValidationService.isValueRange(column.getSetTemperature(), standard.getMinTemperature(), standard.getMaxTemperature());
        boolean pressureOk = columnValidationService.isValueRange(column.getPressure(), standard.getMinPressure(), standard.getMaxPressure());
        boolean peakTimeOk = columnValidationService.isValueRange(column.getPeakTime(), standard.getMinPeakTime(), standard.getMaxPeakTime());
        boolean cvOk = columnValidationService.isValueRange(column.getCvValue(), BigDecimal.valueOf(0), standard.getMaxCv());

        boolean qualified = tempOk && pressureOk && peakTimeOk && cvOk;
        column.setStatus(qualified ? "合格" : "不合格");

        column.setId(column.getId());
        column.setUpdatedAt(LocalDateTime.now());
        updateById(column);
        return qualified;
    }

    /**
     * 更新重复性数据
     */
    private void updateRepeatabilityData(String columnSn, Map<String, List<BigDecimal>> data) {
        data.forEach((type, values) -> {
            Repeatability repeatability = repeatabilityService.findByColumnAndType(columnSn, type);
            if (repeatability == null) {
                repeatability = new Repeatability();
                repeatability.setColumnSn(columnSn);
                repeatability.setType(type);
            }
            repeatability.setTestValue(JSON.toJSONString(values));
            repeatability.setTestSize(values.size());
            repeatability.setUpdatedAt(LocalDateTime.now());
            repeatabilityService.saveOrUpdate(repeatability);
        });
    }

    /**
     * 判断层析柱是否存在
     */
    @Override
    public boolean exists(String columnSn) {
        LambdaQueryWrapper<ChromatographyColumn> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(ChromatographyColumn::getColumnSn, columnSn);
        return count(queryWrapper) > 0;
    }

    @Override
    public Page<ChromatographyColumn> advancedSearch(Page<ChromatographyColumn> page, Map<String, Object> searchParams) {
        // sn参数
        String productSn = searchParams == null ? null : (String) searchParams.get("productSn");
        String columnSn = searchParams == null ? null : (String) searchParams.get("columnSn");

        LambdaQueryWrapper<ChromatographyColumn> queryWrapper = new LambdaQueryWrapper<>();
        // 根据传入的参数动态构建查询条件
        if (searchParams != null) {
            // 成品序列号
            if (StringUtils.hasText(productSn)) {
                queryWrapper.eq(ChromatographyColumn::getProductSn, productSn);
            }

            // 层析柱序列号
            if (StringUtils.hasText(columnSn)) {
                queryWrapper.eq(ChromatographyColumn::getColumnSn, columnSn);
            }
            // 检测模式
            if (StringUtils.hasText((String) searchParams.get("mode"))) {
                queryWrapper.eq(ChromatographyColumn::getMode, searchParams.get("mode"));
            }
            // 层析柱状态
            if (StringUtils.hasText((String) searchParams.get("status"))) {
                queryWrapper.eq(ChromatographyColumn::getStatus, searchParams.get("status"));
            }

            // SAP工单号AUFNR
            if (StringUtils.hasText((String) searchParams.get("aufnr"))) {
                queryWrapper.eq(ChromatographyColumn::getAufnr, searchParams.get("aufnr"));
            }
            // 仪器序列号
            if (StringUtils.hasText((String) searchParams.get("deviceSn"))) {
                queryWrapper.eq(ChromatographyColumn::getDeviceSn, searchParams.get("deviceSn"));
            }
            // 生产日期范围
            if (searchParams.get("productionDateStart") != null) {
                queryWrapper.ge(ChromatographyColumn::getProductionDate, searchParams.get("productionDateStart"));
            }
            if (searchParams.get("productionDateEnd") != null) {
                queryWrapper.le(ChromatographyColumn::getProductionDate, searchParams.get("productionDateEnd"));
            }
            // 失效日期范围
            if (searchParams.get("expiryDateStart") != null) {
                queryWrapper.ge(ChromatographyColumn::getExpiryDate, searchParams.get("expiryDateStart"));
            }
            if (searchParams.get("expiryDateEnd") != null) {
                queryWrapper.le(ChromatographyColumn::getExpiryDate, searchParams.get("expiryDateEnd"));
            }
            // 检测日期范围
            if (searchParams.get("inspectionDateStart") != null) {
                queryWrapper.ge(ChromatographyColumn::getInspectionDate, searchParams.get("inspectionDateStart"));
            }
            if (searchParams.get("inspectionDateEnd") != null) {
                queryWrapper.le(ChromatographyColumn::getInspectionDate, searchParams.get("inspectionDateEnd"));
            }
        }
        queryWrapper.orderByDesc(ChromatographyColumn::getCreatedAt);

        return page(page, queryWrapper);
    }

    /**
     * 获取待审核层析柱列表（状态为"合格"的层析柱）
     */
    @Override
    public Page<ChromatographyColumn> findPendingReviewColumns(Page<ChromatographyColumn> page) {
        return page(page, new LambdaQueryWrapper<ChromatographyColumn>()
                .eq(ChromatographyColumn::getStatus, "合格")
                .isNotNull(ChromatographyColumn::getProductSn)
                .ne(ChromatographyColumn::getProductSn, "")
                .orderByDesc(ChromatographyColumn::getCreatedAt));
    }

    /**
     * 获取不合格层析柱列表
     */
    @Override
    public Page<ChromatographyColumn> findUnqualifiedColumns(Page<ChromatographyColumn> page) {
        return page(page, new LambdaQueryWrapper<ChromatographyColumn>()
                .eq(ChromatographyColumn::getStatus, "不合格")
                .orderByDesc(ChromatographyColumn::getCreatedAt));
    }

    @Override
    public Page<ChromatographyColumn> findUnmatchedColumns(Page<ChromatographyColumn> page, String keyword) {
        LambdaQueryWrapper<ChromatographyColumn> queryWrapper = new LambdaQueryWrapper<>();

        // 1) 柱子表 product_sn 为空
        queryWrapper.and(w -> w.isNull(ChromatographyColumn::getProductSn)
                .or()
                .eq(ChromatographyColumn::getProductSn, ""));

        // 2) sn_mapping 无法提供 product_sn 映射（避免把“可通过映射回填”的也算未匹配）
        queryWrapper.apply(
                "NOT EXISTS (SELECT 1 FROM sn_mapping m " +
                        "WHERE m.column_sn = chromatography_columns.column_sn " +
                        "AND m.product_sn IS NOT NULL AND m.product_sn <> '')"
        );

        // 3) 关键字：优先用于定位 column_sn / aufnr / deviceSn
        if (StringUtils.hasText(keyword)) {
            String k = keyword.trim();
            queryWrapper.and(w -> w.like(ChromatographyColumn::getColumnSn, k)
                    .or()
                    .like(ChromatographyColumn::getAufnr, k)
                    .or()
                    .like(ChromatographyColumn::getDeviceSn, k));
        }

        queryWrapper.orderByDesc(ChromatographyColumn::getCreatedAt);
        return page(page, queryWrapper);
    }

    /**
     * 设备趋势图数据
     */
    @Override
    public List<ChromatographyColumn> listTrendByDeviceSn(String deviceSn, Integer limit) {
        int safeLimit = (limit == null || limit <= 0) ? 2000 : limit;
        return this.list(new LambdaQueryWrapper<ChromatographyColumn>()
                .eq(ChromatographyColumn::getDeviceSn, deviceSn)
                .orderByAsc(ChromatographyColumn::getCreatedAt)
                .last("limit " + safeLimit));
    }

    @LogRecord(
            module = "column",
            type = "approve",
            success = "批量审核{{#p0.size()}}个报告，操作人：{{#auditor}}",
            fail = "批量审核报告失败：{{#throwable.message}}",
            bizNo = "{{#p0.![#this]}}"
    )
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean batchApprove(List<String> sns, String auditor) {
        if(sns == null || sns.isEmpty()){
            return false;
        }

        // 对外允许只传 productSn；同时兼容旧的 columnSn
        LambdaQueryWrapper<ChromatographyColumn> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper
                .in(ChromatographyColumn::getColumnSn, sns)
                .or()
                .in(ChromatographyColumn::getProductSn, sns);

        List<ChromatographyColumn> columns = this.list(queryWrapper);

        // 审核后会进入生成报告流程：必须保证成品序列号已维护
        List<String> missingProductSn = columns.stream()
                .filter(c -> !StringUtils.hasText(c.getProductSn()))
                .map(ChromatographyColumn::getColumnSn)
                .filter(StringUtils::hasText)
                .collect(Collectors.toList());
        if (!missingProductSn.isEmpty()) {
            throw new BusinessException("以下层析柱未维护成品序列号，无法审核: " + String.join(",", missingProductSn));
        }

        for(ChromatographyColumn column : columns){
            column.setAuditor(auditor);
            column.setStatus("已审核");
            column.setAuditTime(LocalDateTime.now());
        }
        return this.updateBatchById(columns);
    }

    /**
     * 删除层析柱
     */
    @LogRecord(
            module = "column",
            type = "delete",
            success = "删除层析柱成功，层析柱序列号：{{#columnSn}}",
            fail = "删除层析柱失败：{{#throwable.message}}",
            bizNo = "{{#columnSn}}"
    )
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> deleteByColumnSn(String columnSn, DeleteMode deleteMode) {
        if (!StringUtils.hasText(columnSn)) {
            throw new BusinessException("columnSn不能为空");
        }

        DeleteMode safeMode = deleteMode == null ? DeleteMode.ONLY_COLUMN : deleteMode;
        if (!exists(columnSn)) {
            throw new BusinessException("层析柱不存在: " + columnSn);
        }

        // 删除重复性测值
        boolean deletedRepeatability = repeatabilityService.remove(
                new LambdaQueryWrapper<Repeatability>().eq(Repeatability::getColumnSn, columnSn)
        );
        // 删除试剂信息
        boolean deletedReagentInfo = reagentInfoService.remove(
                new LambdaQueryWrapper<ReagentInfo>().eq(ReagentInfo::getColumnSn, columnSn)
        );
        // 删除糖化校准
        boolean deletedGlycationCalibration = glycationCalibrationService.remove(
                new LambdaQueryWrapper<GlycationCalibration>().eq(GlycationCalibration::getColumnSn, columnSn)
        );
        // 删除糖化检测
        boolean deletedGlycationInspection = glycationInspectionService.remove(
                new LambdaQueryWrapper<GlycationInspection>().eq(GlycationInspection::getColumnSn, columnSn)
        );
        // 删除糖化质控
        boolean deletedGlycationQc = glycationQualityControlService.remove(
                new LambdaQueryWrapper<GlycationQualityControl>().eq(GlycationQualityControl::getColumnSn, columnSn)
        );
        // 删除地贫校准
        boolean deletedThaCalibration = thaCalibrationService.remove(
                new LambdaQueryWrapper<ThalassemiaCalibration>().eq(ThalassemiaCalibration::getColumnSn, columnSn)
        );
        // 删除地贫检测
        boolean deletedThaInspection = thaInspectionService.remove(
                new LambdaQueryWrapper<ThalassemiaInspection>().eq(ThalassemiaInspection::getColumnSn, columnSn)
        );
        // 删除地贫质控
        boolean deletedThaQc = thaQCService.remove(
                new LambdaQueryWrapper<ThalassemiaQualityControl>().eq(ThalassemiaQualityControl::getColumnSn, columnSn)
        );

        // 删除报告
        boolean deletedReports = false;
        if (safeMode == DeleteMode.ALL_WITH_REPORT) {
            List<Report> reports = reportMapper.selectList(
                    new LambdaQueryWrapper<Report>().eq(Report::getColumnSn, columnSn)
            );
            for (Report report : reports) {
                try {
                    if (report != null && StringUtils.hasText(report.getStoragePath())) {
                        Files.deleteIfExists(Paths.get(report.getStoragePath()));
                    }
                } catch (Exception ignored) {
                }
            }
            deletedReports = reportMapper.delete(
                    new LambdaQueryWrapper<Report>().eq(Report::getColumnSn, columnSn)
            ) >= 0;
        }

        // 删除层析柱
        boolean deletedColumns = this.remove(
                new LambdaQueryWrapper<ChromatographyColumn>().eq(ChromatographyColumn::getColumnSn, columnSn)
        );

        Map<String, Object> result = new HashMap<>();
        result.put("columnSn", columnSn);
        result.put("deleteMode", safeMode.name());
        result.put("repeatability", deletedRepeatability);
        result.put("reagent_info", deletedReagentInfo);
        result.put("glycation_calibration", deletedGlycationCalibration);
        result.put("glycation_inspection", deletedGlycationInspection);
        result.put("glycation_quality_control", deletedGlycationQc);
        result.put("thalassemia_calibration", deletedThaCalibration);
        result.put("thalalssemia_inspection", deletedThaInspection);
        result.put("thalassemia_quality_control", deletedThaQc);
        if (safeMode == DeleteMode.ALL_WITH_REPORT) {
            result.put("reports", deletedReports);
        }
        result.put("chromatography_columns", deletedColumns);
        return result;
    }
}
