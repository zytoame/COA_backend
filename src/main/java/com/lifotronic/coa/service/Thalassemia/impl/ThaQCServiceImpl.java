package com.lifotronic.coa.service.Thalassemia.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lifotronic.coa.entity.business.Thalassemia.ThalassemiaQualityControl;
import com.lifotronic.coa.mapper.Thalassemia.ThaQualityControlMapper;
import com.lifotronic.coa.service.Thalassemia.IThaQCService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

@Service
public class ThaQCServiceImpl extends ServiceImpl<ThaQualityControlMapper, ThalassemiaQualityControl> implements IThaQCService {
    @Override
    public Page<ThalassemiaQualityControl> findByColumnSn(Page<ThalassemiaQualityControl> page, String columnSn) {
        return page(page, new LambdaQueryWrapper<ThalassemiaQualityControl>()
                .eq(ThalassemiaQualityControl::getColumnSn, columnSn));
    }

    @Override
    public Page<ThalassemiaQualityControl> findByQcType(Page<ThalassemiaQualityControl> page, String qcType) {
        return page(page, new LambdaQueryWrapper<ThalassemiaQualityControl>()
                .eq(ThalassemiaQualityControl::getQcType, qcType));
    }

    @Override
    public Page<ThalassemiaQualityControl> findByLot(Page<ThalassemiaQualityControl> page, String lot) {
        return page(page, new LambdaQueryWrapper<ThalassemiaQualityControl>()
                .eq(ThalassemiaQualityControl::getLot, lot));
    }

    @Override
    public Page<ThalassemiaQualityControl> findExpiredQc(Page<ThalassemiaQualityControl> page, LocalDate currentDate) {
        return page(page, new LambdaQueryWrapper<ThalassemiaQualityControl>()
                .le(ThalassemiaQualityControl::getExpiryDate, currentDate)
                .isNotNull(ThalassemiaQualityControl::getExpiryDate));
    }
}
