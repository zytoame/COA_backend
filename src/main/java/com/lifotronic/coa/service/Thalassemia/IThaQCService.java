package com.lifotronic.coa.service.Thalassemia;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.lifotronic.coa.entity.business.Thalassemia.ThalassemiaQualityControl;

import java.time.LocalDate;

public interface IThaQCService extends IService<ThalassemiaQualityControl> {
    /**
     * 根据层析柱序列号查询质控记录
     */
    Page<ThalassemiaQualityControl> findByColumnSn(Page<ThalassemiaQualityControl> page, String columnSn);

    /**
     * 根据质控类型查询
     */
    Page<ThalassemiaQualityControl> findByQcType(Page<ThalassemiaQualityControl> page, String qcType);

    /**
     * 根据批次号查询
     */
    Page<ThalassemiaQualityControl> findByLot(Page<ThalassemiaQualityControl> page, String lot);

    /**
     * 查询过期的质控品
     */
    Page<ThalassemiaQualityControl> findExpiredQc(Page<ThalassemiaQualityControl> page, LocalDate currentDate);
}
