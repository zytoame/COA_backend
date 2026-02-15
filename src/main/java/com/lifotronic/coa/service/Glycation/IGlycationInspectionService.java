package com.lifotronic.coa.service.Glycation;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.lifotronic.coa.entity.business.Glycation.GlycationInspection;

import java.time.LocalDate;

public interface IGlycationInspectionService extends IService<GlycationInspection> {
    /**
     * 根据层析柱序列号查询检测记录
     */
    GlycationInspection getInspectionData(String columnSn);

    /**
     * 根据检测日期查询
     */
    Page<GlycationInspection> findByInspectionDate(Page<GlycationInspection> page, LocalDate inspectionDate);
}
