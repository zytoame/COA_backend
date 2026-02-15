package com.lifotronic.coa.utils.math;

import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

@Slf4j
public class CalculationUtil {

    /**
     * 灵活解析日期字符串，支持多种格式
     * @param dateStr
     * @return
     */
    public static LocalDate parseFlexibleDate(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) {
            return null;
        }

        String v = dateStr.trim();
        DateTimeFormatter[] formatters = new DateTimeFormatter[]{
                DateTimeFormatter.BASIC_ISO_DATE,
                DateTimeFormatter.ofPattern("yyyy-MM-dd"),
                DateTimeFormatter.ofPattern("dd-MM-yy"),
                DateTimeFormatter.ofPattern("yy-MM-dd"),
                DateTimeFormatter.ofPattern("dd-MM-yyyy")
        };

        for (DateTimeFormatter f : formatters) {
            try {
                return LocalDate.parse(v, f);
            } catch (DateTimeParseException ignored) {
            }
        }
        return null;
    }

    /**
     * 计算CV值（变异系数）
     * CV = (标准差 / 平均值) * 100%
     */
    public static BigDecimal calculateCV(List<BigDecimal> data) {
        if (data == null || data.isEmpty()) {
            return BigDecimal.ZERO;
        }

        // 计算平均值
        BigDecimal mean = data.stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(data.size()), 6, RoundingMode.HALF_UP);

        // 计算标准差
        BigDecimal variance = data.stream()
                .map(value -> value.subtract(mean).pow(2))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(data.size()), 6, RoundingMode.HALF_UP);

        BigDecimal stdDev = new BigDecimal(Math.sqrt(variance.doubleValue()));

        // 计算CV值
        if (mean.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }

        return stdDev.divide(mean, 6, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100));
    }

    /**
     * 判断是否在有效期内
     */
    public static boolean isWithinExpiryDate(String expiryDate) {
        if (expiryDate == null || expiryDate.isEmpty()) {
            return true; // 没有有效期信息视为有效
        }
        try {
            LocalDate expiry = parseFlexibleDate(expiryDate);
            if (expiry == null) {
                throw new DateTimeParseException("unsupported date format", expiryDate, 0);
            }
            LocalDate today = LocalDate.now();
            return !today.isAfter(expiry);
        } catch (Exception e) {
            log.warn("有效期格式错误: {}", expiryDate);
            return false;
        }
    }
}