package com.lifotronic.coa.service.Glycation;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.lifotronic.coa.entity.business.Glycation.GlycationCalibration;



public interface IGlycationCalibrationService extends IService<GlycationCalibration> {
    /**
     * 根据层析柱序列号查询校准记录
     */
    Page<GlycationCalibration> findByColumnSn(Page<GlycationCalibration> page, String columnSn);

    /**
     * 根据C1批次号查询
     */
    Page<GlycationCalibration> findByC1Lot(Page<GlycationCalibration> page, String c1Lot);

    /**
     * 根据C2批次号查询
     */
    Page<GlycationCalibration> findByC2Lot(Page<GlycationCalibration> page, String c2Lot);

    /**
     * 获取层析柱的最新校准记录
     */
    GlycationCalibration findLatestByColumnSn(Page<GlycationCalibration> page, String columnSn);
}
