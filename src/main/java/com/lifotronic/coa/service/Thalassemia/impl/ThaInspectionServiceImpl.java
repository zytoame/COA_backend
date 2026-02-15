package com.lifotronic.coa.service.Thalassemia.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lifotronic.coa.entity.business.Thalassemia.ThalassemiaInspection;
import com.lifotronic.coa.mapper.Thalassemia.ThaInspectionMapper;
import com.lifotronic.coa.service.Thalassemia.IThaInspectionService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

@Service
public class ThaInspectionServiceImpl extends ServiceImpl<ThaInspectionMapper, ThalassemiaInspection> implements IThaInspectionService {
    private final ThaInspectionMapper thaInspectionMapper;

    public ThaInspectionServiceImpl(ThaInspectionMapper thaInspectionMapper) {
        this.thaInspectionMapper = thaInspectionMapper;
    }

    @Override
    public ThalassemiaInspection getInspectionData(String columnSn) {
        return thaInspectionMapper.selectOne(
                new QueryWrapper<ThalassemiaInspection>()
                        .eq("column_sn", columnSn)
                        .orderByDesc("inspection_date","created_at")
                        .last("limit 1")
        );
    }

    @Override
    public Page<ThalassemiaInspection> findByInspectionDate(Page<ThalassemiaInspection> page, LocalDate inspectionDate) {
        return page(page, new LambdaQueryWrapper<ThalassemiaInspection>()
                .eq(ThalassemiaInspection::getInspectionDate, inspectionDate));
    }
}

