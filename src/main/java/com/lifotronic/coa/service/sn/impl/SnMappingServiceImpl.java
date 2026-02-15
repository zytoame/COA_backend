package com.lifotronic.coa.service.sn.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lifotronic.coa.common.exception.BusinessException;
import com.lifotronic.coa.entity.Column.SnMapping;
import com.lifotronic.coa.mapper.Column.SnMappingMapper;
import com.lifotronic.coa.service.sn.ISnMappingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class SnMappingServiceImpl implements ISnMappingService {

    private final SnMappingMapper snMappingMapper;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    // 允许导入的最大行数
    private static final int MAX_IMPORT_ROWS = 20000;
    private static final int HEADER_SCAN_ROWS = 10;

    @Override
    public Map<String, Object> importXlsx(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("文件为空");
        }
        String filename = file.getOriginalFilename();
        if (!StringUtils.hasText(filename) || !filename.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw new BusinessException("仅支持.xlsx文件");
        }

        // 导入处理
        ImportSummary summary = new ImportSummary();
        String batchId = UUID.randomUUID().toString();
        List<Map<String, Object>> rows = new ArrayList<>();
        List<ParsedRow> parsedRows = new ArrayList<>();

        // 1) 读取Excel（事务外）
        try (InputStream in = file.getInputStream(); Workbook wb = WorkbookFactory.create(in)) {
            // 读取第一个工作表
            Sheet sheet = wb.getNumberOfSheets() > 0 ? wb.getSheetAt(0) : null;
            if (sheet == null) {
                throw new BusinessException("Excel没有工作表");
            }

            // 读取格式化器
            DataFormatter formatter = new DataFormatter();

            // 读取行
            int firstRow = sheet.getFirstRowNum();
            int lastRow = sheet.getLastRowNum();
            if (lastRow < firstRow) {
                throw new BusinessException("Excel没有数据行");
            }

            // 检查表头
            int headerRowIndex = -1;
            int[] idx = null;
            int scanEnd = Math.min(lastRow, firstRow + HEADER_SCAN_ROWS - 1);
            for (int r = firstRow; r <= scanEnd; r++) {
                Row candidate = sheet.getRow(r);
                if (candidate == null) {
                    continue;
                }
                int[] resolved = resolveHeaderIndexes(candidate, formatter);
                if (resolved != null) {
                    headerRowIndex = r;
                    idx = resolved;
                    break;
                }
            }
            if (idx == null) {
                throw new BusinessException("Excel表头解析失败：请在前" + HEADER_SCAN_ROWS + "行内包含列【aufnr/工单号】、【productSn/成品序列号】、【columnSn/自编序列号】");
            }
            int aufnrCol = idx[0];
            int productSnCol = idx[1];
            int columnSnCol = idx[2];
            int dataRowStart = headerRowIndex + 1;

            // 读取数据行（事务外）
            for (int r = dataRowStart; r <= lastRow; r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }

                // 读取单元格
                String aufnr = normalize(formatter.formatCellValue(row.getCell(aufnrCol)));       // 工单号
                String productSn = normalize(formatter.formatCellValue(row.getCell(productSnCol)));   // 成品序列号
                String columnSn = normalize(formatter.formatCellValue(row.getCell(columnSnCol)));    // 自编序列号

                if (!StringUtils.hasText(aufnr) && !StringUtils.hasText(productSn) && !StringUtils.hasText(columnSn)) {
                    continue;
                }

                Map<String, Object> rowInfo = new LinkedHashMap<>();
                rowInfo.put("rowNum", r + 1);
                rowInfo.put("aufnr", aufnr);
                rowInfo.put("productSn", productSn);
                rowInfo.put("columnSn", columnSn);

                ParsedRow pr = new ParsedRow();
                pr.rowNum = r + 1;
                pr.aufnr = aufnr;
                pr.productSn = productSn;
                pr.columnSn = columnSn;
                pr.rowInfo = rowInfo;

                // 统计总行数
                summary.total++;
                if (summary.total > MAX_IMPORT_ROWS) {
                    throw new BusinessException("单次最多允许导入" + MAX_IMPORT_ROWS + "行，请拆分文件后重试");
                }

                // 验证数据
                String error = validateRow(aufnr, productSn, columnSn);
                if (error != null) {
                    summary.fail++;
                    summary.errors.add("第" + (r + 1) + "行: " + error);
                    rowInfo.put("success", false);
                    rowInfo.put("errorMsg", error);
                    rows.add(rowInfo);
                    pr.valid = false;
                    parsedRows.add(pr);
                    continue;
                }

                // 先记录下来，DB写入放到事务里
                pr.valid = true;
                parsedRows.add(pr);
                rows.add(rowInfo);
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("导入序列号映射失败: filename={}‎", filename, e);
            throw new BusinessException("导入失败: " + e.getMessage());
        }

        // 2) DB写入 + 回填（事务内）
        Set<String> importedColumnSns = new LinkedHashSet<>();
        transactionTemplate.execute(status -> {
            for (ParsedRow pr : parsedRows) {
                if (!pr.valid) {
                    continue;
                }

                ImportRowResult rowResult = upsertMapping(pr.aufnr, pr.productSn, pr.columnSn, batchId);
                if (!rowResult.success) {
                    summary.fail++;
                    if (rowResult.action == ImportAction.CONFLICT) {
                        summary.conflict++;
                    }
                    summary.errors.add("第" + pr.rowNum + "行: " + rowResult.errorMsg);
                    pr.rowInfo.put("success", false);
                    pr.rowInfo.put("action", rowResult.action == null ? null : rowResult.action.name());
                    pr.rowInfo.put("errorMsg", rowResult.errorMsg);
                    continue;
                }

                summary.success++;
                if (rowResult.action == ImportAction.INSERT) {
                    summary.inserted++;
                } else if (rowResult.action == ImportAction.UPDATE) {
                    summary.updated++;
                } else if (rowResult.action == ImportAction.SKIP) {
                    summary.skipped++;
                }

                importedColumnSns.add(pr.columnSn);
                pr.rowInfo.put("success", true);
                pr.rowInfo.put("action", rowResult.action == null ? null : rowResult.action.name());
                pr.rowInfo.put("errorMsg", null);
            }

            if (!importedColumnSns.isEmpty()) {
                FillResult fillResult = fillProductSnByColumnSns(new ArrayList<>(importedColumnSns));
                summary.filledProductSn = fillResult.filledProductSn;
                summary.filledAufnr = fillResult.filledAufnr;
            }
            return null;
        });

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("batchId", batchId);
        resp.put("total", summary.total);
        resp.put("fail", summary.fail);
        resp.put("inserted", summary.inserted);
        resp.put("updated", summary.updated);
        resp.put("skipped", summary.skipped);
        resp.put("conflict", summary.conflict);
        resp.put("filledProductSn", summary.filledProductSn);
        resp.put("filledAufnr", summary.filledAufnr);
        resp.put("rows", rows);
        return resp;
    }

    @Override
    public Page<SnMapping> findUnmatchedMappings(Page<SnMapping> page, String batchId, Boolean all, String keyword) {
        boolean queryAll = all != null && all;
        if (!queryAll && !StringUtils.hasText(batchId)) {
            throw new BusinessException("batchId不能为空");
        }

        LambdaQueryWrapper<SnMapping> queryWrapper = new LambdaQueryWrapper<>();

        // 1) 默认按批次过滤（只看本次导入的未匹配）
        if (!queryAll) {
            queryWrapper.eq(SnMapping::getBatchId, batchId.trim());
        }

        // 2) 未匹配：映射表存在，但柱子表没有对应 column_sn
        queryWrapper.apply(
                "NOT EXISTS (SELECT 1 FROM chromatography_columns c WHERE c.column_sn = sn_mapping.column_sn)"
        );

        // 3) 关键字：按 column_sn / product_sn / aufnr 模糊搜索
        if (StringUtils.hasText(keyword)) {
            String k = keyword.trim();
            queryWrapper.and(w -> w.like(SnMapping::getColumnSn, k)
                    .or()
                    .like(SnMapping::getProductSn, k)
                    .or()
                    .like(SnMapping::getAufnr, k));
        }

        queryWrapper.orderByDesc(SnMapping::getCreatedAt);
        return snMappingMapper.selectPage(page, queryWrapper);
    }

     /* 增量回填柱子表的 product_sn
     *
     * 规则：
     * 1) 只回填 product_sn 为空的记录，避免覆盖已有数据
     * 2) 按本次导入涉及的 columnSn 集合回填，避免全表更新
     */
    private FillResult fillProductSnByColumnSns(List<String> importedColumnSns) {
        // 去重
        List<String> columnSns = distinct(importedColumnSns);
        if (columnSns.isEmpty()) {
            return FillResult.empty();
        }

        // 分批处理，避免SQL过长
        int filledProductSn = 0;
        int filledAufnr = 0;
        final int batchSize = 500;
        for (int i = 0; i < columnSns.size(); i += batchSize) {
            List<String> part = columnSns.subList(i, Math.min(i + batchSize, columnSns.size()));
            if (part.isEmpty()) {
                continue;
            }

            // 构建占位符和参数
            String inPlaceholders = String.join(",", Collections.nCopies(part.size(), "?"));
            Object[] args = part.toArray();

            // 先统计将要回填的数量（分别统计 product_sn 和 aufnr）
            String countProductSql = "SELECT COUNT(*) " +
                    "FROM chromatography_columns c " +
                    "JOIN sn_mapping m ON m.column_sn = c.column_sn " +
                    "WHERE (c.product_sn IS NULL OR c.product_sn = '') " +
                    "AND (m.product_sn IS NOT NULL AND m.product_sn <> '') " +
                    "AND c.column_sn IN (" + inPlaceholders + ")";

            String countAufnrSql = "SELECT COUNT(*) " +
                    "FROM chromatography_columns c " +
                    "JOIN sn_mapping m ON m.column_sn = c.column_sn " +
                    "WHERE (c.aufnr IS NULL OR c.aufnr = '') " +
                    "AND (m.aufnr IS NOT NULL AND m.aufnr <> '') " +
                    "AND c.column_sn IN (" + inPlaceholders + ")";

            Integer willFillProductObj = jdbcTemplate.queryForObject(countProductSql, Integer.class, args);
            Integer willFillAufnrObj = jdbcTemplate.queryForObject(countAufnrSql, Integer.class, args);
            int willFillProduct = willFillProductObj == null ? 0 : willFillProductObj;
            int willFillAufnr = willFillAufnrObj == null ? 0 : willFillAufnrObj;
            if (willFillProduct <= 0 && willFillAufnr <= 0) {
                continue;
            }

            // 执行更新
            String updateSql = "UPDATE chromatography_columns c " +
                    "JOIN sn_mapping m ON m.column_sn = c.column_sn " +
                    "SET " +
                    "c.product_sn = CASE WHEN (c.product_sn IS NULL OR c.product_sn = '') AND (m.product_sn IS NOT NULL AND m.product_sn <> '') THEN m.product_sn ELSE c.product_sn END, " +
                    "c.aufnr = CASE WHEN (c.aufnr IS NULL OR c.aufnr = '') AND (m.aufnr IS NOT NULL AND m.aufnr <> '') THEN m.aufnr ELSE c.aufnr END " +
                    "WHERE (" +
                    "((c.product_sn IS NULL OR c.product_sn = '') AND (m.product_sn IS NOT NULL AND m.product_sn <> '')) " +
                    "OR ((c.aufnr IS NULL OR c.aufnr = '') AND (m.aufnr IS NOT NULL AND m.aufnr <> ''))" +
                    ") " +
                    "AND c.column_sn IN (" + inPlaceholders + ")";

            // 执行更新语句
            jdbcTemplate.update(updateSql, args);
            filledProductSn += willFillProduct;
            filledAufnr += willFillAufnr;
        }

        return new FillResult(filledProductSn, filledAufnr);
    }

    /**
     * 插入或更新映射
     */
    private ImportRowResult upsertMapping(String aufnr, String productSn, String columnSn, String batchId) {
        // 先按productSn检查
        SnMapping byProduct = snMappingMapper.selectOne(new LambdaQueryWrapper<SnMapping>()
                .eq(SnMapping::getProductSn, productSn)
                .last("limit 1"));
        // 再按columnSn检查
        SnMapping byColumn = snMappingMapper.selectOne(new LambdaQueryWrapper<SnMapping>()
                .eq(SnMapping::getColumnSn, columnSn)
                .last("limit 1"));

        // 冲突检查
        SnMapping existing = byProduct != null ? byProduct : byColumn;
        if (existing == null) {
            SnMapping insert = new SnMapping();
            insert.setAufnr(aufnr);
            insert.setProductSn(productSn);
            insert.setColumnSn(columnSn);
            insert.setBatchId(batchId);
            try {
                snMappingMapper.insert(insert);
                return ImportRowResult.ok(ImportAction.INSERT);
            } catch (DuplicateKeyException e) {
                // 并发写入场景：可能是其他线程刚插入成功，这里回查后按幂等/冲突处理
                byProduct = snMappingMapper.selectOne(new LambdaQueryWrapper<SnMapping>()
                        .eq(SnMapping::getProductSn, productSn)
                        .last("limit 1"));
                byColumn = snMappingMapper.selectOne(new LambdaQueryWrapper<SnMapping>()
                        .eq(SnMapping::getColumnSn, columnSn)
                        .last("limit 1"));
                existing = byProduct != null ? byProduct : byColumn;
                if (existing == null) {
                    return ImportRowResult.fail("并发写入失败，请重试", false);
                }
            }
        }

        // 已存在，检查是否冲突
        if (!safeEquals(existing.getProductSn(), productSn) || !safeEquals(existing.getColumnSn(), columnSn)) {
            return ImportRowResult.fail("映射冲突：productSn与columnSn已存在其他绑定关系，请修正后重试", true);
        }

        // 已存在且一致：更新 batch_id；aufnr 仅在为空时补齐
        boolean needUpdate = false;
        SnMapping update = new SnMapping();
        update.setId(existing.getId());
        if (!safeEquals(existing.getBatchId(), batchId)) {
            update.setBatchId(batchId);
            needUpdate = true;
        }
        if (!StringUtils.hasText(existing.getAufnr()) && StringUtils.hasText(aufnr)) {
            update.setAufnr(aufnr);
            needUpdate = true;
        }
        if (needUpdate) {
            snMappingMapper.updateById(update);
            return ImportRowResult.ok(ImportAction.UPDATE);
        }
        return ImportRowResult.ok(ImportAction.SKIP);
    }

    /**
     * 验证行数据
     */
    private String validateRow(String aufnr, String productSn, String columnSn) {
        if (!StringUtils.hasText(productSn)) {
            return "productSn不能为空";
        }
        if (!StringUtils.hasText(columnSn)) {
            return "columnSn不能为空";
        }
        if (!StringUtils.hasText(aufnr)) {
            return "aufnr不能为空";
        }
        return null;
    }

    /**
     * 解析表头列索引
     */
    private int[] resolveHeaderIndexes(Row header, DataFormatter formatter) {
        if (header == null) {
            return null;
        }

        // 获取最后一个单元格索引
        int lastCell = header.getLastCellNum();
        if (lastCell <= 0) {
            return null;
        }

        Integer aufnrIdx = null;   // 工单号列索引
        Integer productIdx = null; // 成品序列号列索引
        Integer columnIdx = null;  // 自编序列号列索引

        // 遍历单元格
        for (int i = 0; i < lastCell; i++) {
            // 读取单元格内容
            String name = normalize(formatter.formatCellValue(header.getCell(i)));
            if (!StringUtils.hasText(name)) {
                continue;
            }
            // 转小写
            String n = name.toLowerCase(Locale.ROOT);

            // 匹配列名
            if (aufnrIdx == null && (n.contains("aufnr") || n.contains("工单") || n.contains("工单号"))) {
                aufnrIdx = i;
                continue;
            }

            if (productIdx == null && (n.contains("product") || n.contains("成品") || n.contains("成品序列") || n.contains("成品序列号") || n.contains("成品sn"))) {
                productIdx = i;
                continue;
            }

            if (columnIdx == null && (n.contains("column") || n.contains("自编") || n.contains("自编序列") || n.contains("自编序列号") || n.contains("columnsn"))) {
                columnIdx = i;
            }
        }

        if (aufnrIdx == null || productIdx == null || columnIdx == null) {
            return null;
        }
        return new int[]{aufnrIdx, productIdx, columnIdx};
    }

    /**
     * 规范化字符串
     */
    private String normalize(String s) {
        if (!StringUtils.hasText(s)) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    /**
     * 安全比较字符串（忽略大小写，处理null）
     */
    private boolean safeEquals(String a, String b) {
        String na = normalize(a);
        String nb = normalize(b);
        if (na == null && nb == null) return true;
        if (na == null || nb == null) return false;
        return na.equalsIgnoreCase(nb);
    }

    /**
     * 列表去重，保持顺序
     */
    private List<String> distinct(List<String> list) {
        if (list == null || list.isEmpty()) {
            return Collections.emptyList();
        }
        return new ArrayList<>(new LinkedHashSet<>(list));
    }

    /**
     * 导入汇总结果
     */
    private static class ImportSummary {
        int total = 0;
        int success = 0;
        int fail = 0;
        int inserted = 0;
        int updated = 0;
        int skipped = 0;
        int conflict = 0;
        int filledProductSn = 0;
        int filledAufnr = 0;
        List<String> errors = new ArrayList<>();
    }

    private static class ParsedRow {
        int rowNum;
        String aufnr;
        String productSn;
        String columnSn;
        boolean valid;
        Map<String, Object> rowInfo;
    }

    private static class FillResult {
        int filledProductSn;
        int filledAufnr;

        FillResult(int filledProductSn, int filledAufnr) {
            this.filledProductSn = filledProductSn;
            this.filledAufnr = filledAufnr;
        }

        static FillResult empty() {
            return new FillResult(0, 0);
        }
    }

    /**
     * 导入行结果
     */
    private static class ImportRowResult {
        boolean success;
        String errorMsg;
        ImportAction action;

        static ImportRowResult ok(ImportAction action) {
            ImportRowResult r = new ImportRowResult();
            r.success = true;
            r.action = action;
            return r;
        }

        static ImportRowResult fail(String msg, boolean conflict) {
            ImportRowResult r = new ImportRowResult();
            r.success = false;
            r.errorMsg = msg;
            if (conflict) {
                r.action = ImportAction.CONFLICT;
            }
            return r;
        }
    }

    private enum ImportAction {
        INSERT,
        UPDATE,
        SKIP,
        CONFLICT
    }
}
