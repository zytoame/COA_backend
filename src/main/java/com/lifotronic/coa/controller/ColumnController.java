package com.lifotronic.coa.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lifotronic.coa.domain.dto.response.ApiResult;
import com.lifotronic.coa.domain.dto.request.ColumnUpdateRequest;
import com.lifotronic.coa.entity.Column.Device;
import com.lifotronic.coa.entity.Column.Repeatability;
import com.lifotronic.coa.entity.Column.ChromatographyColumn;
import com.lifotronic.coa.service.Column.IChromatographyColumnService;
import com.lifotronic.coa.service.Column.IRepeatabilityService;
import com.lifotronic.coa.service.IDeviceService;
import com.lifotronic.coa.utils.user.UserContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/column")
@RequiredArgsConstructor
@Tag(name = "层析柱管理")
public class ColumnController {

    private final IChromatographyColumnService chromatographyColumnService;
    private final IRepeatabilityService repeatabilityService;
    private final IDeviceService deviceService;

    @PostMapping("/advanced-search")
    @Operation(summary = "高级搜索层析柱")
    public Page<ChromatographyColumn> advancedSearch(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestBody Map<String, Object> params
            ){
        Page<ChromatographyColumn> page = new Page<>(pageNum, pageSize);
        return chromatographyColumnService.advancedSearch(page, params);
    }

    @GetMapping("/pending-review")
    @Operation(summary = "获取待审核层析柱列表")
    public Page<ChromatographyColumn> getPendingReviewColumns(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize
    ){
        Page<ChromatographyColumn> page = new Page<>(pageNum, pageSize);
        return chromatographyColumnService.findPendingReviewColumns(page);
    }

    @GetMapping("/unqualified")
    @Operation(summary = "获取不合格层析柱列表")
    public Page<ChromatographyColumn> getUnqualifiedColumns(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize
    ){
        Page<ChromatographyColumn> page = new Page<>(pageNum, pageSize);
        return chromatographyColumnService.findUnqualifiedColumns(page);
    }

    @GetMapping("/unmatched")
    @Operation(summary = "获取未匹配层析柱列表")
    public Page<ChromatographyColumn> getUnmatchedColumns(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String keyword
    ) {
        Page<ChromatographyColumn> page = new Page<>(pageNum, pageSize);
        return chromatographyColumnService.findUnmatchedColumns(page, keyword);
    }

    @PostMapping("/batch-approve")
    @Operation(summary = "批量审核通过")
    public boolean batchApprove(@RequestBody List<String> sns){
        return chromatographyColumnService.batchApprove(
                sns,
                UserContext.getUser()
        );
    }

    @PostMapping("/update-column-data")
    @Operation(summary = "更新层析柱数据并验证")
    public boolean updateColumnData(@RequestBody ColumnUpdateRequest request){
        return chromatographyColumnService.updateAndValidate(request);
    }

    @GetMapping("/repeatability")
    @Operation(summary = "查询层析柱重复性测值", description = "根据层析柱序列号查询重复性原始测值")
    public ApiResult getRepeatability(@RequestParam String columnSn) {
        List<Repeatability> list = repeatabilityService.list(
                new LambdaQueryWrapper<Repeatability>()
                        .eq(Repeatability::getColumnSn, columnSn)
                        .orderByDesc(Repeatability::getCreatedAt)
        );

        Map<String, List<BigDecimal>> result = new LinkedHashMap<>();
        for (Repeatability r : list) {
            if (r == null || r.getType() == null) continue;
            if (result.containsKey(r.getType())) continue;
            List<BigDecimal> values = JSON.parseArray(r.getTestValue(), BigDecimal.class);
            result.put(r.getType(), values);
        }

        return ApiResult.ok(result);
    }

    @DeleteMapping("/{columnSn}")
    @Operation(summary = "删除层析柱相关数据")
    public ApiResult deleteByColumnSn(
            @PathVariable String columnSn,
            @RequestParam(required = false, defaultValue = "ONLY_COLUMN") IChromatographyColumnService.DeleteMode deleteMode
    ) {
        Map<String, Object> result = chromatographyColumnService.deleteByColumnSn(columnSn, deleteMode);
        return ApiResult.ok(result);
    }

    @GetMapping("/devices")
    @Operation(summary = "获取设备列表")
    public List<Device> getDeviceList() {
        return deviceService.list();
    }

    @GetMapping("/device-trend")
    @Operation(summary = "获取设备趋势图数据")
    public List<DeviceTrendPoint> getDeviceTrend(
            @RequestParam String deviceSn,
            @RequestParam(required = false, defaultValue = "2000") Integer limit
    ) {
        List<ChromatographyColumn> list = chromatographyColumnService.listTrendByDeviceSn(deviceSn, limit);
        return list.stream()
                .map(c -> {
                    DeviceTrendPoint p = new DeviceTrendPoint();
                    p.setColumnSn(c.getColumnSn());
                    p.setProductSn(c.getProductSn());
                    p.setCreatedAt(c.getCreatedAt());
                    p.setPressure(c.getPressure());
                    p.setPeakTime(c.getPeakTime());
                    p.setSetTemperature(c.getSetTemperature());
                    return p;
                })
                .collect(Collectors.toList());
    }

    @Data
    public static class DeviceTrendPoint {
        private BigDecimal pressure;
        private BigDecimal peakTime;
        private BigDecimal setTemperature;
        private LocalDateTime createdAt;
        private String columnSn;
        private String productSn;
    }
}
