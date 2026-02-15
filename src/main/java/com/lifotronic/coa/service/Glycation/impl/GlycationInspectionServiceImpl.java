package com.lifotronic.coa.service.Glycation.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lifotronic.coa.entity.business.Glycation.GlycationInspection;
import com.lifotronic.coa.mapper.Glycation.GlycationInspectionMapper;
import com.lifotronic.coa.service.Glycation.IGlycationInspectionService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

@Service
public class GlycationInspectionServiceImpl extends ServiceImpl<GlycationInspectionMapper, GlycationInspection> implements IGlycationInspectionService {
    private final GlycationInspectionMapper glycationInspectionMapper;

    public GlycationInspectionServiceImpl(GlycationInspectionMapper glycationInspectionMapper) {
        this.glycationInspectionMapper = glycationInspectionMapper;
    }

    @Override
    public GlycationInspection getInspectionData(String columnSn) {
        return glycationInspectionMapper.selectOne(
                new QueryWrapper<GlycationInspection>()
                        .eq("column_sn", columnSn)
                        .orderByDesc("inspection_date","created_at")
                        .last("limit 1")
        );
    }

    @Override
    public Page<GlycationInspection> findByInspectionDate(Page<GlycationInspection> page, LocalDate inspectionDate) {
        return page(page, new LambdaQueryWrapper<GlycationInspection>()
                .eq(GlycationInspection::getInspectionDate, inspectionDate));
    }
}
