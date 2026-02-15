package com.lifotronic.coa.service.Column;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.lifotronic.coa.domain.dto.request.ColumnUpdateRequest;
import com.lifotronic.coa.entity.Column.ChromatographyColumn;

import java.util.List;
import java.util.Map;

public interface IChromatographyColumnService extends IService<ChromatographyColumn> {
    enum DeleteMode {
        /**
         * 仅删除柱子相关业务数据（不删除 reports，且不删除 device_message_* 等日志表）
         */
        ONLY_COLUMN,
        /**
         * 删除所有相关数据（包括 reports 与报告文件；仍不删除 device_message_* 等日志表）
         */
        ALL_WITH_REPORT
    }

    /**
     * 根据自编序列号查询
     */
    ChromatographyColumn getChromatographyColumn(String columnSn);

    /**
     * 根据成品序列号查询
     */
    ChromatographyColumn getByProductSn(String productSn);

    /**
     * 检查层析柱是否存在
     */
    boolean exists(String columnSn);

    /**
     * 高级搜索 - 多条件过滤层析柱
     */
    Page<ChromatographyColumn> advancedSearch(Page<ChromatographyColumn> page, Map<String, Object> searchParams);

    /**
     * 获取待审核层析柱列表（状态为"合格"的层析柱）
     */
    Page<ChromatographyColumn> findPendingReviewColumns(Page<ChromatographyColumn> page);

    /**
     * 获取不合格层析柱列表
     */
    Page<ChromatographyColumn> findUnqualifiedColumns(Page<ChromatographyColumn> page);

    /**
     * 未匹配层析柱列表：柱子表 product_sn 为空，且 sn_mapping 中无法提供 product_sn 映射
     */
    Page<ChromatographyColumn> findUnmatchedColumns(Page<ChromatographyColumn> page, String keyword);

    /**
     * 设备趋势图数据
     */
    List<ChromatographyColumn> listTrendByDeviceSn(String deviceSn, Integer limit);

    /**
     * 批量更新状态为“已审核”
     */
    boolean batchApprove(List<String> sns, String auditor);

    /**
     * 更新被修改的层析柱数据
     */
    boolean updateAndValidate(ColumnUpdateRequest request);

    /**
     * 按层析柱序列号删除相关数据
     */
    Map<String, Object> deleteByColumnSn(String columnSn, DeleteMode deleteMode);
}
