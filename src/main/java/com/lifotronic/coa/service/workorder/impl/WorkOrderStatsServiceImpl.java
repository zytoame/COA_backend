package com.lifotronic.coa.service.workorder.impl;

import com.lifotronic.coa.service.workorder.IWorkOrderStatsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class WorkOrderStatsServiceImpl implements IWorkOrderStatsService {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public Map<String, Object> getWorkOrderStats(Integer pageNum, Integer pageSize, String keyword) {
        long startNs = System.nanoTime();

        int pNum = pageNum == null || pageNum < 1 ? 1 : pageNum;
        int pSize = pageSize == null || pageSize < 1 ? 10 : pageSize;
        int offset = (pNum - 1) * pSize;

        String kw = StringUtils.hasText(keyword) ? keyword.trim() : null;
        log.info("工单统计查询开始: pageNum={}, pageSize={}, keyword={}", pNum, pSize, kw);

        try {
            String baseWhere = " WHERE m.aufnr IS NOT NULL AND m.aufnr <> '' ";
            String kwWhere = StringUtils.hasText(kw) ? " AND m.aufnr LIKE ? " : "";

            String countSql = "SELECT COUNT(DISTINCT m.aufnr) " +
                    "FROM sn_mapping m " +
                    baseWhere + kwWhere;

            String summarySql = "SELECT " +
                    "COUNT(*) AS totalRows, " +
                    "SUM(CASE WHEN c.id IS NOT NULL THEN 1 ELSE 0 END) AS doneRows, " +
                    "SUM(CASE WHEN c.id IS NULL THEN 1 ELSE 0 END) AS undoneRows, " +
                    "COUNT(DISTINCT m.aufnr) AS totalWorkOrders " +
                    "FROM sn_mapping m " +
                    "LEFT JOIN chromatography_columns c ON c.column_sn = m.column_sn " +
                    baseWhere + kwWhere;

            String listSql = "SELECT " +
                    "m.aufnr AS aufnr, " +
                    "COUNT(*) AS total, " +
                    "SUM(CASE WHEN c.id IS NOT NULL THEN 1 ELSE 0 END) AS done, " +
                    "SUM(CASE WHEN c.id IS NULL THEN 1 ELSE 0 END) AS undone " +
                    "FROM sn_mapping m " +
                    "LEFT JOIN chromatography_columns c ON c.column_sn = m.column_sn " +
                    baseWhere + kwWhere +
                    "GROUP BY m.aufnr " +
                    "ORDER BY m.aufnr DESC " +
                    "LIMIT ? OFFSET ?";

            Long total = queryLong(countSql, kw);
            Map<String, Object> summary = querySummary(summarySql, kw);
            List<Map<String, Object>> items = queryItems(listSql, kw, pSize, offset);

            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("pageNum", pNum);
            resp.put("pageSize", pSize);
            resp.put("total", total);
            resp.put("summary", summary);
            resp.put("items", items);
            return resp;
        } catch (Exception e) {
            log.error("工单统计查询失败: pageNum={}, pageSize={}, keyword={}", pNum, pSize, kw, e);
            throw e;
        } finally {
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            log.info("工单统计查询结束: pageNum={}, pageSize={}, keyword={}, costMs={}", pNum, pSize, kw, costMs);
        }
    }

    private Long queryLong(String sql, String keyword) {
        if (StringUtils.hasText(keyword)) {
            Long v = jdbcTemplate.queryForObject(sql, Long.class, like(keyword));
            return v == null ? 0L : v;
        }
        Long v = jdbcTemplate.queryForObject(sql, Long.class);
        return v == null ? 0L : v;
    }

    private Map<String, Object> querySummary(String sql, String keyword) {
        List<Map<String, Object>> list;
        if (StringUtils.hasText(keyword)) {
            list = jdbcTemplate.queryForList(sql, like(keyword));
        } else {
            list = jdbcTemplate.queryForList(sql);
        }
        Map<String, Object> row = list == null || list.isEmpty() ? null : list.get(0);
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalRows", getLong(row, "totalRows"));
        summary.put("doneRows", getLong(row, "doneRows"));
        summary.put("undoneRows", getLong(row, "undoneRows"));
        summary.put("totalWorkOrders", getLong(row, "totalWorkOrders"));

        long totalRows = (long) summary.get("totalRows");
        long doneRows = (long) summary.get("doneRows");
        double doneRate = totalRows <= 0 ? 0D : (doneRows * 1.0D / totalRows);
        summary.put("doneRate", doneRate);
        return summary;
    }

    private List<Map<String, Object>> queryItems(String sql, String keyword, int limit, int offset) {
        if (StringUtils.hasText(keyword)) {
            return jdbcTemplate.queryForList(sql, like(keyword), limit, offset);
        }
        return jdbcTemplate.queryForList(sql, limit, offset);
    }

    private Object like(String keyword) {
        return "%" + keyword + "%";
    }

    private long getLong(Map<String, Object> row, String key) {
        if (row == null) return 0L;
        Object v = row.get(key);
        if (v == null) return 0L;
        if (v instanceof Number) return ((Number) v).longValue();
        try {
            return Long.parseLong(String.valueOf(v));
        } catch (Exception e) {
            log.warn("parse long failed: key={}, value={}", key, v);
            return 0L;
        }
    }
}
