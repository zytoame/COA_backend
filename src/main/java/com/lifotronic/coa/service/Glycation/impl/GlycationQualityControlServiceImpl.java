package com.lifotronic.coa.service.Glycation.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lifotronic.coa.entity.business.Glycation.GlycationQualityControl;
import com.lifotronic.coa.mapper.Glycation.GlycationQualityControlMapper;
import com.lifotronic.coa.service.Glycation.IGlycationQualityControlService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

@Service
public class GlycationQualityControlServiceImpl extends ServiceImpl<GlycationQualityControlMapper, GlycationQualityControl> implements IGlycationQualityControlService {
    @Override
    public Page<GlycationQualityControl> findByColumnSn(Page<GlycationQualityControl> page, String columnSn) {
        return page(page, new LambdaQueryWrapper<GlycationQualityControl>()
                .eq(GlycationQualityControl::getColumnSn, columnSn));
    }

    @Override
    public Page<GlycationQualityControl> findByQcType(Page<GlycationQualityControl> page, String qcType) {
        return page(page, new LambdaQueryWrapper<GlycationQualityControl>()
                .eq(GlycationQualityControl::getQcType, qcType));
    }

    @Override
    public Page<GlycationQualityControl> findByLot(Page<GlycationQualityControl> page, String lot) {
        return page(page,  new LambdaQueryWrapper<GlycationQualityControl>()
        .eq(GlycationQualityControl::getLot, lot));
    }

    @Override
    public Page<GlycationQualityControl> findExpiredQc(Page<GlycationQualityControl> page, LocalDate currentDate) {
        return page(page,  new LambdaQueryWrapper<GlycationQualityControl>()
                .le(GlycationQualityControl::getExpiryDate, currentDate)
                .isNotNull(GlycationQualityControl::getExpiryDate));
    }
}
