package com.lifotronic.coa.service.log;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.lifotronic.coa.entity.OperationLog;
import com.lifotronic.coa.enums.OperationTypeEnum;
import com.lifotronic.coa.log.LogRecordContext;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public interface IOperationLogService extends IService<OperationLog> {

    boolean save(OperationLog operationLog);

    OperationLog getById(Long id);

    void deleteById(Long id);

    /**
     * 记录操作日志
     */
    void recordLog(OperationLog log);

    /**
     * 记录成功操作
     */
    void recordSuccessLog(String module, OperationTypeEnum type,
                          String description, Object requestParams,
                          Object responseResult, Long elapsedTime);

    /**
     * 记录失败操作
     */
    void recordFailureLog(String module, OperationTypeEnum type,
                          String description, Object requestParams,
                          String errorMessage, Long elapsedTime);

    // 注解自动记录字段
    void recordByAnnotation(LogRecordContext context);
    void recordByAnnotationAsync(LogRecordContext context);

    /**
     * 分页查询操作日志
     */
    Page<OperationLog> queryLogs(Page<OperationLog> page,
                                 String module, String operatorName,
                                 String type, Integer status,
                                 LocalDateTime startTime, LocalDateTime endTime,
                                 String keyword);

    /**
     * 获取操作统计
     */
    List<Map<String, Object>> getOperationStatistics(LocalDateTime start, LocalDateTime end);

    /**
     * 清理过期日志
     */
    int clearLogs(int retentionDays);
}
