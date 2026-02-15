package com.lifotronic.coa.service.workorder;

import java.util.Map;

public interface IWorkOrderStatsService {
    Map<String, Object> getWorkOrderStats(Integer pageNum, Integer pageSize, String keyword);
}
