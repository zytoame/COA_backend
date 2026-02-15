package com.lifotronic.coa.controller;

import com.lifotronic.coa.domain.dto.response.ApiResult;
import com.lifotronic.coa.service.workorder.IWorkOrderStatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;

@RestController
@RequestMapping("/api/work-order")
@RequiredArgsConstructor
@Tag(name = "工单统计")
public class WorkOrderStatsController {

    private final IWorkOrderStatsService workOrderStatsService;

    @GetMapping("/stats")
    @Operation(summary = "工单统计（按aufnr分组）")
    public ApiResult stats(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String keyword
    ) {
        Map<String, Object> data = workOrderStatsService.getWorkOrderStats(pageNum, pageSize, keyword);
        return ApiResult.ok(data);
    }
}
