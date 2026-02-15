package com.lifotronic.coa.log;

import lombok.extern.slf4j.Slf4j;
import org.springframework.expression.*;
import org.springframework.expression.spel.SpelEvaluationException;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Component
public class LogTemplateParser {
    private static final Pattern TEMPLATE_PATTERN = Pattern.compile("\\{\\{#([^}]+)\\}\\}");
    private final ExpressionParser expressionParser = new SpelExpressionParser();

    public String parseTemplate(String template, Map<String, Object> variables) {
        //log.info("=== parseTemplate 开始 ===");
        if (template == null || template.isEmpty()) {
            return template;
        }

        Matcher matcher = TEMPLATE_PATTERN.matcher(template);
        StringBuilder sb = new StringBuilder();

        while (matcher.find()) {
            String key = matcher.group(1).trim();
            Object value = evaluateExpression(key, variables);
            String replacement = value != null ? value.toString() : "";
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    /**
     * 内部执行表达式
     */
    private Object evaluateExpression(String key, Map<String, Object> variables) {
        //log.info("开始执行表达式: {}", key);
        if(key == null || key.isEmpty()) {
            return null;
        }
        try {
            // 恢复 '#' 前缀，保证以 #var 形式访问已注册的变量
            String exprStr = key.startsWith("#") ? key : "#" + key;
            Expression expr = expressionParser.parseExpression(exprStr);
            StandardEvaluationContext context = new StandardEvaluationContext();
            if (variables != null) {
                // 通过 context.setVariable 注册每个变量，模板使用 #var 形式访问
                variables.forEach(context::setVariable);
            }
            Object value = expr.getValue(context);
            return convertCollectionToString(value);
        } catch (SpelEvaluationException e) {
            return null;
        } catch (Exception e) {
            log.warn("表达式 {} 执行失败: {}", key, e.getMessage());
            return null;
        }
    }

    private Object convertCollectionToString(Object value) {
        if(value == null){
            return null;
        }
        if(value instanceof Collection){
            Collection<?> collection = (Collection<?>) value;
            return String.join(", ", collection.stream()
                    .map(Object::toString)
                    .toArray(String[]::new));
        } else {
            return value;
        }
    }

    /**
     * 执行SpEL表达式
     */
    public Object parseExpression(String expression, EvaluationContext context) {
        try {
            Expression expr = expressionParser.parseExpression(expression);
            return expr.getValue(context);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 提取模板变量
     */
    public String[] extractVariables(String template) {
        return TEMPLATE_PATTERN.matcher(template)
                .results()
                .map(match -> match.group(1).trim())
                .toArray(String[]::new);
    }
}
