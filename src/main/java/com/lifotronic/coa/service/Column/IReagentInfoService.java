package com.lifotronic.coa.service.Column;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.lifotronic.coa.entity.Column.ReagentInfo;


public interface IReagentInfoService extends IService<ReagentInfo> {
    /**
     * 根据层析柱序列号查询试剂信息
     */
    Page<ReagentInfo> findByColumnSn(Page<ReagentInfo> page, String columnSn);

    /**
     * 根据试剂类型查询
     */
    Page<ReagentInfo> findByReagentType(Page<ReagentInfo> page, String reagentType);

    /**
     * 根据批次号查询
     */
    Page<ReagentInfo> findByBatchNo(Page<ReagentInfo> page, String batchNo);

    /**
     * 根据层析柱和试剂类型查询
     */
    Page<ReagentInfo> findByColumnAndType(Page<ReagentInfo> page, String columnSn, String reagentType);
}
