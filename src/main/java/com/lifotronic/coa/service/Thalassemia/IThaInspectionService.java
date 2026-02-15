package com.lifotronic.coa.service.Thalassemia;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.lifotronic.coa.entity.business.Thalassemia.ThalassemiaInspection;

import java.time.LocalDate;

public interface IThaInspectionService extends IService<ThalassemiaInspection> {
    /**
     * 根据层析柱序列号查询检测记录
     */
    ThalassemiaInspection getInspectionData(String columnSn);



    /**
     * 根据检测日期查询
     */
    Page<ThalassemiaInspection> findByInspectionDate(Page<ThalassemiaInspection> page, LocalDate inspectionDate);
}
