package com.lifotronic.coa.service.log.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lifotronic.coa.common.exception.LogRecordException;
import com.lifotronic.coa.entity.OperationLog;
import com.lifotronic.coa.enums.OperationTypeEnum;
import com.lifotronic.coa.log.LogRecordContext;
import com.lifotronic.coa.mapper.log.OperationLogMapper;
import com.lifotronic.coa.service.log.IOperationLogService;
import com.lifotronic.coa.utils.user.UserContext;
import com.lifotronic.coa.utils.log.JsonUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class OperationLogServiceImpl extends ServiceImpl<OperationLogMapper, OperationLog> implements IOperationLogService {

    private final JsonUtils jsonUtils;
    private final LogRecordProcessor logRecordProcessor;

    @Override
    public boolean save(OperationLog operationLog) {
        try {
            // 统一在保存前补齐创建时间（避免依赖数据库默认值）
            if (operationLog.getCreatedAt() == null) {
                operationLog.setCreatedAt(LocalDateTime.now());
            }

            boolean ok = super.save(operationLog);
            log.debug("操作日志保存成功: id={}", operationLog.getId());
            return ok;
        } catch (Exception e) {
            log.error("保存操作日志失败", e);
            throw new LogRecordException("保存操作日志失败",e);
        }
    }

    @Override
    public OperationLog getById(Long id) {
        // 显式实现接口方法，内部直接复用 ServiceImpl
        return super.getById(id);
    }

    @Override
    public void deleteById(Long id) {
        // 接口约定为 void，这里不关心返回值
        removeById(id);
    }

    @Override
    public void recordLog(OperationLog operationLog) {
        try {
            operationLog.setOperationTime(LocalDateTime.now());
            this.save(operationLog);
            log.debug("操作日志记录成功");
        } catch (Exception e) {
            log.error("记录操作日志失败",e);
        }
    }

    @Override
    public void recordSuccessLog(String module, OperationTypeEnum type,
                                 String description, Object requestParams,
                                 Object responseResult, Long elapsedTime) {
        OperationLog operationLog = new OperationLog();
        operationLog.setModule(module)
                .setType(type)
                .setDescription(description)
                .setRequestParams(jsonUtils.truncateRequestParams(jsonUtils.toJson(requestParams)))
                .setStatus(OperationLog.Status.SUCCESS.getCode())
                .setElapsedTime(elapsedTime)
                .setOperationTime(LocalDateTime.now())
                .setOperatorId(UserContext.getUser());

        recordLog(operationLog);
    }

    @Override
    public void recordFailureLog(String module, OperationTypeEnum type, String description, Object requestParams, String errorMessage, Long elapsedTime) {
        OperationLog operationLog = new OperationLog();
        operationLog.setModule(module)
                .setType(type)
                .setDescription(description)
                .setRequestParams(jsonUtils.truncateRequestParams(jsonUtils.toJson(requestParams)))
                .setErrorMessage(jsonUtils.truncateErrorMessage(errorMessage))
                .setElapsedTime(elapsedTime)
                .setOperationTime(LocalDateTime.now())
                .setOperatorId(UserContext.getUser());
        recordLog(operationLog);
    }

    @Override
    public void recordByAnnotation(LogRecordContext context) {
        //log.info("=== 开始 recordByAnnotation ===");

        // 调用 LogRecordProcessor
        OperationLog operationLog = logRecordProcessor.buildOperationLog(context);
        save(operationLog);
    }

    @Override
    @Async("logRecordExecutor")
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordByAnnotationAsync(LogRecordContext context) {
        recordByAnnotation(context);
    }

    @Override
    public Page<OperationLog> queryLogs(Page<OperationLog> page,
                                        String module, String operatorId,
                                        String type, Integer status,
                                        LocalDateTime startTime, LocalDateTime endTime,
                                        String keyword) {
        LambdaQueryWrapper<OperationLog> queryWrapper = new LambdaQueryWrapper<>();

        if (StringUtils.hasText(module)) {
            queryWrapper.eq(OperationLog::getModule, module);
        }
        if (StringUtils.hasText(operatorId)) {
            queryWrapper.eq(OperationLog::getOperatorId, operatorId);
        }
        if (StringUtils.hasText(type)) {
            // 支持按code或name查询
            try {
                // 尝试按code查询
                OperationTypeEnum typeEnum = OperationTypeEnum.fromCode(type);
                if (typeEnum != null) {
                    queryWrapper.eq(OperationLog::getType, typeEnum);
                } else {
                    // 尝试按name查询
                    typeEnum = OperationTypeEnum.fromName(type);
                    if (typeEnum != null) {
                        queryWrapper.eq(OperationLog::getType, typeEnum);
                    } else {
                        // 如果都不是，尝试直接字符串匹配（支持前端传枚举名称）
                        for (OperationTypeEnum enumValue : OperationTypeEnum.values()) {
                            if (enumValue.name().equalsIgnoreCase(type)) {
                                queryWrapper.eq(OperationLog::getType, enumValue);
                                break;
                            }
                        }
                    }
                }
            } catch (Exception e) {
                log.warn("操作类型查询参数转换失败:{}", type,e);
            }
        }
        if (status != null) {
            queryWrapper.eq(OperationLog::getStatus, status);
        }
        if (startTime != null) {
            queryWrapper.ge(OperationLog::getOperationTime, startTime);
        }
        if (endTime != null) {
            queryWrapper.le(OperationLog::getOperationTime, endTime);
        }
        // 关键字模糊查询
        if (StringUtils.hasText(keyword)) {
            queryWrapper.and(wrapper -> wrapper
                    .like(OperationLog::getDescription, keyword)
                    .or()
                    .like(OperationLog::getRequestUri, keyword)
            );
        }

        queryWrapper.orderByDesc(OperationLog::getOperationTime);
        return this.page(page, queryWrapper);
    }

    @Override
    public List<Map<String, Object>> getOperationStatistics(LocalDateTime start, LocalDateTime end) {
        return List.of();
    }

    @Override
    public int clearLogs(int retentionDays) {
        if (retentionDays <= 0) {
            log.warn("保留天数必须大于0: {}", retentionDays);
            return 0;
        }

        LocalDateTime cutoffTime = LocalDateTime.now().minusDays(retentionDays);
        LambdaQueryWrapper<OperationLog> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.lt(OperationLog::getOperationTime, cutoffTime);

        int count = this.baseMapper.delete(queryWrapper);
        log.info("清理了{}天前的操作日志，删除了{}条记录", retentionDays, count);
        return count;
    }

}
