package com.lifotronic.coa.integration.sap.zsd071;

import com.lifotronic.coa.config.sap.SapConnection;
import com.lifotronic.coa.integration.sap.SapCallResult;
import com.lifotronic.coa.utils.math.CalculationUtil;
import com.sap.conn.jco.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class Zsd071ClientImpl implements Zsd071Client {
    private static final String RFC_NAME = "ZSD071";
    private static final String TABLE_O_DATA = "O_DATA";

    private final ObjectProvider<SapConnection> sapConnectionProvider;

    /**
     * 查询匹配的层析柱
     */
    @Override
    public SapCallResult<List<String>> queryMatchedGernr(Map<String, Object> searchParams) {
        SapConnection sapConnection = sapConnectionProvider.getIfAvailable();
        if (sapConnection == null) {
            log.info("SAP RFC {} 未执行：SapConnection 不可用，searchParams={}", RFC_NAME, searchParams);
            return SapCallResult.fail("SAP 未启用或不可用");
        }

        try {
            // 获取 RFC 函数
            JCoFunction function = sapConnection.getFunction(RFC_NAME);

            JCoParameterList importParams = function.getImportParameterList();
            // 销售订单号
            setImportIfHasText(importParams, "GI_VBELN", searchParams == null ? null : searchParams.get("GI_VBELN"));
            // 工单号
            setImportIfHasText(importParams, "GI_AUFNR", searchParams == null ? null : searchParams.get("GI_AUFNR"));
            // 预留单号
            setImportIfHasText(importParams, "GI_RSNUM", searchParams == null ? null : searchParams.get("GI_RSNUM"));
            // 非生产领料号
            setImportIfHasText(importParams, "GI_ZDH", searchParams == null ? null : searchParams.get("GI_ZDH"));
            // 备货单号
            setImportIfHasText(importParams, "GI_ZBHLS", searchParams == null ? null : searchParams.get("GI_ZBHLS"));

            // 执行 RFC 调用
            log.info(
                    "SAP RFC {} 开始调用，GI_VBELN={}, GI_AUFNR={}, GI_RSNUM={}, GI_ZDH={}, GI_ZBHLS={}",
                    RFC_NAME,
                    searchParams == null ? null : searchParams.get("GI_VBELN"),
                    searchParams == null ? null : searchParams.get("GI_AUFNR"),
                    searchParams == null ? null : searchParams.get("GI_RSNUM"),
                    searchParams == null ? null : searchParams.get("GI_ZDH"),
                    searchParams == null ? null : searchParams.get("GI_ZBHLS")
            );
            function.execute(sapConnection.getDestination());

            // 读取错误信息
            String esOutError = readEsOutError(function);
            if (StringUtils.hasText(esOutError)) {
                String msg = esOutError.trim();
                log.warn("SAP RFC {} 返回错误: {}", RFC_NAME, msg);
                if ("查询失败！".equals(msg) || "查询失败".equalsIgnoreCase(msg)) {
                    return SapCallResult.fail("SAP 未查到匹配数据");
                }
                return SapCallResult.fail("SAP 查询失败: " + esOutError);
            }

            // 读取返回的表数据
            JCoTable table = getTable(function, TABLE_O_DATA);
            if (table == null) {
                log.info("SAP RFC {} 返回表 {} 为空", RFC_NAME, TABLE_O_DATA);
                return SapCallResult.ok(Collections.emptyList());
            }

            log.info("SAP RFC {} 返回表 {} 行数: {}", RFC_NAME, TABLE_O_DATA, table.getNumRows());

            // 打印RFC调用返回的表字段
            logJcoTableSample(RFC_NAME, TABLE_O_DATA, table, 10);

            // 提取唯一的层析柱序号
            Set<String> gernrs = new HashSet<>();
            for (int i = 0; i < table.getNumRows(); i++) {
                table.setRow(i);
                String gernr = table.getString("GERNR");
                if (StringUtils.hasText(gernr)) {
                    gernrs.add(gernr.trim());
                }
            }
            log.info("SAP RFC {} 提取 GERNR 数量: {}", RFC_NAME, gernrs.size());
            return SapCallResult.ok(new ArrayList<>(gernrs));
        } catch (JCoException e) {
            log.warn("SAP RFC {} 调用异常: {}", RFC_NAME, e.getMessage(), e);
            return SapCallResult.fail("SAP 查询异常: " + e.getMessage());
        }
    }

    /**
     * 根据层析柱序号查询标准版本
     */
    @Override
    public SapCallResult<String> queryStandardTypeByGernr(String gernr) {
        if (!StringUtils.hasText(gernr)) {
            return SapCallResult.fail("gernr不能为空");
        }

        SapConnection sapConnection = sapConnectionProvider.getIfAvailable();
        if (sapConnection == null) {
            return SapCallResult.fail("SAP 未启用或不可用");
        }

        String targetSn = gernr.trim();
        try {
            JCoFunction function = sapConnection.getFunction(RFC_NAME);

            var importParams = function.getImportParameterList();
            setImportIfHasText(importParams, "GI_GERNR", targetSn);

            function.execute(sapConnection.getDestination());

            String esOutError = readEsOutError(function);
            if (StringUtils.hasText(esOutError)) {
                String msg = esOutError.trim();
                if ("查询失败！".equals(msg) || "查询失败".equalsIgnoreCase(msg)) {
                    return SapCallResult.fail("SAP 未查到该序列号的标准版本信息: " + targetSn);
                }
                return SapCallResult.fail("SAP 查询失败: " + esOutError);
            }

            JCoTable table = getTable(function, TABLE_O_DATA);
            if (table == null || table.getNumRows() <= 0) {
                return SapCallResult.fail("SAP 未返回 O_DATA");
            }

            logJcoTableSample(RFC_NAME, TABLE_O_DATA, table, 10);

            for (int i = 0; i < table.getNumRows(); i++) {
                table.setRow(i);
                String rowGernr = table.getString("GERNR");
                if (!StringUtils.hasText(rowGernr)) {
                    continue;
                }
                if (!targetSn.equalsIgnoreCase(rowGernr.trim())) {
                    continue;
                }

                String standardType = detectStandardTypeFromRow(table);
                if (!StringUtils.hasText(standardType)) {
                    return SapCallResult.fail("SAP 未返回标准版本(CN/EN)字段: " + targetSn);
                }
                return SapCallResult.ok(standardType);
            }

            return SapCallResult.fail("SAP 未查到该序列号的标准版本信息: " + targetSn);
        } catch (JCoException e) {
            log.warn("SAP RFC {} 调用异常: {}", RFC_NAME, e.getMessage(), e);
            return SapCallResult.fail("SAP 查询异常: " + e.getMessage());
        }
    }

    /**
     * 根据层析柱序号查询生产日期和失效日期
     */
    @Override
    public SapCallResult<Zsd071Dates> queryDatesByGernr(String gernr) {
        if (!StringUtils.hasText(gernr)) {
            return SapCallResult.fail("gernr不能为空");
        }

        // 获取 SAP 连接
        SapConnection sapConnection = sapConnectionProvider.getIfAvailable();
        if (sapConnection == null) {
            return SapCallResult.fail("SAP 未启用或不可用");
        }

        // 目标序列号
        String targetSn = gernr.trim();

        try {
            // 获取 RFC 函数
            JCoFunction function = sapConnection.getFunction(RFC_NAME);

            // 设置输入参数
            var importParams = function.getImportParameterList();
            setImportIfHasText(importParams, "GI_GERNR", targetSn);

            // 执行 RFC 调用
            function.execute(sapConnection.getDestination());

            // 读取错误信息
            String esOutError = readEsOutError(function);
            if (StringUtils.hasText(esOutError)) {
                String msg = esOutError.trim();
                if ("查询失败！".equals(msg) || "查询失败".equalsIgnoreCase(msg)) {
                    return SapCallResult.fail("SAP 未查到该序列号的生产日期/失效日期: " + targetSn);
                }
                return SapCallResult.fail("SAP 查询失败: " + esOutError);
            }

            // 读取返回的表数据
            JCoTable table = getTable(function, TABLE_O_DATA);
            if (table == null || table.getNumRows() <= 0) {
                return SapCallResult.fail("SAP 未返回 O_DATA");
            }

            // 打印RFC调用返回的表字段
            logJcoTableSample(RFC_NAME, TABLE_O_DATA, table, 10);

            // 生产日期
            String hsdat = null;
            // 失效日期
            String vfdat = null;
            for (int i = 0; i < table.getNumRows(); i++) {
                table.setRow(i);
                String rowGernr = table.getString("GERNR");
                if (!StringUtils.hasText(rowGernr)) {
                    continue;
                }
                if (!targetSn.equalsIgnoreCase(rowGernr.trim())) {
                    continue;
                }
                hsdat = table.getString("HSDAT");
                vfdat = table.getString("VFDAT");
                break;
            }

            if (!StringUtils.hasText(hsdat) || !StringUtils.hasText(vfdat)) {
                return SapCallResult.fail("SAP 未查到该序列号的生产日期/失效日期: " + targetSn);
            }

            // SAP 可能返回占位日期（如 0000-00-00/00000000）
            if (isInvalidSapDate(hsdat) || isInvalidSapDate(vfdat)) {
                return SapCallResult.fail("SAP 未维护该序列号的生产日期/失效日期: " + targetSn
                        + ", HSDAT=" + hsdat + ", VFDAT=" + vfdat);
            }

            // 生产日期
            LocalDate productionDate;
            // 失效日期
            LocalDate expiryDate;
            try {
                productionDate = CalculationUtil.parseFlexibleDate(hsdat);
                expiryDate = CalculationUtil.parseFlexibleDate(vfdat);
                if (productionDate == null || expiryDate == null) {
                    return SapCallResult.fail("SAP 日期格式解析失败: HSDAT=" + hsdat + ", VFDAT=" + vfdat);
                }
            } catch (Exception e) {
                return SapCallResult.fail("SAP 日期格式解析失败: HSDAT=" + hsdat + ", VFDAT=" + vfdat);
            }

            return SapCallResult.ok(new Zsd071Dates(productionDate, expiryDate));
        } catch (JCoException e) {
            log.warn("SAP RFC {} 调用异常: {}", RFC_NAME, e.getMessage(), e);
            return SapCallResult.fail("SAP 查询异常: " + e.getMessage());
        }
    }

    /**
     * 设置导入参数，如果值不为空
     */
    private static void setImportIfHasText(JCoParameterList importParams, String key, Object value) {
        if (importParams == null || value == null) {
            return;
        }
        String text = value.toString();
        if (!StringUtils.hasText(text)) {
            return;
        }
        importParams.setValue(key, text.trim());
    }

    private static boolean isInvalidSapDate(String dateStr) {
        if (!StringUtils.hasText(dateStr)) {
            return true;
        }
        String v = dateStr.trim();
        return "0000-00-00".equals(v) || "00000000".equals(v);
    }

    /**
     * 读取 ES_OUT 结构中的错误信息
     * @param function RFC 函数
     */
    private static String readEsOutError(JCoFunction function) {
        if (function == null) {
            return null;
        }
        // 获取输出参数列表
        var exportParams = function.getExportParameterList();
        if (exportParams == null) {
            return null;
        }

        // 获取 ES_OUT 结构
        JCoStructure esOut = exportParams.getStructure("ES_OUT");
        if (esOut == null) {
            return null;
        }

        String type = esOut.getString("TYPE");
        String message = esOut.getString("MESSAGE");
        if (StringUtils.hasText(type) && type.equalsIgnoreCase("E")) {
            return message;
        }
        return null;
    }

    /**
     * 获取表参数
     * @param function RFC 函数
     * @param tableName 表名
     */
    private static JCoTable getTable(JCoFunction function, String tableName) {
        if (function == null || !StringUtils.hasText(tableName)) {
            return null;
        }

        // 先从表参数列表中获取
        JCoTable table = null;
        var tableParams = function.getTableParameterList();
        if (tableParams != null) {
            table = tableParams.getTable(tableName);
        }
        if (table != null) {
            return table;
        }

        // 再从输出参数中获取
        var exportParams = function.getExportParameterList();
        if (exportParams != null) {
            return exportParams.getTable(tableName);
        }
        return null;
    }

    /**
     * 记录 JCoTable 的样本数据
     * @param rfcName RFC 函数名
     * @param tableName 表名
     * @param table 表对象
     * @param maxRows 最大行数
     */
    private static void logJcoTableSample(String rfcName, String tableName, JCoTable table, int maxRows) {
        if (!log.isDebugEnabled() || table == null) {
            return;
        }

        int numRows;
        try {
            numRows = table.getNumRows();
        } catch (Exception e) {
            log.debug("{} 返回 {} 行数获取失败: {}", rfcName, tableName, e.getMessage());
            return;
        }

        log.debug("{} 返回 {} 行数: {}", rfcName, tableName, numRows);

        int sample = Math.min(numRows, Math.max(maxRows, 0));
        JCoRecordMetaData meta;
        try {
            meta = (JCoRecordMetaData) table.getMetaData();
        } catch (Exception e) {
            log.debug("{} 返回 {} 元数据获取失败: {}", rfcName, tableName, e.getMessage());
            return;
        }

        int fieldCount = meta.getFieldCount();
        for (int i = 0; i < sample; i++) {
            table.setRow(i);
            StringBuilder sb = new StringBuilder();
            for (int f = 0; f < fieldCount; f++) {
                if (f > 0) {
                    sb.append(", ");
                }
                String fieldName = meta.getName(f);
                String value;
                try {
                    value = table.getString(fieldName);
                } catch (Exception e) {
                    value = "";
                }
                sb.append(fieldName).append("=").append(value);
            }
            log.debug("{} {}[{}]: {}", rfcName, tableName, i, sb);
        }
    }

    private static String detectStandardTypeFromRow(JCoTable row) {
        if (row == null) {
            return null;
        }

        String zgjgnText;
        try {
            zgjgnText = row.getString("ZGJGN_T");
        } catch (Exception e) {
            zgjgnText = null;
        }
        if (StringUtils.hasText(zgjgnText)) {
            String t = zgjgnText.trim();
            if (t.contains("国内")) {
                return "CN";
            }
            if (t.contains("国际")) {
                return "EN";
            }
        }

        String zgjgnCode;
        try {
            zgjgnCode = row.getString("ZGJGN");
        } catch (Exception e) {
            zgjgnCode = null;
        }
        if (StringUtils.hasText(zgjgnCode)) {
            String c = zgjgnCode.trim();
            if (c.contains("国内")) {
                return "CN";
            }
            if (c.contains("国际")) {
                return "EN";
            }
        }

        JCoRecordMetaData meta;
        try {
            meta = (JCoRecordMetaData) row.getMetaData();
        } catch (Exception e) {
            return null;
        }
        int fieldCount = meta.getFieldCount();
        for (int f = 0; f < fieldCount; f++) {
            String fieldName = meta.getName(f);
            String v;
            try {
                v = row.getString(fieldName);
            } catch (Exception e) {
                continue;
            }
            if (!StringUtils.hasText(v)) {
                continue;
            }
            String text = v.trim();
            if ("CN".equalsIgnoreCase(text)) {
                return "CN";
            }
            if ("EN".equalsIgnoreCase(text)) {
                return "EN";
            }
            if ("中文".equalsIgnoreCase(text)) {
                return "CN";
            }
            if ("英文".equalsIgnoreCase(text)) {
                return "EN";
            }
        }
        return null;
    }
}
