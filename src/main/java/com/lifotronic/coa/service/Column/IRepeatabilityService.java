package com.lifotronic.coa.service.Column;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.lifotronic.coa.entity.Column.Repeatability;


public interface IRepeatabilityService extends IService<Repeatability> {
    /**
     * 根据层析柱序列号查询重复性数据
     */
    Page<Repeatability> findByColumnSn(Page<Repeatability> page, String columnSn);

    /**
     * 根据类型查询重复性数据
     */
    Page<Repeatability> findByType(Page<Repeatability> page, String type);

    /**
     * 根据层析柱和类型查询
     */
    Repeatability findByColumnAndType(String columnSn, String type);

}
