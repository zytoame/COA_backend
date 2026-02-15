package com.lifotronic.coa.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lifotronic.coa.annotation.LogRecord;
import com.lifotronic.coa.domain.dto.response.ApiResult;
import com.lifotronic.coa.entity.Column.Standard;
import com.lifotronic.coa.service.report.IStandardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/column")
@RequiredArgsConstructor
@Tag(name = "层析柱管理", description = "层析柱标准查询和验证接口")
public class StandardController {

    private final IStandardService standardService;

    @Operation(summary = "查询层析柱标准", description = "根据层析柱序列号和秒数查询标准")
    @GetMapping("/standard")
    public ApiResult getColumnStandard(
            @Parameter(description = "层析柱序列号") @RequestParam String columnSn) {
        Standard standard = standardService.getColumnStandard(columnSn);
        if (standard == null) {
            return ApiResult.fail("未找到对应的层析柱标准");
        }

        return ApiResult.ok(standard);
    }

    @GetMapping("/standard/list")
    @Operation(summary = "标准/模板列表", description = "按条件列出层析柱标准模板")
    public ApiResult listStandards(
            @RequestParam(required = false) String columnPrefix,
            @RequestParam(required = false) Integer seconds,
            @RequestParam(required = false) Standard.StandardType standardType
    ) {
        List<Standard> list = standardService.listStandards(columnPrefix, seconds, standardType);
        return ApiResult.ok(list, (long) (list == null ? 0 : list.size()));
    }

    @PostMapping("/standard")
    @Operation(summary = "新增层析柱标准", description = "新增层析柱标准配置")
    public ApiResult addColumnStandard(@RequestBody Standard standard) {
        boolean success = standardService.addColumnStandard(standard);
        if (success) {
            return ApiResult.ok("新增层析柱标准成功");
        } else {
            return ApiResult.fail("新增层析柱标准失败");
        }
    }

    @PutMapping("/standard")
    @Operation(summary = "修改层析柱标准", description = "修改层析柱标准配置")
    public ApiResult updateColumnStandard(@RequestBody Standard standard) {
        boolean success = standardService.updateColumnStandard(standard);
        if (success) {
            return ApiResult.ok("修改层析柱标准成功");
        } else {
            return ApiResult.fail("修改层析柱标准失败");
        }
    }

    @GetMapping("/standard/management/list")
    @Operation(summary = "标准列表(管理页面)", description = "按条件列出层析柱标准配置")
    public ApiResult listStandardsForManagement(
            @RequestParam(required = false) String columnPrefix,
            @RequestParam(required = false) Integer seconds,
            @RequestParam(required = false) Standard.StandardType standardType
    ) {
        List<Standard> list = standardService.listStandards(columnPrefix, seconds, standardType);
        return ApiResult.ok(list, (long) (list == null ? 0 : list.size()));
    }

    @LogRecord(
            module = "standard",
            type = "delete",
            success = "删除层析柱标准成功，columnPrefix={{#columnPrefix}}",
            fail = "删除层析柱标准失败，columnPrefix={{#columnPrefix}}",
            bizNo = "{{#columnPrefix}}"
    )
    @DeleteMapping("/standard")
    @Operation(summary = "删除层析柱标准", description = "根据层析柱前缀删除标准配置")
    public ApiResult deleteColumnStandard(String columnPrefix) {
        boolean success = standardService.remove(
                new LambdaQueryWrapper<Standard>()
                        .eq(Standard::getColumnPrefix, columnPrefix)
        );
        if (success) {
            return ApiResult.ok("删除层析柱标准成功");
        } else {
            return ApiResult.fail("删除层析柱标准失败");
        }
    }

    @DeleteMapping("/standard/{id}")
    @Operation(summary = "删除层析柱标准(按ID)", description = "根据ID删除单条标准配置")
    public ApiResult deleteColumnStandardById(@PathVariable Long id) {
        boolean success = standardService.removeById(id);
        if (success) {
            return ApiResult.ok("删除层析柱标准成功");
        } else {
            return ApiResult.fail("删除层析柱标准失败");
        }
    }
}
