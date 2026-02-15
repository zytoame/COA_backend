package com.lifotronic.coa.aspect;


import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lifotronic.coa.annotation.LogRecord;
import com.lifotronic.coa.log.LogRecordContext;
import com.lifotronic.coa.log.LogTemplateParser;
import com.lifotronic.coa.domain.dto.request.ColumnUpdateRequest;
import com.lifotronic.coa.service.log.IOperationLogService;
import com.lifotronic.coa.utils.user.UserContext;
import jakarta.annotation.Resource;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import org.springframework.http.ResponseEntity;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import static java.util.Arrays.copyOf;

/**
 * 日志记录切面
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class LogRecordAspect {
    @Resource
    private LogTemplateParser logTemplateParser;
    private final IOperationLogService operationLogService;
    private final ObjectMapper objectMapper;

    /**
     * 定义切点：所有带有@LogRecord注解的方法
     */
    @Pointcut("@annotation(com.lifotronic.coa.annotation.LogRecord)")
    public void logRecordPointcut() {}

    @Around("logRecordPointcut()")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        // 获取方法签名和注解
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        LogRecord annotation = AnnotationUtils.findAnnotation(method, LogRecord.class);

        if (annotation == null) {
            return joinPoint.proceed();
        }

        // 1. 创建日志上下文
        LogRecordContext context = createLogRecordContext(joinPoint, annotation);

        // 2. 立即快照请求参数，防御式拷贝并序列化（必须在 proceed 之前）
        //initArgsSnapshot(joinPoint, context);
//        Object[] args = joinPoint.getArgs();
//        String reqJson = objectMapper.writeValueAsString(args);
//        context.setRequestParams(reqJson);
//        context.addVariable("requestParamsJson", reqJson);

        // 检查条件是否满足
        if(!checkCondition(annotation.condition(), joinPoint, context)){
            return joinPoint.proceed();
        }

        // 执行目标方法
        try {
            // 预处理：收集模版变量
            preProcess(context, joinPoint);
            //log.info("预处理后变量: {}", context.getVariables().keySet());

            // 执行方法
            Object result = joinPoint.proceed();
            context.setResult(result);
            if (annotation.recordResult() && shouldRecordResult(result)) {
                String responseJson = objectMapper.writeValueAsString(result);
                context.setResponseResult(truncate(responseJson, 4096));
            } else {
                context.setResponseResult(null);
            }
            context.addVariable("result", result);

            // 方法执行后重新收集变量
//            postProcess(context, joinPoint, result);
//            log.info("后处理后变量: {}", context.getVariables().keySet());
//            log.info("page变量是否存在: {}", context.getVariables().containsKey("page"));

            // 解析业务标识
            parseBizNo(context);
            return result;
        } catch (Throwable throwable) {
            context.setThrowable(throwable);
            String errorMsg = throwable.getMessage();
            if (errorMsg == null || errorMsg.isBlank()) {
                errorMsg = throwable.getClass().getSimpleName();
            }
            context.addVariable("errorMsg", errorMsg);
            context.addVariable("exceptionType", throwable.getClass().getName());
            throw throwable;
        }finally {
            context.setEndTime(LocalDateTime.now());

            // 判断成功/失败状态
            boolean success = context.isSuccess();
            context.setSuccess(success);

            // 记录日志
            recordLog(context, annotation.async());
            log.info("成功记录日志, module={}, type={}, success={}, bizNo={}",
                    context.getModule(), context.getType(), success, context.getBizNo());
        }
    }

    private boolean shouldRecordResult(Object result) {
        if (result == null) {
            return false;
        }
        if (result instanceof byte[]) {
            return false;
        }
        if (result instanceof ByteArrayResource || result instanceof Resource || result instanceof StreamingResponseBody) {
            return false;
        }
        if (result instanceof ResponseEntity<?> responseEntity) {
            Object body = responseEntity.getBody();
            if (body == null) {
                return false;
            }
            if (body instanceof byte[]) {
                return false;
            }
            if (body instanceof ByteArrayResource || body instanceof Resource || body instanceof StreamingResponseBody) {
                return false;
            }
        }
        return true;
    }

    private String truncate(String s, int maxLen) {
        if (s == null) {
            return null;
        }
        if (maxLen <= 0) {
            return "";
        }
        return s.length() > maxLen ? s.substring(0, maxLen) + "..." : s;
    }

    // 在创建 LogRecordContext 时对 args 做防御性拷贝并立即序列化快照
    private void initArgsSnapshot(JoinPoint joinPoint, LogRecordContext context) {
        Object[] args = joinPoint.getArgs();
        Object[] argsCopy = args != null ? Arrays.copyOf(args, args.length) : new Object[0];

        // 只序列化“安全”的参数快照，过滤 request/response/session 等
        List<Object> safeSnapshot = new ArrayList<>();
        for (Object a : argsCopy) {
            if (a == null) {
                safeSnapshot.add(null);
                continue;
            }
            // 过滤常见不该记录的类型
            if (a instanceof ServletRequest
                    || a instanceof ServletResponse
                    || a instanceof org.springframework.web.multipart.MultipartFile
                    || a instanceof org.springframework.validation.BindingResult) {
                safeSnapshot.add(a.getClass().getSimpleName());
                continue;
            }
            // 可根据需要增加更多类型判断
            safeSnapshot.add(a);
        }

        // 立即把请求参数快照为 JSON 字符串，避免后续对象被修改影响记录
        try {
            String reqJson = objectMapper.writeValueAsString(safeSnapshot);
            String truncated = truncate(reqJson, 2000);
            context.setRequestParams(truncated);
            context.addVariable("requestParamsJson", truncated);
        } catch (Exception e) {
            // 序列化失败时退回到简单 toString
            String fallback = Arrays.toString(safeSnapshot.toArray());
            String truncated = truncate(fallback, 2000);
            context.setRequestParams(truncated);
            context.addVariable("requestParamsJson", truncated);
            log.warn("请求参数快照序列化失败，使用 fallback: {}", fallback, e);
        }
    }

    private void recordLog(LogRecordContext context, boolean async) {
        try {
            if (async) {
                operationLogService.recordByAnnotationAsync(context);
            } else {
                operationLogService.recordByAnnotation(context);
            }
        } catch (Exception e) {
            log.warn("操作日志写入失败，已忽略(不影响主流程): uri={}, method={}, module={}, type={}",
                    context.getRequestUri(), context.getRequestMethod(), context.getModule(), context.getType(), e);
        }
    }

    /**
     * 创建日志上下文
     */
    private LogRecordContext createLogRecordContext(ProceedingJoinPoint joinPoint, LogRecord annotation) throws JsonProcessingException {
        LogRecordContext context = new LogRecordContext();
        // 设置方法信息
        Object[] args = joinPoint.getArgs() != null ? copyOf(joinPoint.getArgs(), joinPoint.getArgs().length) : new Object[0];
        //log.info("Original Args: {}", args);

        context.setTarget(joinPoint.getTarget())
                .setMethod(((MethodSignature)joinPoint.getSignature()).getMethod())
                .setArgs(args)
                .setStartTime(LocalDateTime.now());

        // 设置日志配置
        context.setSuccessTemplate(annotation.success())
                .setFailTemplate(annotation.fail())
                .setAsync(annotation.async())
                .setRecordParams(annotation.recordParams())
                .setRecordResult(annotation.recordResult())
                .setModule(annotation.module())
                .setType(annotation.type())
                .setBizType(annotation.bizType())
                .setBizNo(annotation.bizNo());

        // MultipartFile/ServletRequest 等对象无法安全序列化，必须做“安全快照”
        initArgsSnapshot(joinPoint, context);

        // 设置请求信息
        setRequestInfo(context);

        return context;
    }

    private void setRequestInfo(LogRecordContext context) {
        try {
            ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if(attributes != null){
                HttpServletRequest request = attributes.getRequest();
                context.setRequestUri(request.getRequestURI())
                        .setRequestMethod(request.getMethod())
                        .setIpAddress(getClientIp(request))
                        .setUserAgent(request.getHeader("User-Agent"));
            }
        } catch (Exception e) {
            log.warn("获取请求信息失败",e);
        }
    }

    private String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("Proxy-Client-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("WL-Proxy-Client-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        }
        return ip;
    }

    /**
     * 检查条件
     */
    private boolean checkCondition(String condition, ProceedingJoinPoint joinPoint, LogRecordContext context) {
        if(condition == null || condition.isEmpty()){
            return true;
        }
        try {
            StandardEvaluationContext spelContext = new StandardEvaluationContext();

            Map<String, Object> variables = getSpELVariables(joinPoint, context);
            variables.forEach(spelContext::setVariable);

            return Boolean.TRUE.equals(logTemplateParser.parseExpression(condition, spelContext));
        } catch (Exception e) {
            log.warn("检查条件失败，默认记录日志",e);
            return true;
        }
    }

    private Map<String, Object> getSpELVariables(ProceedingJoinPoint joinPoint, LogRecordContext context) {
//        Map<String, Object> variables = new HashMap<>(context.getVariables());
//
//        // 添加方法参数
//        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
//        String[] paramNames = signature.getParameterNames();
//        Object[] paramValues = joinPoint.getArgs();
//
//        for (int i = 0; i < paramNames.length; i++) {
//            variables.put(paramNames[i], paramValues[i]);
//        }
//
//        // 添加结果变量
//        if (context.getResult() != null) {
//            variables.put("result", context.getResult());
//        }
//
//        return variables;
        // 从 context 拷贝已有变量（context 在 initArgsSnapshot 已加入 requestParamsJson）
        Map<String, Object> variables = new HashMap<>();
        if (context.getVariables() != null) {
            variables.putAll(context.getVariables());
        }

        // 优先使用 context 中的 args 快照（防御拷贝），如果没有则回退到 joinPoint.getArgs()
        Object[] paramValues = context.getArgs();
        if (paramValues == null || paramValues.length == 0) {
            paramValues = joinPoint.getArgs();
        }

        // 获取参数名（安全检查）
        String[] paramNames;
        try {
            MethodSignature signature = (MethodSignature) joinPoint.getSignature();
            paramNames = signature.getParameterNames();
        } catch (Exception e) {
            paramNames = null;
        }

        if (paramNames != null && paramValues != null) {
            int len = Math.min(paramNames.length, paramValues.length);
            for (int i = 0; i < len; i++) {
                variables.put(paramNames[i], paramValues[i]);
            }
        }

        // 添加 result（如果已有）
        if (context.getResult() != null) {
            variables.put("result", context.getResult());
        }

        return variables;
    }

    /**
     * 预处理：收集模版变量
     */
    private void preProcess(LogRecordContext context, ProceedingJoinPoint joinPoint) {
        try {
            MethodSignature signature = (MethodSignature) joinPoint.getSignature();
            String[] parameterNames = signature.getParameterNames();
            Object[] paramValues = joinPoint.getArgs();

            for (int i = 0; i < parameterNames.length; i++) {
                context.addVariable(parameterNames[i], paramValues[i]);
                context.addVariable("p" + i, paramValues[i]);
            }

            context.setOperatorId(UserContext.getUser());
            context.addVariable("operator", UserContext.getUser());

            // 变更摘要：用于在操作描述中展示“从 -> 到”
            ColumnUpdateRequest updateRequest = null;
            if (paramValues != null) {
                for (Object v : paramValues) {
                    if (v instanceof ColumnUpdateRequest r) {
                        updateRequest = r;
                        break;
                    }
                }
            }
            if (updateRequest != null && updateRequest.getChangeLogs() != null && !updateRequest.getChangeLogs().isEmpty()) {
                List<ColumnUpdateRequest.ChangeLogItem> logs = updateRequest.getChangeLogs();
                String items = logs.stream()
                        .map(it -> String.format("%s: %s -> %s",
                                safe(it.getFieldPath()),
                                safe(it.getOldValue()),
                                safe(it.getNewValue())))
                        .collect(Collectors.joining("; "));
                String summary = String.format("变更%d条: %s%s",
                        logs.size(),
                        items);
                
                context.addVariable("changeSummary", summary);
            } else {
                context.addVariable("changeSummary", "");
            }
        } catch (Exception e) {
            log.warn("预处理失败",e);
        }
    }

    private String safe(String s) {
        if (s == null) {
            return "";
        }
        String t = s.replace("\n", " ").replace("\r", " ");
        return t.length() > 120 ? t.substring(0, 120) + "..." : t;
    }

    /**
     * 后处理：方法执行后更新变量
     */
    private void postProcess(LogRecordContext context, ProceedingJoinPoint joinPoint, Object result) {
        try {
            //log.info("开始后处理");
            MethodSignature signature = (MethodSignature) joinPoint.getSignature();
            String[] parameterNames = signature.getParameterNames();
            Object[] paramValues = joinPoint.getArgs();

            // 重新添加参数变量（此时page已经包含数据）
            for (int i = 0; i < parameterNames.length; i++) {
                context.addVariable(parameterNames[i], paramValues[i]);

                // 同时更新简写别名
                context.addVariable("p" + (i + 1), paramValues[i]);
            }

            // 添加result变量
            context.addVariable("result", result);

            // 重新解析bizNo（现在records有数据了）
            parseBizNo(context);

        } catch (Exception e) {
            log.warn("后处理失败", e);
        }
    }

    /**
     * 解析业务标识
     */
    private void parseBizNo(LogRecordContext context) {
        String bizNoTemplate = context.getBizNo();
        //log.info("bizNo(contextGetBizNo): {}", bizNoTemplate);
        if (bizNoTemplate == null || bizNoTemplate.isEmpty()) {
            return;
        }

        Map<String, Object> vars = context.getVariables();
        if (vars == null) {
            vars = new HashMap<>();
            context.setVariables(vars);
        }

        try {
            String s = logTemplateParser.parseTemplate(bizNoTemplate, vars);

            //log.info("bizNo: {}", s);
            // 忽略 parse 返回的占位符 "{{#...}}"
            if (!s.startsWith("{{#")) {
                context.setBizNo(s);
                context.addVariable("bizNo", s);
            } else {
                log.debug("bizNo 解析返回占位符，忽略: {}", s);
            }

        } catch (Exception e) {
            log.warn("解析 bizNo 失败，不写入: {}", bizNoTemplate, e);
        }
    }
}
