package com.lifotronic.coa.controller.test;

import com.lifotronic.coa.config.sap.SapConnection;
import com.lifotronic.coa.domain.dto.response.ApiResult;
import com.lifotronic.coa.utils.math.CalculationUtil;
import com.sap.conn.jco.JCoFunction;
import com.sap.conn.jco.JCoStructure;
import com.sap.conn.jco.JCoTable;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/sap-test")
@RequiredArgsConstructor
@Tag(name = "SAP测试")
public class SapTestController {

    private final ObjectProvider<SapConnection> sapConnectionProvider;

    @GetMapping("/zsd071/dates")
    @Operation(summary = "测试：根据序列号(columnSn=GI_GERNR)从SAP获取生产日期/失效日期")
    public ApiResult queryProductionAndExpiryDates(@RequestParam String columnSn) {
        // 1) 基础参数校验：避免请求把空字符串传入SAP
        if (!StringUtils.hasText(columnSn)) {
            return ApiResult.fail("columnSn不能为空");
        }

        // 2) 获取 SAP 连接：如果 SAP 未启用或连接不可用，直接提示
        SapConnection sapConnection = sapConnectionProvider.getIfAvailable();
        if (sapConnection == null) {
            return ApiResult.fail("SAP 未启用或不可用");
        }

        try {
            // 3) 获取并执行 RFC 函数：ZSD071
            JCoFunction function = sapConnection.getFunction("ZSD071");

            // 4) 设置入参：GI_GERNR = 序列号
            var importParams = function.getImportParameterList();
            if (importParams != null) {
                importParams.setValue("GI_GERNR", columnSn.trim());
            }

            function.execute(sapConnection.getDestination());

            // 5) 读取返回结构 ES_OUT：如果 TYPE=E，说明 SAP 业务失败
            String esType = null;
            String esMessage = null;
            var exportParams = function.getExportParameterList();
            if (exportParams != null) {
                JCoStructure esOut = exportParams.getStructure("ES_OUT");
                if (esOut != null) {
                    esType = esOut.getString("TYPE");
                    esMessage = esOut.getString("MESSAGE");
                    if (StringUtils.hasText(esType) && esType.equalsIgnoreCase("E")) {
                        return ApiResult.fail("SAP查询失败: " + esMessage);
                    }
                }
            }

            // 6) 读取表 O_DATA：兼容有些RFC把表放在 tableParams，有些放在 exportParams
            JCoTable table = null;
            var tableParams = function.getTableParameterList();
            if (tableParams != null) {
                table = tableParams.getTable("O_DATA");
            }
            if (table == null && exportParams != null) {
                table = exportParams.getTable("O_DATA");
            }
            if (table == null || table.getNumRows() <= 0) {
                return ApiResult.fail("SAP未返回O_DATA");
            }

            // 7) 在 O_DATA 中匹配当前序列号，读取 HSDAT/VFDAT
            String targetSn = columnSn.trim();
            String hsdat = null;
            String vfdat = null;
            for (int i = 0; i < table.getNumRows(); i++) {
                table.setRow(i);
                String gernr = table.getString("GERNR");
                if (!StringUtils.hasText(gernr)) {
                    continue;
                }
                if (!targetSn.equalsIgnoreCase(gernr.trim())) {
                    continue;
                }
                hsdat = table.getString("HSDAT");
                vfdat = table.getString("VFDAT");
                break;
            }

            if (!StringUtils.hasText(hsdat) || !StringUtils.hasText(vfdat)) {
                return ApiResult.fail("SAP未查到该序列号的生产日期/失效日期: " + targetSn);
            }

            // 8) 尝试解析日期（SAP DATS 一般为 yyyyMMdd）
            String productionDate = null;
            String expiryDate = null;
            try {
                LocalDate p = CalculationUtil.parseFlexibleDate(hsdat);
                LocalDate e = CalculationUtil.parseFlexibleDate(vfdat);
                if (p == null || e == null) {
                    return ApiResult.fail("SAP日期解析失败: HSDAT=" + hsdat + ", VFDAT=" + vfdat);
                }
                productionDate = p.format(DateTimeFormatter.ISO_LOCAL_DATE);
                expiryDate = e.format(DateTimeFormatter.ISO_LOCAL_DATE);
            } catch (Exception e) {
                return ApiResult.fail("SAP日期解析失败: HSDAT=" + hsdat + ", VFDAT=" + vfdat);
            }

            // 9) 返回给前端：同时返回原始值和解析后的值，便于你核对
            Map<String, Object> result = new HashMap<>();
            result.put("columnSn", targetSn);
            result.put("ES_OUT_TYPE", esType);
            result.put("ES_OUT_MESSAGE", esMessage);
            result.put("HSDAT", hsdat);
            result.put("VFDAT", vfdat);
            result.put("productionDate", productionDate);
            result.put("expiryDate", expiryDate);
            result.put("rows", table.getNumRows());
            return ApiResult.ok(result);
        } catch (Exception e) {
            log.error("SAP测试接口调用失败: columnSn={}", columnSn, e);
            return ApiResult.fail("SAP调用异常: " + e.getMessage());
        }
    }
}
