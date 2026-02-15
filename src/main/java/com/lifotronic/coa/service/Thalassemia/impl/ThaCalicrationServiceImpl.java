package com.lifotronic.coa.service.Thalassemia.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lifotronic.coa.entity.business.Thalassemia.ThalassemiaCalibration;
import com.lifotronic.coa.mapper.Thalassemia.ThaCalibrationMapper;
import com.lifotronic.coa.service.Thalassemia.IThaCalibrationService;
import org.springframework.stereotype.Service;

@Service
public class ThaCalicrationServiceImpl extends ServiceImpl<ThaCalibrationMapper, ThalassemiaCalibration> implements IThaCalibrationService {
    @Override
    public Page<ThalassemiaCalibration> findByColumnSn(Page<ThalassemiaCalibration> page, String columnSn) {
        return page(page, new LambdaQueryWrapper<ThalassemiaCalibration>()
                .eq(ThalassemiaCalibration::getColumnSn, columnSn));
    }

    @Override
    public Page<ThalassemiaCalibration> findByC1Lot(Page<ThalassemiaCalibration> page, String c1Lot) {
        return page(page, new LambdaQueryWrapper<ThalassemiaCalibration>()
                .eq(ThalassemiaCalibration::getC1Lot, c1Lot));
    }

    @Override
    public Page<ThalassemiaCalibration> findByC2Lot(Page<ThalassemiaCalibration> page, String c2Lot) {
        return page(page, new LambdaQueryWrapper<ThalassemiaCalibration>()
                .eq(ThalassemiaCalibration::getC2Lot, c2Lot));
    }

    @Override
    public ThalassemiaCalibration findLatestByColumnSn(Page<ThalassemiaCalibration> page, String columnSn) {
        return getOne(new LambdaQueryWrapper<ThalassemiaCalibration>()
                .eq(ThalassemiaCalibration::getColumnSn, columnSn)
                .orderByDesc(ThalassemiaCalibration::getCreatedAt)
                .last("limit 1"));
    }
}
