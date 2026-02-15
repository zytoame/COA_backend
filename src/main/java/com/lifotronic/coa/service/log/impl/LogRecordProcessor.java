package com.lifotronic.coa.service.log.impl;

import com.lifotronic.coa.entity.OperationLog;
import com.lifotronic.coa.enums.OperationTypeEnum;
import com.lifotronic.coa.log.LogRecordContext;
import com.lifotronic.coa.log.LogTemplateParser;
import com.lifotronic.coa.utils.log.JsonUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Component
@Slf4j
@RequiredArgsConstructor
public class LogRecordProcessor {
    private final LogTemplateParser logTemplateParser;
    private final JsonUtils jsonUtils;

    /**
     * 构建操作日志实体
     */
    public OperationLog buildOperationLog(LogRecordContext context){
        //log.info("=== 开始 buildOperationLog ===");
        OperationLog operationLog = new OperationLog();

        // 解析模版生成描述
        String template = context.isSuccess() ?
                context.getSuccessTemplate() : context.getFailTemplate();
        String description = logTemplateParser.parseTemplate(template, context.getVariables());

        // 将解析后的描述设置回上下文
        context.setDescription(description);

        // 转换操作类型（String -> OperationType）
        OperationTypeEnum operationType = convertToOperationType(context.getType());

        // 设置基本信息
        operationLog.setModule(context.getModule())
                .setType(operationType)
                .setDescription(description)
                .setOperationTime(LocalDateTime.now())
                .setElapsedTime(context.getElapsedTime())
                .setStatus(context.isSuccess() ?
                        OperationLog.Status.SUCCESS.getCode() :
                        OperationLog.Status.FAILURE.getCode())
                .setOperatorId(context.getOperatorId())
                .setIpAddress(context.getIpAddress())
                .setRequestUri(context.getRequestUri())
                .setRequestMethod(context.getRequestMethod())
                .setRequestParams(jsonUtils.truncateRequestParams(context.getRequestParams()))
                .setBizNo(context.getBizNo());

        // 处理浏览器信息（存到extraData中）
        if (context.getUserAgent() != null) {
            operationLog.setExtraData(jsonUtils.toJson(
                    Map.of("userAgent", context.getUserAgent())
            ));
        }

        // 设置返回结果
        if (context.getResult() != null) {
            operationLog.setResponseResult(context.getResponseResult());
        }

        // 设置错误信息
        if (!context.isSuccess()) {
            String errorMessage = context.getThrowable() != null ?
                    context.getThrowable().getMessage() : "操作失败";
            operationLog.setErrorMessage(jsonUtils.truncateErrorMessage(errorMessage));
        }

        setExtraData(context, operationLog);

        return operationLog;
    }

    private void setExtraData(LogRecordContext context, OperationLog operationLog) {
        Map<String, Object> extraData = new HashMap<>();
        // 添加userAgent
        if (context.getUserAgent() != null) {
            extraData.put("userAgent", context.getUserAgent());
        }
        // 添加额外的自定义数据
        if (context.getExtraData() != null && !context.getExtraData().isEmpty()) {
            extraData.putAll(context.getExtraData());
        }
        if (!extraData.isEmpty()) {
            operationLog.setExtraData(jsonUtils.toJson(extraData));
        }
    }

    /**
     * 将字符串类型的操作类型转换为枚举
     */
    private OperationTypeEnum convertToOperationType(String typeStr) {
        if (typeStr == null || typeStr.isEmpty()) {
            return OperationTypeEnum.QUERY; // 默认值
        }

        // 1. 尝试按枚举名称匹配
        try {
            return OperationTypeEnum.valueOf(typeStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            // 2. 尝试按code匹配
            OperationTypeEnum typeByCode = OperationTypeEnum.fromCode(typeStr);
            if (typeByCode != null && typeByCode != OperationTypeEnum.QUERY) {
                return typeByCode;
            }

            // 3. 尝试按name匹配
            OperationTypeEnum typeByName = OperationTypeEnum.fromName(typeStr);
            if (typeByName != null && typeByName != OperationTypeEnum.QUERY) {
                return typeByName;
            }

            // 4. 特殊映射
            return switch (typeStr.toLowerCase()) {
                case "insert", "add" -> OperationTypeEnum.CREATE;
                case "modify" -> OperationTypeEnum.UPDATE;
                case "login" -> OperationTypeEnum.USER_LOGIN;
                case "logout" -> OperationTypeEnum.USER_LOGOUT;
                case "download" -> OperationTypeEnum.DOWNLOAD;
                case "preview" -> OperationTypeEnum.PREVIEW;
                default -> OperationTypeEnum.QUERY;
            };
        }
    }

}
