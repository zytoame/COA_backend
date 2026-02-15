package com.lifotronic.coa.service.Glycation.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lifotronic.coa.entity.business.Glycation.GlycationCalibration;
import com.lifotronic.coa.mapper.Glycation.GlycationCalibrationMapper;
import com.lifotronic.coa.service.Glycation.IGlycationCalibrationService;
import org.springframework.stereotype.Service;


@Service
public class GlycationCalibrationServiceImpl extends ServiceImpl<GlycationCalibrationMapper, GlycationCalibration> implements IGlycationCalibrationService {
    @Override
    public Page<GlycationCalibration> findByC1Lot(Page<GlycationCalibration> page, String c1Lot) {
        return page(page, new LambdaQueryWrapper<GlycationCalibration>()
                .eq(GlycationCalibration::getC1Lot, c1Lot));
    }

    @Override
    public Page<GlycationCalibration> findByColumnSn(Page<GlycationCalibration> page, String columnSn) {
        return page(page, new LambdaQueryWrapper<GlycationCalibration>()
                .eq(GlycationCalibration::getColumnSn, columnSn));
    }

    @Override
    public Page<GlycationCalibration> findByC2Lot(Page<GlycationCalibration> page, String c2Lot) {
        return page(page, new LambdaQueryWrapper<GlycationCalibration>()
                .eq(GlycationCalibration::getC2Lot, c2Lot));
    }

    @Override
    public GlycationCalibration findLatestByColumnSn(Page<GlycationCalibration> page, String columnSn) {
        return getOne(new LambdaQueryWrapper<GlycationCalibration>()
                .eq(GlycationCalibration::getColumnSn, columnSn)
                .orderByDesc(GlycationCalibration::getCreatedAt)
                .last("LIMIT 1"));
    }
}
