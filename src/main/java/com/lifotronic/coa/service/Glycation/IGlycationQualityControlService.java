package com.lifotronic.coa.service.Glycation;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.lifotronic.coa.entity.business.Glycation.GlycationQualityControl;

import java.time.LocalDate;

public interface IGlycationQualityControlService extends IService<GlycationQualityControl> {
    /**
     * 根据层析柱序列号查询质控记录
     */
    Page<GlycationQualityControl> findByColumnSn(Page<GlycationQualityControl> page, String columnSn);

    /**
     * 根据质控类型查询
     */
    Page<GlycationQualityControl> findByQcType(Page<GlycationQualityControl> page, String qcType);

    /**
     * 根据批次号查询
     */
    Page<GlycationQualityControl> findByLot(Page<GlycationQualityControl> page, String lot);

    /**
     * 查询过期的质控品
     */
    Page<GlycationQualityControl> findExpiredQc(Page<GlycationQualityControl> page, LocalDate currentDate);
}
