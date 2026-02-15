package com.lifotronic.coa.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lifotronic.coa.entity.OperationLog;
import com.lifotronic.coa.service.log.IOperationLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/system/operation-logs")
@RequiredArgsConstructor
@Tag(name = "操作日志")
public class OperationLogController {
    private final IOperationLogService operationLogService;

    @GetMapping("/search")
    @Operation(summary = "搜索操作日志")
    public Page<OperationLog> search(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String module,
            @RequestParam(required = false) String operatorName,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime startTime,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime endTime,
            @RequestParam(required = false) String keyword){
        return operationLogService.queryLogs(
                new Page<>(pageNum, pageSize),
                module, operatorName, type, status, startTime, endTime, keyword);
    }

//    @GetMapping("/statistics")
//    @Operation(summary = "获取操作统计")
//    public List<Map<String, Object>> getStatistics(
//            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDateTime start,
//            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDateTime end) {
//        return operationLogService.getOperationStatistics(start, end);
//    }
}
