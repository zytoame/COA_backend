package com.lifotronic.coa.service.Thalassemia;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.lifotronic.coa.entity.business.Thalassemia.ThalassemiaCalibration;

public interface IThaCalibrationService extends IService<ThalassemiaCalibration> {
    /**
     * 根据层析柱序列号查询校准记录
     */
    Page<ThalassemiaCalibration> findByColumnSn(Page<ThalassemiaCalibration> page, String columnSn);

    /**
     * 根据C1批次号查询
     */
    Page<ThalassemiaCalibration> findByC1Lot(Page<ThalassemiaCalibration> page, String c1Lot);

    /**
     * 根据C2批次号查询
     */
    Page<ThalassemiaCalibration> findByC2Lot(Page<ThalassemiaCalibration> page, String c2Lot);

    /**
     * 获取层析柱的最新校准记录
     */
    ThalassemiaCalibration findLatestByColumnSn(Page<ThalassemiaCalibration> page, String columnSn);
}
